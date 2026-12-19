package com.harness.agent.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;
import com.harness.agent.auth.LoginUser;

/** 用户登录服务。 */
@Service
public class AuthService {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** Spring Security 认证管理器。 */
    private final AuthenticationManager authenticationManager;
    /** 令牌服务。 */
    private final TokenService tokenService;
    /** 登录设备记录服务。 */
    private final LoginDeviceService loginDevices;

    /** 注入认证管理器、令牌服务与登录设备服务。 */
    public AuthService(
            AuthenticationManager authenticationManager,
            TokenService tokenService,
            LoginDeviceService loginDevices) {
        this.authenticationManager = authenticationManager;
        this.tokenService = tokenService;
        this.loginDevices = loginDevices;
    }

    /** 校验用户名密码，记录登录设备并签发令牌。 */
    public AuthResponse login(
            String username, String password, HttpServletRequest request) {
        try {
            Authentication authentication =
                    authenticationManager.authenticate(
                            new UsernamePasswordAuthenticationToken(username, password));
            LoginUser loginUser = (LoginUser) authentication.getPrincipal();
            try {
                loginDevices.recordLogin(loginUser, request);
            } catch (RuntimeException exception) {
                log.warn("Failed to record login device for {}", username, exception);
            }
            return new AuthResponse(
                    tokenService.createToken(loginUser), loginUser.getUsername());
        } catch (DisabledException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "账号已停用");
        } catch (AuthenticationException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
    }

    /** 登录响应：令牌与用户名。 */
    public record AuthResponse(String token, String username) {}
}

