package com.harness.agent.controller;

import com.harness.agent.service.AuthService.AuthResponse;
import com.harness.agent.service.LoginDeviceService.LoginDevicePage;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.harness.agent.auth.LoginUser;
import com.harness.agent.service.AuthService;
import com.harness.agent.service.CaptchaService;
import com.harness.agent.service.CaptchaService.CaptchaResponse;
import com.harness.agent.service.LoginDeviceService;
import com.harness.agent.service.TokenService;

@RestController
@RequestMapping("/api/auth")
/** 登录和当前用户接口。 */
public class AuthController {

    /** 认证服务。 */
    private final AuthService authService;
    /** 令牌服务。 */
    private final TokenService tokenService;
    /** 登录设备记录服务。 */
    private final LoginDeviceService loginDevices;
    /** 登录图形验证码服务。 */
    private final CaptchaService captchaService;

    /** 注入认证、令牌与登录设备服务。 */
    public AuthController(
            AuthService authService,
            TokenService tokenService,
            LoginDeviceService loginDevices,
            CaptchaService captchaService) {
        this.authService = authService;
        this.tokenService = tokenService;
        this.loginDevices = loginDevices;
        this.captchaService = captchaService;
    }

    /** 登录请求体。 */
    record Credentials(String username, String password, String captchaId, String captchaCode) {}

    /** 当前用户响应体。 */
    record MeResponse(
            Long userId,
            String username,
            String nickname,
            Long deptId,
            Set<String> roles,
            Set<String> permissions) {}

    /** 生成登录图形验证码。 */
    @GetMapping("/captcha")
    public CaptchaResponse captcha() {
        return captchaService.create();
    }

    /** 用户登录并返回令牌。 */
    @PostMapping("/login")
    public AuthResponse login(
            @RequestBody Credentials credentials, HttpServletRequest request) {
        captchaService.verify(credentials.captchaId(), credentials.captchaCode());
        return authService.login(credentials.username(), credentials.password(), request);
    }

    /** 返回当前登录用户名。 */
    @GetMapping("/me")
    public MeResponse me(Authentication authentication) {
        if (!(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            return new MeResponse(
                    null, authentication.getName(), authentication.getName(), null, Set.of(), Set.of());
        }
        return new MeResponse(
                loginUser.getUserId(),
                loginUser.getUsername(),
                loginUser.getNickname(),
                loginUser.getDeptId(),
                loginUser.getRoles(),
                loginUser.getPermissions());
    }

    /** 分页返回当前账号的登录设备记录。 */
    @GetMapping("/login-devices/list")
    @PreAuthorize("isAuthenticated()")
    public LoginDevicePage loginDevices(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size) {
        LoginUser loginUser =
                authentication.getPrincipal() instanceof LoginUser user ? user : null;
        return loginDevices.page(loginUser, page, size);
    }

    /** 退出登录并删除 Redis 会话。 */
    @PostMapping("/logout")
    public void logout(HttpServletRequest request) {
        tokenService.logout(request);
    }
}

