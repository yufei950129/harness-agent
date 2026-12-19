package com.harness.agent.collabora;

import com.harness.agent.config.CollaboraProperties;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** 读取并缓存 Collabora 的 WOPI discovery，按扩展名选择原生编辑动作。 */
@Service
public class CollaboraDiscoveryService {

    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    private final CollaboraProperties properties;
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private volatile CachedDiscovery cached;

    public CollaboraDiscoveryService(CollaboraProperties properties) {
        this.properties = properties;
    }

    /** 返回浏览器可提交的 cool.html 地址；容器内外主机名差异在这里统一改写。 */
    public String editUrl(String extension) {
        return editUrl(extension, properties.getPublicUrl());
    }

    /** 使用本次浏览器请求的公开源站改写 cool.html 地址，支持本地 IDE 未预设环境变量。 */
    public String editUrl(String extension, String publicOrigin) {
        String ext = extension == null ? "" : extension.toLowerCase(Locale.ROOT);
        if (!properties.getEditableExtensions().contains(ext)) {
            throw new WopiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "该文件格式不支持在线编辑");
        }
        String action = discovery().actions().get(ext);
        if (action == null || action.isBlank()) {
            throw new WopiException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE, "当前 Collabora 未提供该格式的编辑动作");
        }
        return exposePublicUrl(action, publicOrigin);
    }

    /** 供测试和健康诊断主动清除 discovery 缓存。 */
    public void invalidate() {
        cached = null;
    }

    private CachedDiscovery discovery() {
        long now = System.currentTimeMillis();
        CachedDiscovery current = cached;
        if (current != null && current.expiresAtMillis() > now) {
            return current;
        }
        synchronized (this) {
            current = cached;
            if (current != null && current.expiresAtMillis() > now) {
                return current;
            }
            CachedDiscovery loaded = load();
            cached = loaded;
            return loaded;
        }
    }

    private CachedDiscovery load() {
        try {
            HttpRequest request =
                    HttpRequest.newBuilder(URI.create(properties.getDiscoveryUrl()))
                            .timeout(Duration.ofSeconds(8))
                            .GET()
                            .build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("status " + response.statusCode());
            }
            Map<String, String> actions = parseActions(response.body());
            return new CachedDiscovery(
                    Map.copyOf(actions), System.currentTimeMillis() + CACHE_TTL.toMillis());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw unavailable(interrupted);
        } catch (Exception error) {
            throw unavailable(error);
        }
    }

    static Map<String, String> parseActions(byte[] xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setExpandEntityReferences(false);
        factory.setXIncludeAware(false);
        Document document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        Map<String, String> actions = new LinkedHashMap<>();
        NodeList appNodes = document.getElementsByTagName("app");
        for (int appIndex = 0; appIndex < appNodes.getLength(); appIndex++) {
            Element app = (Element) appNodes.item(appIndex);
            String appName = app.getAttribute("name");
            if (!("writer".equals(appName)
                    || "calc".equals(appName)
                    || "impress".equals(appName))) {
                continue;
            }
            NodeList actionNodes = app.getElementsByTagName("action");
            for (int actionIndex = 0; actionIndex < actionNodes.getLength(); actionIndex++) {
                Element action = (Element) actionNodes.item(actionIndex);
                if (!"edit".equals(action.getAttribute("name"))) {
                    continue;
                }
                String extension = action.getAttribute("ext").toLowerCase(Locale.ROOT);
                String url = action.getAttribute("urlsrc");
                if (!extension.isBlank() && !url.isBlank()) {
                    actions.putIfAbsent(extension, url);
                }
            }
        }
        if (actions.isEmpty()) {
            throw new IllegalStateException("discovery 未返回可编辑动作");
        }
        return actions;
    }

    String exposePublicUrl(String discoveredUrl) {
        return exposePublicUrl(discoveredUrl, properties.getPublicUrl());
    }

    String exposePublicUrl(String discoveredUrl, String publicOrigin) {
        String base =
                publicOrigin == null || publicOrigin.isBlank()
                        ? properties.getPublicUrl()
                        : publicOrigin;
        if (base == null || base.isBlank()) {
            throw new WopiException(
                    HttpStatus.SERVICE_UNAVAILABLE, "未配置 Collabora 公开访问地址");
        }
        base = base.replaceAll("/+$", "");
        URI uri = URI.create(discoveredUrl);
        String path = uri.getRawPath();
        if (path == null || path.isBlank()) {
            path = "/";
        }
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        StringBuilder result = new StringBuilder(base).append(path);
        if (uri.getRawQuery() != null) {
            result.append('?').append(uri.getRawQuery());
        }
        return result.toString();
    }

    private static WopiException unavailable(Exception error) {
        return new WopiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Collabora 服务暂不可用：" + error.getClass().getSimpleName());
    }

    private record CachedDiscovery(Map<String, String> actions, long expiresAtMillis) {}
}
