package com.harness.agent.service;

import java.io.InputStream;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.lionsoul.ip2region.xdb.Searcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/** 使用 ip2region 离线库解析 IPv4 登录地址。 */
@Service
public class IpLocationService {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(IpLocationService.class);
    /** ip2region 离线库的 classpath 位置。 */
    private static final String XDB_RESOURCE = "ip2region/ip2region_v4.xdb";

    /** ip2region 查询器；离线库加载失败时为 null。 */
    private final Searcher searcher;

    /** 从 classpath 加载 ip2region 离线库到内存。 */
    public IpLocationService() {
        Searcher initialized = null;
        try (InputStream input = new ClassPathResource(XDB_RESOURCE).getInputStream()) {
            initialized = Searcher.newWithBuffer(input.readAllBytes());
        } catch (Exception exception) {
            log.warn("Unable to load ip2region database from {}", XDB_RESOURCE, exception);
        }
        this.searcher = initialized;
    }

    /** 返回适合界面展示的省、市、运营商信息。 */
    public String resolve(String rawAddress) {
        String address = normalizeAddress(rawAddress);
        if (address.isBlank()) {
            return "未知地区";
        }
        if (isLocalAddress(address)) {
            return "本地网络";
        }
        if (searcher == null) {
            return "未知地区";
        }
        try {
            String region = searcher.search(address);
            if (region == null || region.isBlank()) {
                return "未知地区";
            }
            String location =
                    Arrays.stream(region.split("\\|", -1))
                            .map(String::trim)
                            .filter(value -> !value.isBlank() && !"0".equals(value))
                            .distinct()
                            .collect(Collectors.joining(" "));
            return location.isBlank() ? "未知地区" : location;
        } catch (Exception exception) {
            return "未知地区";
        }
    }

    /** 提取转发头中的第一个客户端地址并去掉端口。 */
    public String normalizeAddress(String rawAddress) {
        if (rawAddress == null) {
            return "";
        }
        String address = rawAddress.split(",", 2)[0].trim();
        if (address.startsWith("[") && address.contains("]")) {
            return address.substring(1, address.indexOf(']'));
        }
        int colon = address.lastIndexOf(':');
        if (colon > 0 && address.indexOf(':') == colon) {
            address = address.substring(0, colon);
        }
        return address;
    }

    /** 判断是否回环或内网地址。 */
    private boolean isLocalAddress(String address) {
        if ("::1".equals(address)
                || "0:0:0:0:0:0:0:1".equals(address)
                || address.startsWith("127.")
                || address.startsWith("10.")
                || address.startsWith("192.168.")) {
            return true;
        }
        if (address.startsWith("172.")) {
            String[] parts = address.split("\\.");
            if (parts.length > 1) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    return second >= 16 && second <= 31;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        return false;
    }
}
