package com.harness.agent.controller;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import com.harness.agent.service.SysManagementService;

/** 系统用户管理接口。 */
@RestController
@RequestMapping("/api/system/users")
public class SysUserController {

    /** 系统管理服务。 */
    private final SysManagementService service;

    /** 注入系统管理服务。 */
    public SysUserController(SysManagementService service) {
        this.service = service;
    }

    /** 重置密码请求体。 */
    record ResetPasswordRequest(String password) {}

    /** 返回用户列表。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:user:list')")
    public List<SysManagementService.UserView> list() {
        return service.listUsers();
    }

    /** 创建用户。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('system:user:add')")
    public SysManagementService.UserView create(
            @RequestBody SysManagementService.UserCreateInput input) {
        return service.createUser(input);
    }

    /** 更新用户。 */
    @PutMapping("/update/{id}")
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    public SysManagementService.UserView update(
            @PathVariable Long id, @RequestBody SysManagementService.UserUpdateInput input) {
        return service.updateUser(id, input);
    }

    /** 重置用户密码。 */
    @PutMapping("/password/{id}")
    @PreAuthorize("@ss.hasPermi('system:user:resetPwd')")
    public void resetPassword(
            @PathVariable Long id, @RequestBody ResetPasswordRequest request) {
        service.resetPassword(id, request.password());
    }

    /** 删除用户，禁止删除自己。 */
    @DeleteMapping("/remove/{id}")
    @PreAuthorize("@ss.hasPermi('system:user:remove')")
    public void delete(@PathVariable Long id, Authentication authentication) {
        service.deleteUser(id, authentication.getName());
    }
}

