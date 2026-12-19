package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 每次账号登录成功时保存的设备与环境记录。 */
@Entity
@Table(
        name = "t_login_devices",
        indexes = {
            @Index(name = "idx_login_device_user_time", columnList = "userId,loginTime")
        })
public class LoginDeviceEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 登录用户 ID。 */
    @Column(nullable = false)
    private Long userId;

    /** 登录用户名。 */
    @Column(nullable = false, length = 64)
    private String username;

    /** 设备名称（浏览器 · 操作系统）。 */
    @Column(nullable = false, length = 96)
    private String deviceName;

    /** 浏览器名称。 */
    @Column(length = 48)
    private String browser;

    /** 操作系统名称。 */
    @Column(length = 48)
    private String operatingSystem;

    /** 登录 IP 地址。 */
    @Column(nullable = false, length = 64)
    private String ipAddress;

    /** ip2region 解析出的登录地区。 */
    @Column(nullable = false, length = 256)
    private String loginLocation;

    /** 原始 User-Agent 字符串。 */
    @Column(length = 1024)
    private String userAgent;

    /** 登录时间。 */
    @Column(nullable = false)
    private Instant loginTime;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回登录用户 ID。 */
    public Long getUserId() {
        return userId;
    }

    /** 设置登录用户 ID。 */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

    /** 返回登录用户名。 */
    public String getUsername() {
        return username;
    }

    /** 设置登录用户名。 */
    public void setUsername(String username) {
        this.username = username;
    }

    /** 返回设备名称。 */
    public String getDeviceName() {
        return deviceName;
    }

    /** 设置设备名称。 */
    public void setDeviceName(String deviceName) {
        this.deviceName = deviceName;
    }

    /** 返回浏览器名称。 */
    public String getBrowser() {
        return browser;
    }

    /** 设置浏览器名称。 */
    public void setBrowser(String browser) {
        this.browser = browser;
    }

    /** 返回操作系统名称。 */
    public String getOperatingSystem() {
        return operatingSystem;
    }

    /** 设置操作系统名称。 */
    public void setOperatingSystem(String operatingSystem) {
        this.operatingSystem = operatingSystem;
    }

    /** 返回登录 IP 地址。 */
    public String getIpAddress() {
        return ipAddress;
    }

    /** 设置登录 IP 地址。 */
    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    /** 返回登录地区。 */
    public String getLoginLocation() {
        return loginLocation;
    }

    /** 设置登录地区。 */
    public void setLoginLocation(String loginLocation) {
        this.loginLocation = loginLocation;
    }

    /** 返回原始 User-Agent。 */
    public String getUserAgent() {
        return userAgent;
    }

    /** 设置原始 User-Agent。 */
    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    /** 返回登录时间。 */
    public Instant getLoginTime() {
        return loginTime;
    }

    /** 设置登录时间。 */
    public void setLoginTime(Instant loginTime) {
        this.loginTime = loginTime;
    }
}
