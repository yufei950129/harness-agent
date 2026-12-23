package com.harness.agent.service;

import com.harness.agent.config.GaussianSceneTrainingProperties;
import com.harness.agent.entity.UserEntity;
import com.harness.agent.repository.UserRepository;
import com.harness.agent.service.TokenService;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import com.harness.agent.entity.SysDeptEntity;
import com.harness.agent.entity.SysMenuEntity;
import com.harness.agent.entity.SysRoleEntity;
import com.harness.agent.entity.SysRoleMenuEntity;
import com.harness.agent.entity.SysUserRoleEntity;
import com.harness.agent.repository.SysDeptRepository;
import com.harness.agent.repository.SysMenuRepository;
import com.harness.agent.repository.SysRoleMenuRepository;
import com.harness.agent.repository.SysRoleRepository;
import com.harness.agent.repository.SysUserRoleRepository;

/** 若依式菜单、角色、用户和部门管理服务。 */
@Service
public class SysManagementService {

    /** 日志记录器，用于输出初始化过程中的非致命异常。 */
    private static final Logger log = LoggerFactory.getLogger(SysManagementService.class);

    /** 菜单仓库。 */
    private final SysMenuRepository menus;
    /** 角色仓库。 */
    private final SysRoleRepository roles;
    /** 部门仓库。 */
    private final SysDeptRepository depts;
    /** 用户角色关联仓库。 */
    private final SysUserRoleRepository userRoles;
    /** 角色菜单关联仓库。 */
    private final SysRoleMenuRepository roleMenus;
    /** 用户仓库。 */
    private final UserRepository users;
    /** 密码编码器。 */
    private final PasswordEncoder passwordEncoder;
    /** 令牌服务，权限变化后刷新在线会话。 */
    private final TokenService tokenService;
    /** 3DGS 功能开关；线上关闭时不创建菜单和授权。 */
    private final GaussianSceneTrainingProperties gaussianSceneProperties;

    /** 注入菜单、角色、用户与部门管理依赖。 */
    public SysManagementService(
            SysMenuRepository menus,
            SysRoleRepository roles,
            SysDeptRepository depts,
            SysUserRoleRepository userRoles,
            SysRoleMenuRepository roleMenus,
            UserRepository users,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            GaussianSceneTrainingProperties gaussianSceneProperties) {
        this.menus = menus;
        this.roles = roles;
        this.depts = depts;
        this.userRoles = userRoles;
        this.roleMenus = roleMenus;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.gaussianSceneProperties = gaussianSceneProperties;
    }

    /** 概览统计：菜单、角色、用户、部门数量。 */
    public record Overview(long menuCount, long roleCount, long userCount, long deptCount) {}

    /** 菜单创建与更新输入。 */
    public record MenuInput(
            Long parentId,
            String menuName,
            Integer orderNum,
            String path,
            String component,
            String menuType,
            String visible,
            String status,
            String perms,
            String icon) {}

    /** 菜单视图对象。 */
    public record MenuView(
            Long id,
            Long parentId,
            String menuName,
            Integer orderNum,
            String path,
            String component,
            String menuType,
            String visible,
            String status,
            String perms,
            String icon,
            Instant createdAt,
            Instant updatedAt) {}

    /** 角色创建与更新输入。 */
    public record RoleInput(
            String roleName,
            String roleKey,
            Integer roleSort,
            String dataScope,
            String status,
            String remark,
            List<Long> menuIds) {}

    /** 角色视图对象。 */
    public record RoleView(
            Long id,
            String roleName,
            String roleKey,
            Integer roleSort,
            String dataScope,
            String status,
            String remark,
            List<Long> menuIds,
            Instant createdAt,
            Instant updatedAt) {}

    /** 部门创建与更新输入。 */
    public record DeptInput(
            Long parentId,
            String deptName,
            Integer orderNum,
            String leader,
            String phone,
            String email,
            String status) {}

    /** 部门视图对象。 */
    public record DeptView(
            Long id,
            Long parentId,
            String ancestors,
            String deptName,
            Integer orderNum,
            String leader,
            String phone,
            String email,
            String status,
            Instant createdAt,
            Instant updatedAt) {}

    /** 用户创建输入。 */
    public record UserCreateInput(
            String username,
            String password,
            String nickname,
            Long deptId,
            String phone,
            String email,
            String status,
            String remark,
            List<Long> roleIds) {}

    /** 用户更新输入。 */
    public record UserUpdateInput(
            String nickname,
            Long deptId,
            String phone,
            String email,
            String status,
            String remark,
            List<Long> roleIds) {}

    /** 用户视图对象。 */
    public record UserView(
            Long id,
            String username,
            String nickname,
            Long deptId,
            String deptName,
            String phone,
            String email,
            String status,
            String remark,
            List<Long> roleIds,
            List<String> roleNames,
            Instant createdAt) {}

    /** 启动时初始化默认部门、角色、菜单与管理员账号。 */
    @PostConstruct
    @Transactional
    public void initializeDefaults() {
        if (depts.count() == 0) {
            SysDeptEntity root = new SysDeptEntity();
            root.setParentId(0L);
            root.setAncestors("0");
            root.setDeptName("若依科技");
            root.setOrderNum(0);
            root.setLeader("管理员");
            depts.save(root);
        }

        if (menus.count() == 0) {
            SysMenuEntity ops = menu(0L, "运维管理", 90, "/system", "M", "system", "运维管理目录");
            ops = menus.save(ops);
            menus.save(menu(ops.getId(), "菜单管理", 1, "/system/menus", "C", "system:menu:list", "菜单配置"));
            menus.save(menu(ops.getId(), "系统角色", 2, "/system/roles", "C", "system:role:list", "角色权限"));
            menus.save(menu(ops.getId(), "系统用户", 3, "/system/users", "C", "system:user:list", "账号管理"));
            menus.save(menu(ops.getId(), "部门关系", 4, "/system/depts", "C", "system:dept:list", "组织架构"));
        }

        if (roles.count() == 0) {
            SysRoleEntity admin = new SysRoleEntity();
            admin.setRoleName("超级管理员");
            admin.setRoleKey("admin");
            admin.setRoleSort(1);
            admin.setDataScope("1");
            admin.setStatus("0");
            admin.setRemark("拥有全部菜单和系统管理权限");
            admin = roles.save(admin);

            SysRoleEntity common = new SysRoleEntity();
            common.setRoleName("普通角色");
            common.setRoleKey("common");
            common.setRoleSort(10);
            common.setDataScope("5");
            common.setStatus("0");
            common.setRemark("仅能访问自己的业务数据");
            roles.save(common);

            for (SysMenuEntity menu : menus.findAll()) {
                SysRoleMenuEntity link = new SysRoleMenuEntity();
                link.setRoleId(admin.getId());
                link.setMenuId(menu.getId());
                roleMenus.save(link);
            }

            Long adminRoleId = admin.getId();
            users.findByUsername("admin123")
                    .ifPresent(
                            user -> {
                                if (userRoles.findByUserId(user.getId()).isEmpty()) {
                                    SysUserRoleEntity link = new SysUserRoleEntity();
                                    link.setUserId(user.getId());
                                    link.setRoleId(adminRoleId);
                                    userRoles.save(link);
                                }
                            });
        }
        ensureBusinessPermissionMenus();
        ensureBusinessActionMenus();
        ensureSystemButtonMenus();
        ensureModelConfigMenu();
        ensureAccessCodeMenu();
        ensureDurableMenus();
        ensureDigitalHumanMenu();
        ensureMyDigitalHumanFeatureMenu();
        ensureGaussianSceneMenus();
        refreshSessionsQuietly();
    }

