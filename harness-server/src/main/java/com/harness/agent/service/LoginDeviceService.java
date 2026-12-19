package com.harness.agent.service;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.harness.agent.auth.LoginUser;
import com.harness.agent.entity.LoginDeviceEntity;
import com.harness.agent.repository.LoginDeviceRepository;

/** 记录并分页查询当前账号的登录设备。 */
@Service
public class LoginDeviceService {

    /** 登录设备数据仓库。 */
    private final LoginDeviceRepository repository;
    /** IP 地区解析服务。 */
    private final IpLocationService locations;

    /** 注入登录设备仓库与 IP 解析服务。 */
    public LoginDeviceService(
            LoginDeviceRepository repository,
            IpLocationService locations) {
        this.repository = repository;
        this.locations = locations;
    }

    /** 登录成功后写入一条登录设备记录。 */
    @Transactional
    public void recordLogin(LoginUser loginUser, HttpServletRequest request) {
        if (loginUser == null || loginUser.getUserId() == null) {
            return;
        }
        String userAgent = header(request, "User-Agent");
        String ipAddress = clientAddress(request);
        LoginDeviceEntity entity = new LoginDeviceEntity();
        entity.setUserId(loginUser.getUserId());
        entity.setUsername(loginUser.getUsername());
        entity.setBrowser(detectBrowser(userAgent));
        entity.setOperatingSystem(detectOperatingSystem(userAgent));
        entity.setDeviceName(
                entity.getBrowser() + " · " + entity.getOperatingSystem());
        entity.setIpAddress(ipAddress);
        entity.setLoginLocation(locations.resolve(ipAddress));
        entity.setUserAgent(truncate(userAgent, 1024));
        entity.setLoginTime(Instant.now());
        repository.save(entity);
    }

    /** 分页返回指定用户的登录设备记录。 */
    @Transactional(readOnly = true)
    public LoginDevicePage page(LoginUser loginUser, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));
        if (loginUser == null || loginUser.getUserId() == null) {
            return new LoginDevicePage(List.of(), 0, safePage, safeSize);
        }
        Page<LoginDeviceEntity> result =
                repository.findByUserIdOrderByLoginTimeDesc(
                        loginUser.getUserId(), PageRequest.of(safePage, safeSize));
        return new LoginDevicePage(
                result.getContent().stream().map(LoginDeviceService::toView).toList(),
                result.getTotalElements(),
                safePage,
                safeSize);
    }

    /** 实体转接口视图对象。 */
    private static LoginDeviceView toView(LoginDeviceEntity entity) {
        return new LoginDeviceView(
                entity.getId(),
                entity.getDeviceName(),
                entity.getBrowser(),
                entity.getOperatingSystem(),
                entity.getIpAddress(),
                entity.getLoginLocation(),
                entity.getLoginTime());
    }

    /** 优先取转发头中的客户端 IP，其次取远程地址。 */
    private static String clientAddress(HttpServletRequest request) {
        String forwarded = header(request, "X-Forwarded-For");
        if (!forwarded.isBlank()) {
            return forwarded.split(",", 2)[0].trim();
        }
        String realIp = header(request, "X-Real-IP");
        return realIp.isBlank() ? request.getRemoteAddr() : realIp.trim();
    }

    /** 读取并修剪请求头。 */
    private static String header(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        return value == null ? "" : value.trim();
    }

    /** 根据 User-Agent 识别浏览器名称。 */
    private static String detectBrowser(String userAgent) {
        String ua = userAgent.toLowerCase(Locale.ROOT);
        if (ua.contains("micromessenger")) return "微信";
        if (ua.contains("edg/")) return "Edge";
        if (ua.contains("opr/") || ua.contains("opera")) return "Opera";
        if (ua.contains("firefox/")) return "Firefox";
        if (ua.contains("chrome/") || ua.contains("crios/")) return "Chrome";
        if (ua.contains("safari/")) return "Safari";
        if (ua.contains("curl/")) return "cURL";
        return "未知浏览器";
    }

    /** 根据 User-Agent 识别操作系统名称。 */
    private static String detectOperatingSystem(String userAgent) {
        String ua = userAgent.toLowerCase(Locale.ROOT);
        if (ua.contains("windows nt")) return "Windows";
        if (ua.contains("android")) return "Android";
        if (ua.contains("iphone") || ua.contains("ipad") || ua.contains("ios")) return "iOS";
        if (ua.contains("mac os x") || ua.contains("macintosh")) return "macOS";
        if (ua.contains("linux")) return "Linux";
        return "未知系统";
    }

    /** 截断字符串到指定最大长度。 */
    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    /** 登录设备视图对象。 */
    public record LoginDeviceView(
            Long id,
            String deviceName,
            String browser,
            String operatingSystem,
            String ipAddress,
            String loginLocation,
            Instant loginTime) {}

    /** 登录设备分页结果。 */
    public record LoginDevicePage(
            List<LoginDeviceView> items,
            long total,
            int page,
            int size) {}
}