    /**
     * 启动阶段刷新在线会话权限。
     *
     * <p>该步骤依赖 Redis 中缓存的登录会话，属于尽力而为的预热：即使 Redis 不可用（例如缺少密码、
     * 连接被拒或实例未启动），也不应阻断 Spring 容器初始化。此处捕获运行时异常并降级为告警日志，
     * 后续请求仍会按需重新加载会话。
     */
    private void refreshSessionsQuietly() {
        try {
            tokenService.refreshAllSessions();
        } catch (RuntimeException ex) {
            log.warn(
                    "启动时刷新在线会话权限失败，已跳过；请检查 Redis 连接配置（host/port/password）：{}",
                    ex.getMessage());
        }
    }

    /** 补齐业务权限菜单，便于在角色权限树中分配。 */
    private void ensureBusinessPermissionMenus() {
        SysMenuEntity group =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(
                                menu ->
                                        "功能权限".equals(menu.getMenuName())
                                                || "业务中心".equals(menu.getMenuName())
                                                || "/permissions".equals(menu.getPath())
                                                || "/business".equals(menu.getPath()))
                        .findFirst()
                        .orElseGet(
                                () -> {
                                    SysMenuEntity menu = new SysMenuEntity();
                                    menu.setParentId(0L);
                                    menu.setMenuName("业务中心");
                                    menu.setOrderNum(10);
                                    menu.setMenuType("M");
                                    menu.setPath("/business");
                                    menu.setComponent("Layout");
                                    menu.setIcon("workspace");
                                    return menus.save(menu);
                                });
        Map<String, String> businessPermissions = new java.util.LinkedHashMap<>();
        businessPermissions.put("对话使用", "agent:chat:use");
        businessPermissions.put("对话分组", "chat:group:manage");
        businessPermissions.put("附件上传", "chat:attachment:upload");
        businessPermissions.put("会话文件", "chat:file:read");
        businessPermissions.put("系统提示词", "prompt:manage");
        businessPermissions.put("知识库", "knowledge:manage");
        businessPermissions.put("MCP 服务", "mcp:manage");
        businessPermissions.put("技能中心", "skill:manage");
        businessPermissions.put("自定义智能体", "agent:custom:manage");
        businessPermissions.put("定时任务", "task:manage");
        businessPermissions.put("沙箱配置", "system:sandbox:view");
        List<SysMenuEntity> businessMenus = new ArrayList<>();
        int index = 1;
        for (Map.Entry<String, String> entry : businessPermissions.entrySet()) {
            int order = index++;
            SysMenuEntity permissionMenu =
                    menus.findAllByOrderByOrderNumAscIdAsc().stream()
                            .filter(menu -> entry.getValue().equals(menu.getPerms()))
                            .findFirst()
                            .orElseGet(
                                    () -> {
                                        SysMenuEntity menu = new SysMenuEntity();
                                        menu.setParentId(group.getId());
                                        menu.setMenuName(entry.getKey());
                                        menu.setOrderNum(order);
                                        menu.setMenuType("F");
                                        menu.setPerms(entry.getValue());
                                        return menus.save(menu);
                                    });
            businessMenus.add(permissionMenu);
        }
        linkMenusToAdmin(businessMenus);
        SysRoleEntity common =
                roles.findAllByOrderByRoleSortAscIdAsc().stream()
                        .filter(role -> "common".equals(role.getRoleKey()))
                        .findFirst()
                        .orElse(null);
        if (common != null && roleMenus.findByRoleId(common.getId()).isEmpty()) {
            for (SysMenuEntity menu : businessMenus) {
                linkRoleMenu(common.getId(), menu.getId());
            }
        }
    }

    /** 把业务权限整理成菜单及其操作按钮。 */
    private void ensureBusinessActionMenus() {
        SysMenuEntity root =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(
                                menu ->
                                        "功能权限".equals(menu.getMenuName())
                                                || "业务中心".equals(menu.getMenuName())
                                                || "/permissions".equals(menu.getPath())
                                                || "/business".equals(menu.getPath()))
                        .findFirst()
                        .orElseGet(
                                () -> {
                                    SysMenuEntity menu = new SysMenuEntity();
                                    menu.setParentId(0L);
                                    menu.setMenuName("业务中心");
                                    menu.setOrderNum(10);
                                    menu.setPath("/business");
                                    menu.setComponent("Layout");
                                    menu.setMenuType("M");
                                    menu.setIcon("workspace");
                                    return menus.save(menu);
                                });
        root.setMenuName("业务中心");
        root.setOrderNum(10);
        root.setPath("/business");
        root.setComponent("Layout");
        root.setMenuType("M");
        root.setIcon("workspace");
        root.touch();
        menus.save(root);

        SysMenuEntity chat =
                ensureFeatureMenu(root, "对话", "/", "ChatView", "agent:chat:use", 1);
        SysMenuEntity tasks =
                ensureFeatureMenu(root, "定时任务", "/tasks", "TasksView", "task:manage", 2);
        SysMenuEntity skills =
                ensureFeatureMenu(root, "技能", "/skills", "SkillsView", "skill:manage", 3);
        SysMenuEntity mcp =
                ensureFeatureMenu(root, "MCP 服务", "/mcp", "McpView", "mcp:manage", 4);
        SysMenuEntity agents =
                ensureFeatureMenu(
                        root, "自定义智能体", "/agents", "CustomAgentsView", "agent:custom:manage", 5);
        SysMenuEntity prompt =
                ensureFeatureMenu(
                        root,
                        "系统提示词",
                        "/system-prompt",
                        "SystemPromptView",
                        "prompt:manage",
                        6);
        SysMenuEntity knowledge =
                ensureFeatureMenu(
                        root,
                        "知识库",
                        "/knowledge-bases",
                        "KnowledgeBaseView",
                        "knowledge:manage",
                        7);
        SysMenuEntity myDocuments =
                ensureFeatureMenu(
                        root,
                        "我的文档",
                        "/my-documents",
                        "MyDocumentsView",
                        "my:document:list",
                        8);
        linkMenusToAdmin(List.of(myDocuments));
        linkMenusToRole("common", List.of(myDocuments));

        ensureButtonGroup(
                chat,
                List.of(
                        button("发送消息", "agent:chat:send", 1),
                        button("删除会话", "agent:chat:remove", 2),
                        button("查看轨迹", "agent:chat:query", 3),
                        button("分叉会话", "agent:chat:fork", 4),
                        button("对话分组", "chat:group:manage", 5),
                        button("附件上传", "chat:attachment:upload", 6),
                        button("会话文件", "chat:file:read", 7),
                        button("置顶工作空间", "agent:chat:pin", 8),
                        button("归档聊天", "agent:chat:archive", 9),
                        button("编辑分组", "chat:group:edit", 10),
                        button("移除分组", "chat:group:remove", 11),
                        button("重命名会话", "agent:chat:rename", 12),
                        button("语音识别", "chat:voice:transcribe", 13)),
                true);
        ensureButtonGroup(
                tasks,
                List.of(
                        button("新增", "task:add", 1),
                        button("修改", "task:edit", 2),
                        button("删除", "task:remove", 3),
                        button("运行记录", "task:query", 4)),
                true);
        ensureButtonGroup(
                skills,
                List.of(
                        button("查看", "skill:query", 1),
                        button("新增", "skill:add", 2),
                        button("修改", "skill:edit", 3),
                        button("删除", "skill:remove", 4),
                        button("启用禁用", "skill:enabled", 5),
                        button("仓库新增", "skill:repo:add", 6),
                        button("仓库删除", "skill:repo:remove", 7)),
                true);
        ensureButtonGroup(
                mcp,
                List.of(
                        button("查看", "mcp:query", 1),
                        button("新增", "mcp:add", 2),
                        button("修改", "mcp:edit", 3),
                        button("删除", "mcp:remove", 4),
                        button("启用禁用", "mcp:enabled", 5),
                        button("测试连接", "mcp:test", 6)),
                true);
        ensureButtonGroup(
                agents,
                List.of(
                        button("查看", "agent:custom:query", 1),
                        button("新增", "agent:custom:add", 2),
                        button("修改", "agent:custom:edit", 3),
                        button("删除", "agent:custom:remove", 4),
                        button("测试", "agent:custom:test", 5)),
                true);
        ensureButtonGroup(
                prompt,
                List.of(
                        button("查看", "prompt:query", 1),
                        button("修改", "prompt:edit", 2)),
                true);
        ensureButtonGroup(
                knowledge,
                List.of(
                        button("查看", "knowledge:query", 1),
                        button("修改", "knowledge:edit", 2),
                        button("新增", "knowledge:add", 3),
                        button("删除", "knowledge:remove", 4),
                        button("上传", "knowledge:upload", 5),
                        button("下载", "knowledge:download", 6),
                        button("启用禁用", "knowledge:enabled", 7),
                        button("重新索引", "knowledge:reindex", 8)),
                true);
        ensureButtonGroup(
                myDocuments,
                List.of(
                        button("上传", "my:document:upload", 1),
                        button("打开", "my:document:open", 2),
                        button("下载", "my:document:download", 3),
                        button("删除", "my:document:remove", 4)),
                true);

        SysMenuEntity platform =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "平台配置".equals(menu.getMenuName()))
                        .findFirst()
                        .orElseGet(
                                () -> {
                                    SysMenuEntity menu = new SysMenuEntity();
                                    menu.setParentId(root.getId());
                                    menu.setMenuName("平台配置");
                                    menu.setOrderNum(8);
                                    menu.setPath("/platform-config");
                                    menu.setComponent("Layout");
                                    menu.setMenuType("C");
                                    menu.setIcon("setting");
                                    return menus.save(menu);
                                });
        ensureButtonGroup(
                platform,
                List.of(
                        button("沙箱配置", "system:sandbox:view", 1)),
                true);
    }

    /** 确保功能菜单存在并返回实体，字段变化时更新。 */
    private SysMenuEntity ensureFeatureMenu(
            SysMenuEntity parent,
            String name,
            String path,
            String component,
            String perms,
            int orderNum) {
        SysMenuEntity menu = menus.findFirstByPerms(perms).orElseGet(SysMenuEntity::new);
        boolean changed =
                !parent.getId().equals(menu.getParentId())
                        || !name.equals(menu.getMenuName())
                        || !path.equals(menu.getPath())
                        || !component.equals(menu.getComponent())
                        || !"C".equals(menu.getMenuType())
                        || !"0".equals(menu.getVisible())
                        || !"0".equals(menu.getStatus())
                        || !Integer.valueOf(orderNum).equals(menu.getOrderNum());
        if (!changed) {
            return menu;
        }
        menu.setParentId(parent.getId());
        menu.setMenuName(name);
        menu.setOrderNum(orderNum);
        menu.setPath(path);
        menu.setComponent(component);
        menu.setMenuType("C");
        menu.setVisible("0");
        menu.setStatus("0");
        menu.setPerms(perms);
        menu.setIcon(null);
        menu.touch();
        return menus.save(menu);
    }

    /** 补齐系统管理页面中的按钮权限，并绑定到超级管理员。 */
    private void ensureSystemButtonMenus() {
        ensureButtonGroup(
                "system:menu:list",
                List.of(
                        button("新增", "system:menu:add", 1),
                        button("修改", "system:menu:edit", 2),
                        button("删除", "system:menu:remove", 3)));
        ensureButtonGroup(
                "system:role:list",
                List.of(
                        button("新增", "system:role:add", 1),
                        button("修改", "system:role:edit", 2),
                        button("删除", "system:role:remove", 3)));
        ensureButtonGroup(
                "system:user:list",
                List.of(
                        button("新增", "system:user:add", 1),
                        button("修改", "system:user:edit", 2),
                        button("删除", "system:user:remove", 3),
                        button("重置密码", "system:user:resetPwd", 4)));
        ensureButtonGroup(
                "system:dept:list",
                List.of(
                        button("新增", "system:dept:add", 1),
                        button("修改", "system:dept:edit", 2),
                        button("删除", "system:dept:remove", 3)));
    }

    /** 增加运维统一模型配置菜单及编辑权限。 */
    private void ensureModelConfigMenu() {
        SysMenuEntity operations =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "/system".equals(menu.getPath()))
                        .findFirst()
                        .orElse(null);
        if (operations == null) return;
        SysMenuEntity modelMenu =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "/system/model".equals(menu.getPath()))
                        .findFirst()
                        .orElseGet(SysMenuEntity::new);
        modelMenu.setParentId(operations.getId());
        modelMenu.setMenuName("模型配置");
        modelMenu.setOrderNum(5);
        modelMenu.setPath("/system/model");
        modelMenu.setComponent("ModelConfigView");
        modelMenu.setMenuType("C");
        modelMenu.setVisible("0");
        modelMenu.setStatus("0");
        modelMenu.setPerms("system:model:manage");
        modelMenu.setIcon("setting");
        modelMenu.touch();
        modelMenu = menus.save(modelMenu);
        ensureButtonGroup(
                modelMenu,
                List.of(button("修改模型配置", "system:model:edit", 1)),
                false);
        linkMenusToAdmin(List.of(modelMenu));
    }

    /** 增加架构图授权码管理菜单及操作权限，仅绑定管理员角色。 */
    private void ensureAccessCodeMenu() {
        SysMenuEntity operations =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "/system".equals(menu.getPath()))
                        .findFirst()
                        .orElse(null);
        if (operations == null) return;
        SysMenuEntity accessCodeMenu =
                menus.findFirstByPerms("system:access-code:list")
                        .orElseGet(SysMenuEntity::new);
        accessCodeMenu.setParentId(operations.getId());
        accessCodeMenu.setMenuName("授权码管理");
        accessCodeMenu.setOrderNum(7);
        accessCodeMenu.setPath("/system/access-codes");
        accessCodeMenu.setComponent("AccessCodesView");
        accessCodeMenu.setMenuType("C");
        accessCodeMenu.setVisible("0");
        accessCodeMenu.setStatus("0");
        accessCodeMenu.setPerms("system:access-code:list");
        accessCodeMenu.setIcon("key");
        accessCodeMenu.touch();
        accessCodeMenu = menus.save(accessCodeMenu);
        ensureButtonGroup(
                accessCodeMenu,
                List.of(
                        button("生成授权码", "system:access-code:add", 1),
                        button("启用/停用", "system:access-code:edit", 2),
                        button("删除授权码", "system:access-code:remove", 3)),
                false);
        linkMenusToAdmin(List.of(accessCodeMenu));
    }

    /** 增加 Durable 执行排查菜单与控制权限。 */
    private void ensureDurableMenus() {
        SysMenuEntity operations =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "/system".equals(menu.getPath()))
                        .findFirst()
                        .orElse(null);
        if (operations == null) {
            return;
        }
        SysMenuEntity durable =
                menus.findFirstByPerms("durable:view")
                        .orElseGet(
                                () -> {
                                    SysMenuEntity menu = new SysMenuEntity();
                                    menu.setParentId(operations.getId());
                                    menu.setMenuName("执行排查");
                                    menu.setOrderNum(5);
                                    menu.setPath("/durable");
                                    menu.setComponent("DurableView");
                                    menu.setMenuType("C");
                                    menu.setPerms("durable:view");
                                    menu.setIcon("trace");
                                    return menus.save(menu);
                                });
        if (!Integer.valueOf(6).equals(durable.getOrderNum())) {
            durable.setOrderNum(6);
            durable.touch();
            menus.save(durable);
        }
        ensureButtonGroup(
                durable,
                List.of(
                        button("控制执行", "durable:control", 1),
                        button("检查点操作", "durable:checkpoint", 2)),
                false);
        linkMenusToAdmin(List.of(durable));
        linkMenusToRole("common", List.of(durable));
    }

    /** 增加运维数字人管理菜单，配置、形象和试听权限分别授权。 */
    private void ensureDigitalHumanMenu() {
        SysMenuEntity operations =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "/system".equals(menu.getPath()))
                        .findFirst()
                        .orElse(null);
        if (operations == null) return;
        SysMenuEntity digitalHumanMenu =
                menus.findFirstByPerms("system:digital-human:list")
                        .orElseGet(SysMenuEntity::new);
        digitalHumanMenu.setParentId(operations.getId());
        digitalHumanMenu.setMenuName("数字人管理");
        digitalHumanMenu.setOrderNum(8);
        digitalHumanMenu.setPath("/system/digital-humans");
        digitalHumanMenu.setComponent("DigitalHumanView");
        digitalHumanMenu.setMenuType("C");
        digitalHumanMenu.setVisible("0");
        digitalHumanMenu.setStatus("0");
        digitalHumanMenu.setPerms("system:digital-human:list");
        digitalHumanMenu.setIcon("video-camera");
        digitalHumanMenu.touch();
        digitalHumanMenu = menus.save(digitalHumanMenu);
        ensureButtonGroup(
                digitalHumanMenu,
                List.of(
                        button("新增数字人配置", "system:digital-human:add", 1),
                        button("编辑数字人配置", "system:digital-human:edit", 2),
                        button("删除数字人配置", "system:digital-human:remove", 3),
                        button("设为默认数字人", "system:digital-human:default", 4),
                        button("定制数字人形象", "system:digital-human:avatar:add", 5),
                        button("编辑数字人形象", "system:digital-human:avatar:edit", 6),
                        button("删除数字人形象", "system:digital-human:avatar:remove", 7),
                        button("试听音色", "system:digital-human:voice:preview", 8),
                        button("克隆音色", "system:digital-human:voice:clone", 9)),
                false);
        linkMenusToAdmin(List.of(digitalHumanMenu));
    }

    /** 增加“我的数字人”实时语音对话入口，普通角色与管理员默认可用。 */
    private void ensureMyDigitalHumanFeatureMenu() {
        SysMenuEntity root =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "/business".equals(menu.getPath()))
                        .findFirst()
                        .orElse(null);
        if (root == null) return;
        SysMenuEntity menu =
                menus.findFirstByPerms("digital-human:chat:use")
                        .orElseGet(SysMenuEntity::new);
        menu.setParentId(root.getId());
        menu.setMenuName("我的数字人");
        menu.setOrderNum(11);
        menu.setPath("/my-digital-human");
        menu.setComponent("MyDigitalHumanView");
        menu.setMenuType("C");
        menu.setVisible("0");
        menu.setStatus("0");
        menu.setPerms("digital-human:chat:use");
        menu.setIcon("video-camera");
        menu.touch();
        menu = menus.save(menu);
        linkMenusToAdmin(List.of(menu));
        linkMenusToRole("common", List.of(menu));
    }

    /** 增加运维 3D 场景管理与业务侧 3D 实景空间入口，并与现有权限树合并。 */
    private void ensureGaussianSceneMenus() {
        if (!gaussianSceneProperties.isEnabled()) return;
        SysMenuEntity operations =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "/system".equals(menu.getPath()))
                        .findFirst()
                        .orElse(null);
        if (operations != null) {
            SysMenuEntity adminMenu =
                    menus.findFirstByPerms("system:gaussian-scene:list")
                            .orElseGet(SysMenuEntity::new);
            adminMenu.setParentId(operations.getId());
            adminMenu.setMenuName("3D场景管理");
            adminMenu.setOrderNum(9);
            adminMenu.setPath("/system/gaussian-scenes");
            adminMenu.setComponent("GaussianSceneAdminView");
            adminMenu.setMenuType("C");
            adminMenu.setVisible("0");
            adminMenu.setStatus("0");
            adminMenu.setPerms("system:gaussian-scene:list");
            adminMenu.setIcon("picture");
            adminMenu.touch();
            adminMenu = menus.save(adminMenu);
            ensureButtonGroup(
                    adminMenu,
                    List.of(
                            button("新增 3D 场景", "system:gaussian-scene:add", 1),
                            button("编辑 3D 场景", "system:gaussian-scene:edit", 2),
                            button("删除 3D 场景", "system:gaussian-scene:remove", 3),
                            button("发布 3D 场景", "system:gaussian-scene:publish", 4),
                            button("上传场景资源", "system:gaussian-scene:asset:upload", 5),
                            button("视频生成 3D 场景", "system:gaussian-scene:video:generate", 6)),
                    false);
            linkMenusToAdmin(List.of(adminMenu));
        }

        SysMenuEntity businessRoot =
                menus.findAllByOrderByOrderNumAscIdAsc().stream()
                        .filter(menu -> "/business".equals(menu.getPath()))
                        .findFirst()
                        .orElse(null);
        if (businessRoot == null) return;
        SysMenuEntity userMenu =
                menus.findFirstByPerms("gaussian-scene:list")
                        .orElseGet(SysMenuEntity::new);
        userMenu.setParentId(businessRoot.getId());
        userMenu.setMenuName("3D实景空间");
        userMenu.setOrderNum(12);
        userMenu.setPath("/gaussian-scenes");
        userMenu.setComponent("GaussianScenesView");
        userMenu.setMenuType("C");
        userMenu.setVisible("0");
        userMenu.setStatus("0");
        userMenu.setPerms("gaussian-scene:list");
        userMenu.setIcon("picture");
        userMenu.touch();
        userMenu = menus.save(userMenu);
        linkMenusToAdmin(List.of(userMenu));
        linkMenusToRole("common", List.of(userMenu));
        ensureButtonGroup(
                userMenu,
                List.of(button("查看 3D 场景", "gaussian-scene:view", 1)),
                true);
    }

    /** 按父权限标识补齐按钮组。 */
    private void ensureButtonGroup(String parentPerms, List<ButtonDefinition> definitions) {
        ensureButtonGroup(parentPerms, definitions, false);
    }

    /** 按父权限标识补齐按钮组，可选授权普通角色。 */
    private void ensureButtonGroup(
            String parentPerms,
            List<ButtonDefinition> definitions,
            boolean grantCommon) {
        SysMenuEntity parent = menus.findFirstByPerms(parentPerms).orElse(null);
        if (parent == null) {
            return;
        }
        ensureButtonGroup(parent, definitions, grantCommon);
    }

    /** 在父菜单下补齐按钮并绑定角色。 */
    private void ensureButtonGroup(
            SysMenuEntity parent,
            List<ButtonDefinition> definitions,
            boolean grantCommon) {
        List<EnsuredButton> ensured =
                definitions.stream()
                        .map(
                                definition ->
                                        ensureButtonMenu(
                                                parent,
                                                definition.name(),
                                                definition.perms(),
                                                definition.orderNum()))
                        .toList();
        List<SysMenuEntity> buttons = ensured.stream().map(EnsuredButton::menu).toList();
        linkMenusToAdmin(buttons);
        if (grantCommon) {
            List<SysMenuEntity> created =
                    ensured.stream()
                            .filter(EnsuredButton::created)
                            .map(EnsuredButton::menu)
                            .toList();
            linkMenusToRole("common", created);
        }
    }

    /** 确保按钮菜单存在，返回实体与是否新建。 */
    private EnsuredButton ensureButtonMenu(
            SysMenuEntity parent, String name, String perms, int orderNum) {
        SysMenuEntity button =
                menus.findFirstByPerms(perms)
                        .orElseGet(SysMenuEntity::new);
        boolean created = button.getId() == null;
        boolean changed =
                created
                        || !parent.getId().equals(button.getParentId())
                        || !name.equals(button.getMenuName())
                        || !Integer.valueOf(orderNum).equals(button.getOrderNum())
                        || !"F".equals(button.getMenuType())
                        || !"0".equals(button.getVisible())
                        || !"0".equals(button.getStatus())
                        || button.getPath() != null
                        || button.getComponent() != null
                        || button.getIcon() != null;
        if (!changed) {
            return new EnsuredButton(button, false);
        }
        button.setParentId(parent.getId());
        button.setMenuName(name);
        button.setOrderNum(orderNum);
        button.setPath(null);
        button.setComponent(null);
        button.setMenuType("F");
        button.setVisible("0");
        button.setStatus("0");
        button.setPerms(perms);
        button.setIcon(null);
        button.touch();
        return new EnsuredButton(menus.save(button), created);
    }

    /** 将菜单绑定到超级管理员角色。 */
    private void linkMenusToAdmin(List<SysMenuEntity> menuList) {
        linkMenusToRole("admin", menuList);
    }

    /** 将菜单增量绑定到指定角色。 */
    private void linkMenusToRole(String roleKey, List<SysMenuEntity> menuList) {
        if (menuList.isEmpty()) {
            return;
        }
        SysRoleEntity role =
                roles.findAllByOrderByRoleSortAscIdAsc().stream()
                        .filter(item -> roleKey.equals(item.getRoleKey()))
                        .findFirst()
                        .orElse(null);
        if (role == null) {
            return;
        }
        Set<Long> linked =
                roleMenus.findByRoleId(role.getId()).stream()
                        .map(SysRoleMenuEntity::getMenuId)
                        .collect(Collectors.toSet());
        for (SysMenuEntity menu : menuList) {
            if (linked.add(menu.getId())) {
                linkRoleMenu(role.getId(), menu.getId());
            }
        }
    }

    /** 构造按钮定义。 */
    private ButtonDefinition button(String name, String perms, int orderNum) {
        return new ButtonDefinition(name, perms, orderNum);
    }

    /** 按钮菜单定义。 */
    private record ButtonDefinition(String name, String perms, int orderNum) {}

    /** 按钮菜单确保结果：实体与是否新建。 */
    private record EnsuredButton(SysMenuEntity menu, boolean created) {}

    /** 写入角色菜单关联记录。 */
    private void linkRoleMenu(Long roleId, Long menuId) {
        SysRoleMenuEntity link = new SysRoleMenuEntity();
        link.setRoleId(roleId);
        link.setMenuId(menuId);
        roleMenus.save(link);
    }

    /** 返回概览统计。 */
    public Overview overview() {
        return new Overview(menus.count(), roles.count(), users.count(), depts.count());
    }

    /** 返回全部菜单视图。 */
    public List<MenuView> listMenus() {
        return menus.findAllByOrderByOrderNumAscIdAsc().stream().map(this::toMenuView).toList();
    }

    /** 创建菜单并刷新在线会话权限。 */
    @Transactional
    public MenuView createMenu(MenuInput input) {
        SysMenuEntity entity = new SysMenuEntity();
        applyMenu(entity, input);
        MenuView view = toMenuView(menus.save(entity));
        tokenService.refreshAllSessions();
        return view;
    }

    /** 更新菜单并刷新在线会话权限。 */
    @Transactional
    public MenuView updateMenu(Long id, MenuInput input) {
        SysMenuEntity entity = requireMenu(id);
        if (input.parentId() != null && input.parentId().equals(id)) {
            throw badRequest("菜单不能以自身作为上级");
        }
        applyMenu(entity, input);
        entity.touch();
        MenuView view = toMenuView(menus.save(entity));
        tokenService.refreshAllSessions();
        return view;
    }

    /** 删除菜单及其角色关联。 */
    @Transactional
    public void deleteMenu(Long id) {
        requireMenu(id);
        if (menus.existsByParentId(id)) {
            throw conflict("请先删除下级菜单");
        }
        roleMenus.deleteByMenuId(id);
        menus.deleteById(id);
        tokenService.refreshAllSessions();
    }

    /** 返回全部角色视图，含菜单 ID 集合。 */
    public List<RoleView> listRoles() {
        Map<Long, List<Long>> menuIds = new HashMap<>();
        for (SysRoleMenuEntity link : roleMenus.findAll()) {
            menuIds.computeIfAbsent(link.getRoleId(), key -> new ArrayList<>()).add(link.getMenuId());
        }
        return roles.findAllByOrderByRoleSortAscIdAsc().stream()
                .map(role -> toRoleView(role, menuIds.getOrDefault(role.getId(), List.of())))
                .toList();
    }

    /** 创建角色并绑定菜单。 */
    @Transactional
    public RoleView createRole(RoleInput input) {
        String key = required(input.roleKey(), "角色权限字符");
        if (roles.existsByRoleKey(key)) {
            throw conflict("角色权限字符已存在");
        }
        SysRoleEntity entity = new SysRoleEntity();
        applyRole(entity, input);
        entity = roles.save(entity);
        replaceRoleMenus(entity.getId(), input.menuIds());
        tokenService.refreshAllSessions();
        return toRoleView(entity, input.menuIds());
    }

    /** 更新角色并替换菜单绑定。 */
    @Transactional
    public RoleView updateRole(Long id, RoleInput input) {
        SysRoleEntity entity = requireRole(id);
        String key = required(input.roleKey(), "角色权限字符");
        if (roles.existsByRoleKeyAndIdNot(key, id)) {
            throw conflict("角色权限字符已存在");
        }
        applyRole(entity, input);
        entity.touch();
        entity = roles.save(entity);
        replaceRoleMenus(id, input.menuIds());
        tokenService.refreshAllSessions();
        return toRoleView(entity, input.menuIds());
    }

    /** 删除角色及其关联，超级管理员角色不可删除。 */
    @Transactional
    public void deleteRole(Long id) {
        SysRoleEntity role = requireRole(id);
        if ("admin".equals(role.getRoleKey())) {
            throw conflict("超级管理员角色不能删除");
        }
        roleMenus.deleteByRoleId(id);
        userRoles.deleteByRoleId(id);
        roles.delete(role);
        tokenService.refreshAllSessions();
    }

    /** 返回全部部门视图。 */
    public List<DeptView> listDepts() {
        return depts.findAllByOrderByOrderNumAscIdAsc().stream().map(this::toDeptView).toList();
    }

    /** 创建部门。 */
    @Transactional
    public DeptView createDept(DeptInput input) {
        SysDeptEntity entity = new SysDeptEntity();
        applyDept(entity, input, true);
        return toDeptView(depts.save(entity));
    }

    /** 更新部门并维护祖级链。 */
    @Transactional
    public DeptView updateDept(Long id, DeptInput input) {
        SysDeptEntity entity = requireDept(id);
        applyDept(entity, input, false);
        entity.touch();
        return toDeptView(depts.save(entity));
    }

    /** 删除部门，存在子部门或用户时拒绝。 */
    @Transactional
    public void deleteDept(Long id) {
        requireDept(id);
        if (depts.existsByParentId(id)) {
            throw conflict("请先删除下级部门");
        }
        if (users.findAll().stream().anyMatch(user -> id.equals(user.getDeptId()))) {
            throw conflict("部门下仍有用户，不能删除");
        }
        depts.deleteById(id);
    }

    /** 返回全部用户视图，含角色与部门名称。 */
    public List<UserView> listUsers() {
        List<UserEntity> all = users.findAll();
        Set<Long> userIds = all.stream().map(UserEntity::getId).collect(Collectors.toSet());
        Map<Long, SysRoleEntity> roleMap =
                roles.findAll().stream()
                        .collect(Collectors.toMap(SysRoleEntity::getId, Function.identity()));
        Map<Long, String> deptNames =
                depts.findAll().stream()
                        .collect(Collectors.toMap(SysDeptEntity::getId, SysDeptEntity::getDeptName));
        Map<Long, List<Long>> userRoleIds = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (SysUserRoleEntity link : userRoles.findByUserIdIn(userIds)) {
                userRoleIds.computeIfAbsent(link.getUserId(), key -> new ArrayList<>()).add(link.getRoleId());
            }
        }
        return all.stream()
                .map(
                        user -> {
                            List<Long> roleIds = userRoleIds.getOrDefault(user.getId(), List.of());
                            List<String> roleNames =
                                    roleIds.stream()
                                            .map(roleMap::get)
                                            .filter(java.util.Objects::nonNull)
                                            .map(SysRoleEntity::getRoleName)
                                            .toList();
                            return new UserView(
                                    user.getId(),
                                    user.getUsername(),
                                    user.getNickname(),
                                    user.getDeptId(),
                                    user.getDeptId() == null ? "" : deptNames.getOrDefault(user.getDeptId(), ""),
                                    user.getPhone(),
                                    user.getEmail(),
                                    user.getStatus(),
                                    user.getRemark(),
                                    roleIds,
                                    roleNames,
                                    user.getCreatedAt());
                        })
                .toList();
    }

    /** 创建用户并绑定角色。 */
    @Transactional
    public UserView createUser(UserCreateInput input) {
        String username = required(input.username(), "用户名");
        String password = required(input.password(), "密码");
        if (users.existsByUsername(username)) {
            throw conflict("用户名已存在");
        }
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setCreatedAt(Instant.now());
        user.setWorkspaceDir(".agentscope/workspace");
        applyUser(user, input.nickname(), input.deptId(), input.phone(), input.email(), input.status(), input.remark());
        user = users.save(user);
        Long userId = user.getId();
        replaceUserRoles(userId, input.roleIds());
        tokenService.refreshAllSessions();
        return listUsers().stream().filter(view -> view.id().equals(userId)).findFirst().orElseThrow();
    }

    /** 更新用户并替换角色绑定。 */
    @Transactional
    public UserView updateUser(Long id, UserUpdateInput input) {
        UserEntity user = requireUser(id);
        applyUser(user, input.nickname(), input.deptId(), input.phone(), input.email(), input.status(), input.remark());
        users.save(user);
        replaceUserRoles(id, input.roleIds());
        tokenService.refreshAllSessions();
        return listUsers().stream().filter(view -> view.id().equals(id)).findFirst().orElseThrow();
    }

    /** 重置用户密码并下线其会话。 */
    @Transactional
    public void resetPassword(Long id, String password) {
        UserEntity user = requireUser(id);
        user.setPasswordHash(passwordEncoder.encode(required(password, "新密码")));
        users.save(user);
        tokenService.invalidateUser(id);
    }

    /** 删除用户并下线其会话，禁止删除当前登录用户。 */
    @Transactional
    public void deleteUser(Long id, String currentUsername) {
        UserEntity user = requireUser(id);
        if (user.getUsername().equals(currentUsername)) {
            throw conflict("不能删除当前登录用户");
        }
        userRoles.deleteByUserId(id);
        tokenService.invalidateUser(id);
        users.delete(user);
    }

    /** 应用菜单输入到实体并校验父菜单。 */
    private void applyMenu(SysMenuEntity entity, MenuInput input) {
        Long parentId = input.parentId() == null ? 0L : input.parentId();
        if (parentId > 0) {
            requireMenu(parentId);
        }
        entity.setParentId(parentId);
        entity.setMenuName(required(input.menuName(), "菜单名称"));
        entity.setOrderNum(input.orderNum());
        entity.setPath(trim(input.path()));
        entity.setComponent(trim(input.component()));
        entity.setMenuType(normalizeChoice(input.menuType(), Set.of("M", "C", "F"), "C"));
        entity.setVisible(normalizeChoice(input.visible(), Set.of("0", "1"), "0"));
        entity.setStatus(normalizeChoice(input.status(), Set.of("0", "1"), "0"));
        entity.setPerms(trim(input.perms()));
        entity.setIcon(trim(input.icon()));
    }

    /** 应用角色输入到实体。 */
    private void applyRole(SysRoleEntity entity, RoleInput input) {
        entity.setRoleName(required(input.roleName(), "角色名称"));
        entity.setRoleKey(required(input.roleKey(), "角色权限字符"));
        entity.setRoleSort(input.roleSort());
        entity.setDataScope(normalizeChoice(input.dataScope(), Set.of("1", "2", "3", "4", "5"), "1"));
        entity.setStatus(normalizeChoice(input.status(), Set.of("0", "1"), "0"));
        entity.setRemark(trim(input.remark()));
    }

    /** 应用部门输入到实体，更新时同步下级祖级链。 */
    private void applyDept(SysDeptEntity entity, DeptInput input, boolean creating) {
        Long parentId = input.parentId() == null ? 0L : input.parentId();
        Long ownId = entity.getId();
        if (parentId > 0 && parentId.equals(ownId)) {
            throw badRequest("部门不能以自身作为上级");
        }
        String ancestors = "0";
        if (parentId > 0) {
            SysDeptEntity parent = requireDept(parentId);
            if (ownId != null && ("," + parent.getAncestors() + ",").contains("," + ownId + ",")) {
                throw badRequest("不能把部门移动到自己的下级");
            }
            ancestors = parent.getAncestors() + "," + parent.getId();
        }
        if (!creating && ownId != null && !entity.getAncestors().equals(ancestors)) {
            String oldPrefix = entity.getAncestors() + "," + ownId;
            String newPrefix = ancestors + "," + ownId;
            for (SysDeptEntity descendant : depts.findAll()) {
                String value = descendant.getAncestors();
                if (value.equals(oldPrefix) || value.startsWith(oldPrefix + ",")) {
                    descendant.setAncestors(newPrefix + value.substring(oldPrefix.length()));
                    descendant.touch();
                    depts.save(descendant);
                }
            }
        }
        entity.setParentId(parentId);
        entity.setAncestors(ancestors);
        entity.setDeptName(required(input.deptName(), "部门名称"));
        entity.setOrderNum(input.orderNum());
        entity.setLeader(trim(input.leader()));
        entity.setPhone(trim(input.phone()));
        entity.setEmail(trim(input.email()));
        entity.setStatus(normalizeChoice(input.status(), Set.of("0", "1"), "0"));
    }

    /** 应用用户基础信息输入到实体。 */
    private void applyUser(
            UserEntity user,
            String nickname,
            Long deptId,
            String phone,
            String email,
            String status,
            String remark) {
        if (deptId != null && deptId > 0) {
            requireDept(deptId);
        }
        user.setNickname(trimOrNull(nickname));
        user.setDeptId(deptId == null || deptId <= 0 ? null : deptId);
        user.setPhone(trim(phone));
        user.setEmail(trim(email));
        user.setStatus(normalizeChoice(status, Set.of("0", "1"), "0"));
        user.setRemark(trim(remark));
    }

    /** 替换用户角色绑定。 */
    private void replaceUserRoles(Long userId, List<Long> roleIds) {
        userRoles.deleteByUserId(userId);
        userRoles.flush();
        if (roleIds == null || roleIds.isEmpty()) return;
        Set<Long> valid =
                roles.findAllById(new LinkedHashSet<>(roleIds)).stream()
                        .map(SysRoleEntity::getId)
                        .collect(Collectors.toSet());
        for (Long roleId : valid) {
            SysUserRoleEntity link = new SysUserRoleEntity();
            link.setUserId(userId);
            link.setRoleId(roleId);
            userRoles.save(link);
        }
    }

    /** 替换角色菜单绑定。 */
    private void replaceRoleMenus(Long roleId, List<Long> menuIds) {
        roleMenus.deleteByRoleId(roleId);
        roleMenus.flush();
        if (menuIds == null || menuIds.isEmpty()) return;
        Set<Long> valid =
                menus.findAllById(new LinkedHashSet<>(menuIds)).stream()
                        .map(SysMenuEntity::getId)
                        .collect(Collectors.toSet());
        for (Long menuId : valid) {
            SysRoleMenuEntity link = new SysRoleMenuEntity();
            link.setRoleId(roleId);
            link.setMenuId(menuId);
            roleMenus.save(link);
        }
    }

    /** 构造初始化用菜单实体。 */
    private SysMenuEntity menu(
            Long parentId,
            String name,
            int order,
            String path,
            String type,
            String perms,
            String icon) {
        SysMenuEntity entity = new SysMenuEntity();
        entity.setParentId(parentId);
        entity.setMenuName(name);
        entity.setOrderNum(order);
        entity.setPath(path);
        entity.setComponent("Layout");
        entity.setMenuType(type);
        entity.setPerms(perms);
        entity.setIcon(icon);
        return entity;
    }

    /** 菜单实体转视图对象。 */
    private MenuView toMenuView(SysMenuEntity entity) {
        return new MenuView(
                entity.getId(),
                entity.getParentId(),
                entity.getMenuName(),
                entity.getOrderNum(),
                entity.getPath(),
                entity.getComponent(),
                entity.getMenuType(),
                entity.getVisible(),
                entity.getStatus(),
                entity.getPerms(),
                entity.getIcon(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    /** 角色实体转视图对象。 */
    private RoleView toRoleView(SysRoleEntity entity, List<Long> menuIds) {
        return new RoleView(
                entity.getId(),
                entity.getRoleName(),
                entity.getRoleKey(),
                entity.getRoleSort(),
                entity.getDataScope(),
                entity.getStatus(),
                entity.getRemark(),
                menuIds == null ? List.of() : menuIds,
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    /** 部门实体转视图对象。 */
    private DeptView toDeptView(SysDeptEntity entity) {
        return new DeptView(
                entity.getId(),
                entity.getParentId(),
                entity.getAncestors(),
                entity.getDeptName(),
                entity.getOrderNum(),
                entity.getLeader(),
                entity.getPhone(),
                entity.getEmail(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    /** 校验并返回菜单，不存在时 404。 */
    private SysMenuEntity requireMenu(Long id) {
        return menus.findById(id).orElseThrow(() -> notFound("菜单不存在"));
    }

    /** 校验并返回角色，不存在时 404。 */
    private SysRoleEntity requireRole(Long id) {
        return roles.findById(id).orElseThrow(() -> notFound("角色不存在"));
    }

    /** 校验并返回部门，不存在时 404。 */
    private SysDeptEntity requireDept(Long id) {
        return depts.findById(id).orElseThrow(() -> notFound("部门不存在"));
    }

    /** 校验并返回用户，不存在时 404。 */
    private UserEntity requireUser(Long id) {
        return users.findById(id).orElseThrow(() -> notFound("用户不存在"));
    }

    /** 校验必填字符串并修剪。 */
    private static String required(String value, String label) {
        if (!StringUtils.hasText(value)) {
            throw badRequest(label + "不能为空");
        }
        return value.trim();
    }

    /** 修剪字符串，空值返回空串。 */
    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    /** 修剪字符串，空值返回 null。 */
    private static String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /** 归一化枚举选择，非法值回退默认。 */
    private static String normalizeChoice(String value, Set<String> choices, String fallback) {
        String normalized = trim(value).toUpperCase();
        return choices.contains(normalized) ? normalized : fallback;
    }

    /** 构造 400 响应异常。 */
    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    /** 构造 409 响应异常。 */
    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    /** 构造 404 响应异常。 */
    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}

