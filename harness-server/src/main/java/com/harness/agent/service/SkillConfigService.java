package com.harness.agent.service;

import com.harness.agent.kernel.SkillConfigProvider;
import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.SkillFilter;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.skill.repository.ClasspathSkillRepository;
import io.agentscope.core.skill.repository.FileSystemSkillRepository;
import io.agentscope.core.skill.repository.GitSkillRepository;
import io.agentscope.core.skill.repository.mysql.MysqlSkillRepository;
import io.agentscope.core.skill.util.MarkdownSkillParser;
import io.agentscope.core.skill.util.MarkdownSkillParser.ParsedMarkdown;
import io.agentscope.core.skill.util.SkillFileSystemHelper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.harness.agent.entity.DisabledSkillEntity;
import com.harness.agent.entity.ManualSkillEntity;
import com.harness.agent.entity.ManualSkillResourceEntity;
import com.harness.agent.entity.SkillRepositoryEntity;
import com.harness.agent.entity.SkillRepositoryType;
import com.harness.agent.entity.SkillScopeEntity;
import com.harness.agent.repository.DisabledSkillRepo;
import com.harness.agent.repository.ManualSkillRepo;
import com.harness.agent.repository.ManualSkillResourceRepo;
import com.harness.agent.repository.PostgresManualSkillRepository;
import com.harness.agent.repository.SingleSkillDirectoryRepository;
import com.harness.agent.repository.SkillRepositoryRepo;
import com.harness.agent.repository.SkillScopeRepo;
import com.harness.agent.repository.SingleSkillDirectoryRepository;
import com.harness.agent.repository.SynchronizedAgentSkillRepository;
import com.harness.agent.skill.SkillConfigChangedEvent;
import com.harness.agent.skill.SkillProperties;

/** 管理已配置的技能仓库以及技能的启用/禁用过滤器。 */
@Service
public class SkillConfigService implements SkillConfigProvider {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(SkillConfigService.class);
    /** 合法技能名称正则。 */
    private static final Pattern SKILL_NAME =
            Pattern.compile("[a-z0-9][a-z0-9-]{0,63}");
    /** SKILL.md 内容最大长度。 */
    private static final int MAX_CONTENT_LENGTH = 256 * 1024;
    /** 单技能允许的最大附件数量。 */
    private static final int MAX_RESOURCE_COUNT = 200;
    /** 单技能附件总字节数上限。 */
    private static final long MAX_RESOURCE_TOTAL_BYTES = 15L * 1024 * 1024;

    /** 手动技能附件输入。 */
    public record SkillResourceInput(String path, String content, boolean binary) {}

	/** 技能仓库实体仓储。 */
    private final SkillRepositoryRepo repositories;
	/** 禁用技能仓储。 */
    private final DisabledSkillRepo disabledSkills;
	/** 手动技能仓储。 */
    private final ManualSkillRepo manualSkills;
	/** 技能应用范围仓储。 */
    private final SkillScopeRepo scopes;
	/** 手动技能附件仓储。 */
    private final ManualSkillResourceRepo resources;
	/** 技能相关配置属性。 */
    private final SkillProperties properties;
	/** 技能配置变化事件发布器。 */
    private final ApplicationEventPublisher events;
	/** 同一 Git 仓库的本地缓存可能被并发读取，按缓存目录共享同步锁。 */
    private final Map<Path, Object> gitRepositoryLocks = new ConcurrentHashMap<>();

	/** 构造器注入技能仓库、禁用技能与配置属性。 */
    public SkillConfigService(
            SkillRepositoryRepo repositories,
            DisabledSkillRepo disabledSkills,
            ManualSkillRepo manualSkills,
            SkillScopeRepo scopes,
            ManualSkillResourceRepo resources,
            SkillProperties properties,
            ApplicationEventPublisher events) {
        this.repositories = repositories;
        this.disabledSkills = disabledSkills;
        this.manualSkills = manualSkills;
        this.scopes = scopes;
        this.resources = resources;
        this.properties = properties;
        this.events = events;
    }

	/** 列出全部技能仓库及其技能数量（构建失败时附带错误信息）。 */
    public List<Map<String, Object>> listRepositories() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (SkillRepositoryEntity entity : repositories.findAllByOrderByIdAsc()) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("id", entity.getId());
            view.put("type", entity.getType());
            view.put("location", entity.getLocation());
            try {
                AgentSkillRepository repo = build(entity);
                view.put("skillCount", repo.getAllSkills().size());
            } catch (Exception e) {
                view.put("error", e.getMessage());
            }
            result.add(view);
        }
        return result;
    }

	/** 新增技能仓库，构建失败时回滚删除并抛错。 */
    public Map<String, Object> addRepository(String type, String location) {
        SkillRepositoryType repositoryType = SkillRepositoryType.fromId(type);
        if (location == null || location.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "位置不能为空");
        }
        SkillRepositoryEntity entity = new SkillRepositoryEntity();
        entity.setType(repositoryType.id());
        entity.setLocation(location.trim());
        entity.setCreatedAt(Instant.now());
        repositories.save(entity);
        try {
            try (AgentSkillRepository repository = build(entity)) {
                if (repository.getAllSkills().isEmpty()) {
                    throw new IllegalArgumentException(
                            "仓库中未找到可用技能，请检查 SKILL.md 的位置、命名和 YAML 元数据");
                }
            }
        } catch (Exception e) {
            repositories.delete(entity);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        publishChanged("新增技能仓库");
        return view(entity);
    }

	/** 按 id 删除技能仓库。 */
    public void deleteRepository(Long id) {
        repositories.deleteById(id);
        publishChanged("删除技能仓库");
    }

	/** 列出全部技能及其启用状态。 */
    public List<Map<String, Object>> listSkills() {
        Set<String> disabled = disabledNames();
        List<Map<String, Object>> result = new ArrayList<>();
        for (ManualSkillEntity entity : manualSkills.findAllByOrderByIdAsc()) {
            try {
                AgentSkill skill = toManualSkill(entity);
                result.add(
                        manualView(
                                skill,
                                entity,
                                !disabled.contains(skill.getName()),
                                defaultAvailable(skill.getName())));
            } catch (Exception e) {
                log.warn("Failed to parse manual skill {}", entity.getName(), e);
            }
        }
        for (SkillRepositoryEntity entity : repositories.findAllByOrderByIdAsc()) {
            try {
                AgentSkillRepository repo = build(entity);
                for (AgentSkill skill : repo.getAllSkills()) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", skill.getName());
                    item.put("description", skill.getDescription());
                    item.put("source", source(entity, skill));
                    item.put("repoId", entity.getId());
                    item.put("enabled", !disabled.contains(skill.getName()));
                    item.put("defaultAvailable", defaultAvailable(skill.getName()));
                    result.add(item);
                }
            } catch (Exception e) {
                log.warn("Failed to list skills for repo {}", entity.getLocation(), e);
            }
        }
        return result;
    }

	/** 设置技能的启用/禁用状态。 */
    public void setSkillEnabled(String name, boolean enabled) {
        if (enabled) {
            disabledSkills.deleteByName(name);
        } else if (disabledSkills.findByName(name).isEmpty()) {
            DisabledSkillEntity entity = new DisabledSkillEntity();
            entity.setName(name);
            disabledSkills.save(entity);
        }
        publishChanged(enabled ? "启用技能" : "停用技能");
    }

	/** 从显式选择的技能中剔除已禁用项。 */
    public List<String> enabledSelected(List<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        Set<String> disabled = disabledNames();
        return names.stream()
                .filter(name -> name != null && !name.isBlank())
                .filter(name -> !disabled.contains(name))
                .distinct()
                .toList();
    }

	/** 切换技能是否在普通对话中默认可用。 */
    public Map<String, Object> setSkillDefault(String name, boolean defaultAvailable) {
        getSkillDetail(name);
        if (defaultAvailable) {
            scopes.findById(name).ifPresent(scopes::delete);
        } else {
            SkillScopeEntity scope =
                    scopes.findById(name).orElseGet(SkillScopeEntity::new);
            scope.setName(name);
            scope.setDefaultAvailable(false);
            scope.setUpdatedAt(Instant.now());
            scopes.save(scope);
        }
        publishChanged(defaultAvailable ? "设为默认技能" : "设为自定义智能体专用技能");
        return getSkillDetail(name);
    }

	/** 查看技能详情及完整内容。 */
    public Map<String, Object> getSkillDetail(String name) {
        for (ManualSkillEntity entity : manualSkills.findAllByOrderByIdAsc()) {
            if (entity.getName().equalsIgnoreCase(name)) {
                AgentSkill skill = toManualSkill(entity);
                Map<String, Object> detail =
                        manualView(
                                skill,
                                entity,
                                disabledSkills.findByName(skill.getName()).isEmpty(),
                                defaultAvailable(skill.getName()));
                detail.put("content", entity.getContent());
                detail.put("resources", resourceViews(entity.getName()));
                return detail;
            }
        }
        for (SkillRepositoryEntity entity : repositories.findAllByOrderByIdAsc()) {
            try {
                AgentSkillRepository repo = build(entity);
                AgentSkill skill = repo.getSkill(name);
                if (skill == null) {
                    continue;
                }
                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("name", skill.getName());
                detail.put("description", skill.getDescription());
                detail.put("source", source(entity, skill));
                detail.put("repoId", entity.getId());
                detail.put("enabled", disabledSkills.findByName(skill.getName()).isEmpty());
                detail.put("defaultAvailable", defaultAvailable(skill.getName()));
                detail.put("manual", false);
                detail.put(
                        "content",
                        MarkdownSkillParser.generate(
                                skill.getMetadata(), skill.getSkillContent()));
                detail.put(
                        "resources",
                        skill.getResourcePaths().stream()
                                .sorted()
                                .map(
                                        path -> {
                                            Map<String, Object> view = new LinkedHashMap<>();
                                            String value = skill.getResource(path);
                                            view.put("path", path);
                                            view.put(
                                                    "sizeBytes",
                                                    value == null
                                                            ? 0
                                                            : value.startsWith("base64:")
                                                                    ? (value.length() - 7) * 3 / 4
                                                                    : value.getBytes(
                                                                                    java.nio.charset
                                                                                            .StandardCharsets
                                                                                            .UTF_8)
                                                                            .length);
                                            view.put(
                                                    "binary",
                                                    value != null && value.startsWith("base64:"));
                                            return view;
                                        })
                                .toList());
                return detail;
            } catch (Exception e) {
                log.debug("Failed to read skill {} from repository {}", name, entity.getLocation(), e);
            }
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "技能不存在");
    }

	/** 修改手动创建技能；仓库来源技能保持只读。 */
    @Transactional
    public Map<String, Object> updateManualSkill(
            String name,
            String description,
            String versionNote,
            String content,
            List<SkillResourceInput> resourceInputs,
            List<String> removeResources) {
        ManualSkillEntity entity =
                manualSkills
                        .findByNameIgnoreCase(name)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.BAD_REQUEST,
                                                "只能修改手动创建的技能"));
        String normalizedDescription = description == null ? "" : description.trim();
        validateManualContent(normalizedDescription, content);
        entity.setDescription(normalizedDescription);
        entity.setVersionNote(
                versionNote == null || versionNote.isBlank() ? null : versionNote.trim());
        entity.setContent(content);
        entity.setUpdatedAt(Instant.now());
        try {
            List<PreparedResource> prepared = prepareResources(resourceInputs);
            toManualSkill(entity);
            ManualSkillEntity saved = manualSkills.save(entity);
            deleteResources(saved.getName(), removeResources);
            saveResources(saved.getName(), prepared);
            publishChanged("修改手动技能");
            Map<String, Object> detail =
                    manualView(
                            toManualSkill(saved),
                            saved,
                            disabledSkills.findByName(saved.getName()).isEmpty(),
                            defaultAvailable(saved.getName()));
            detail.put("content", saved.getContent());
            return detail;
        } catch (Exception e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "SKILL.md 解析失败：" + e.getMessage());
        }
    }

	/** 删除手动创建技能及其启停、应用范围设置。 */
    @Transactional
    public void deleteManualSkill(String name) {
        ManualSkillEntity entity =
                manualSkills
                        .findByNameIgnoreCase(name)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.BAD_REQUEST,
                                                "只能删除手动创建的技能"));
        manualSkills.delete(entity);
        resources.deleteBySkillName(entity.getName());
        disabledSkills.deleteByName(entity.getName());
        scopes.findById(entity.getName()).ifPresent(scopes::delete);
        publishChanged("删除手动技能");
    }

	/** 手动创建技能并保存到 PostgreSQL。 */
    @Transactional
    public Map<String, Object> createManualSkill(
            String name,
            String description,
            String versionNote,
            String content,
            List<SkillResourceInput> resourceInputs) {
        String normalizedName = name == null ? "" : name.trim();
        String normalizedDescription = description == null ? "" : description.trim();
        if (!SKILL_NAME.matcher(normalizedName).matches()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "技能名称仅支持小写字母、数字和短横线，长度不超过 64");
        }
        validateManualContent(normalizedDescription, content);
        if (manualSkills.existsByNameIgnoreCase(normalizedName)
                || configuredSkillExists(normalizedName)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同名技能已存在");
        }

        ManualSkillEntity entity = new ManualSkillEntity();
        entity.setName(normalizedName);
        entity.setDescription(normalizedDescription);
        entity.setVersionNote(
                versionNote == null || versionNote.isBlank() ? null : versionNote.trim());
        entity.setContent(content);
        Instant now = Instant.now();
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            List<PreparedResource> prepared = prepareResources(resourceInputs);
            toManualSkill(entity);
            ManualSkillEntity saved = manualSkills.save(entity);
            saveResources(saved.getName(), prepared);
            publishChanged("手动创建技能");
            return manualView(
                    toManualSkill(saved), saved, true, defaultAvailable(saved.getName()));
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同名技能已存在");
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "SKILL.md 解析失败：" + e.getMessage());
        }
    }

	/** 构建全部技能仓库（忽略构建失败的仓库）。 */
    @Override
    public List<AgentSkillRepository> repositories() {
        List<AgentSkillRepository> result = new ArrayList<>();
        List<AgentSkill> manual = manualAgentSkills();
        if (!manual.isEmpty()) {
            result.add(new PostgresManualSkillRepository(manual));
        }
        for (SkillRepositoryEntity entity : repositories.findAllByOrderByIdAsc()) {
            try {
                result.add(build(entity));
            } catch (Exception e) {
                log.warn("Failed to build skill repository {}: {}", entity.getLocation(), e.getMessage());
            }
        }
        return result;
    }

	/** 返回排除禁用技能的过滤器，没有禁用项时返回 null。 */
    @Override
    public SkillFilter filter() {
        Set<String> disabled = disabledNames();
        return disabled.isEmpty() ? null : SkillFilter.except(disabled.toArray(new String[0]));
    }

	/** 普通对话额外排除应用范围设置为“仅自定义智能体”的技能。 */
    @Override
    public SkillFilter defaultFilter() {
        Set<String> blocked = disabledNames();
        scopes.findAll().stream()
                .filter(scope -> !scope.isDefaultAvailable())
                .map(SkillScopeEntity::getName)
                .forEach(blocked::add);
        return blocked.isEmpty() ? null : SkillFilter.except(blocked.toArray(new String[0]));
    }

	/** 按实体类型构建对应的技能仓库实例。 */
    private AgentSkillRepository build(SkillRepositoryEntity entity) throws Exception {
        SkillRepositoryType type = SkillRepositoryType.fromId(entity.getType());
        switch (type) {
            case FILESYSTEM:
                Path dir = Paths.get(entity.getLocation());
                if (Files.exists(dir.resolve("SKILL.md"))) {
                    return new SingleSkillDirectoryRepository(
                            dir, dir.toAbsolutePath().normalize().toString());
                }
                return new FileSystemSkillRepository(dir);
            case CLASSPATH:
                return new ClasspathSkillRepository(entity.getLocation());
            case GIT:
                return buildGit(entity);
            case MYSQL:
                return new MysqlSkillRepository(mysqlDataSource(), true, true);
            default:
                throw new IllegalStateException("不支持的技能仓库类型：" + entity.getType());
        }
    }

    /**
     * 将 Git 仓库同步到按地址隔离的持久缓存，并兼容单技能根布局与多技能目录布局。
     *
     * <p>AgentScope 的 GitSkillRepository 只扫描仓库根目录的子目录。根目录直接放置
     * SKILL.md 的单技能包需要改由 SingleSkillDirectoryRepository 暴露。</p>
     */
    private AgentSkillRepository buildGit(SkillRepositoryEntity entity) throws Exception {
        Path cacheDir = gitCacheDirectory(entity.getLocation());
        Path key = cacheDir.toAbsolutePath().normalize();
        Object lock = gitRepositoryLocks.computeIfAbsent(key, ignored -> new Object());
        synchronized (lock) {
            Files.createDirectories(cacheDir.getParent());
            if (Files.exists(cacheDir) && !Files.isDirectory(cacheDir.resolve(".git"))) {
                SkillFileSystemHelper.deleteDirectory(cacheDir);
            }
            GitSkillRepository git =
                    new GitSkillRepository(
                            entity.getLocation(),
                            null,
                            cacheDir,
                            "git:" + entity.getLocation(),
                            false);
            try {
                git.sync();
                AgentSkillRepository selected = git;
                if (Files.isRegularFile(cacheDir.resolve("SKILL.md")) && git.getAllSkills().isEmpty()) {
                    selected = new SingleSkillDirectoryRepository(cacheDir, git.getSource());
                }
                return new SynchronizedAgentSkillRepository(selected, lock);
            } catch (Exception failure) {
                if (Files.exists(cacheDir) && !Files.isDirectory(cacheDir.resolve(".git"))) {
                    try {
                        SkillFileSystemHelper.deleteDirectory(cacheDir);
                    } catch (Exception cleanupFailure) {
                        log.debug("Failed to clean incomplete Git skill cache {}", cacheDir, cleanupFailure);
                    }
                }
                throw failure;
            }
        }
    }

    /** 按仓库地址生成稳定的缓存目录，不把地址中的凭证暴露在路径里。 */
    private Path gitCacheDirectory(String location) throws Exception {
        String configured = properties.getGitCacheDir();
        Path root =
                configured == null || configured.isBlank()
                        ? Path.of(System.getProperty("java.io.tmpdir"), "harness-agent-skill-repositories")
                        : Path.of(configured.trim());
        byte[] digest =
                MessageDigest.getInstance("SHA-256")
                        .digest(location.getBytes(StandardCharsets.UTF_8));
        String key = HexFormat.of().formatHex(digest).substring(0, 24);
        return root.toAbsolutePath().normalize().resolve("git-" + key);
    }

	/** 构建 MySQL 数据源，未配置 URL 时抛错。 */
    private DataSource mysqlDataSource() {
        if (properties.getMysqlUrl() == null || properties.getMysqlUrl().isBlank()) {
            throw new IllegalStateException("未配置 skill.mysql.url，无法使用 MySQL 技能仓库");
        }
        return new DriverManagerDataSource(
                properties.getMysqlUrl(), properties.getMysqlUsername(), properties.getMysqlPassword());
    }

	/** 把实体转换为包含 id、类型、位置与技能数量的视图。 */
    private Map<String, Object> view(SkillRepositoryEntity entity) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", entity.getId());
        view.put("type", entity.getType());
        view.put("location", entity.getLocation());
        try {
            view.put("skillCount", build(entity).getAllSkills().size());
        } catch (Exception e) {
            view.put("error", e.getMessage());
        }
        return view;
    }

	/** 解析技能来源：优先使用技能自身来源，否则用仓库类型加位置。 */
    private String source(SkillRepositoryEntity entity, AgentSkill skill) {
        return skill.getSource() != null && !skill.getSource().isBlank()
                ? skill.getSource()
                : entity.getType() + ":" + entity.getLocation();
    }

    /** 将手动技能解析为 AgentSkill 列表。 */
    private List<AgentSkill> manualAgentSkills() {
        List<AgentSkill> result = new ArrayList<>();
        for (ManualSkillEntity entity : manualSkills.findAllByOrderByIdAsc()) {
            try {
                result.add(toManualSkill(entity));
            } catch (Exception e) {
                log.warn("Failed to parse manual skill {}", entity.getName(), e);
            }
        }
        return result;
    }

    /** 手动技能实体转 AgentSkill，附带资源映射。 */
    private AgentSkill toManualSkill(ManualSkillEntity entity) {
        ParsedMarkdown parsed = MarkdownSkillParser.parse(entity.getContent());
        Map<String, Object> metadata = new LinkedHashMap<>(parsed.getMetadata());
        metadata.put("name", entity.getName());
        metadata.put("description", entity.getDescription());
        if (entity.getVersionNote() != null && !entity.getVersionNote().isBlank()) {
            metadata.put("versionNote", entity.getVersionNote());
        }
        Map<String, String> skillResources =
                resources.findBySkillNameOrderByPathAsc(entity.getName()).stream()
                        .collect(
                                Collectors.toMap(
                                        ManualSkillResourceEntity::getPath,
                                        ManualSkillResourceEntity::getContent,
                                        (left, right) -> right,
                                        LinkedHashMap::new));
        return new AgentSkill(
                metadata, parsed.getContent(), skillResources, "manual:postgres");
    }

    /** 手动技能转前端视图对象。 */
    private Map<String, Object> manualView(
            AgentSkill skill,
            ManualSkillEntity entity,
            boolean enabled,
            boolean defaultAvailable) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", skill.getName());
        item.put("description", skill.getDescription());
        item.put("source", "手动创建");
        item.put("repoId", 0);
        item.put("enabled", enabled);
        item.put("manual", true);
        item.put("versionNote", entity.getVersionNote());
        item.put("defaultAvailable", defaultAvailable);
        return item;
    }

    /** 查询技能是否在普通对话中默认可用。 */
    private boolean defaultAvailable(String name) {
        return scopes.findById(name)
                .map(SkillScopeEntity::isDefaultAvailable)
                .orElse(true);
    }

    /** 校验并预处理上传附件内容。 */
    private List<PreparedResource> prepareResources(List<SkillResourceInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            return List.of();
        }
        if (inputs.size() > MAX_RESOURCE_COUNT) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "附件数量不能超过 " + MAX_RESOURCE_COUNT + " 个");
        }
        Map<String, PreparedResource> prepared = new LinkedHashMap<>();
        long totalBytes = 0;
        for (SkillResourceInput input : inputs) {
            if (input == null) {
                continue;
            }
            String path = normalizeResourcePath(input.path());
            String content = input.content() == null ? "" : input.content();
            boolean binary = input.binary();
            long sizeBytes;
            String storedContent;
            if (binary) {
                try {
                    byte[] decoded = Base64.getDecoder().decode(content);
                    sizeBytes = decoded.length;
                    storedContent = "base64:" + content;
                } catch (IllegalArgumentException e) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "附件不是有效的 Base64：" + path);
                }
            } else {
                byte[] bytes = content.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                sizeBytes = bytes.length;
                storedContent = content;
            }
            totalBytes += sizeBytes;
            if (totalBytes > MAX_RESOURCE_TOTAL_BYTES) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "技能附件总大小不能超过 15MB");
            }
            prepared.put(
                    path,
                    new PreparedResource(path, storedContent, binary, sizeBytes));
        }
        return List.copyOf(prepared.values());
    }

    /** 归一化附件路径并拒绝非法片段。 */
    private String normalizeResourcePath(String rawPath) {
        String path =
                rawPath == null ? "" : rawPath.trim().replace('\\', '/');
        while (path.startsWith("./")) {
            path = path.substring(2);
        }
        if (path.isBlank()
                || path.startsWith("/")
                || path.contains("\0")
                || path.length() > 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "附件路径不合法");
        }
        String[] segments = path.split("/", -1);
        for (String segment : segments) {
            if (segment.isBlank()
                    || ".".equals(segment)
                    || "..".equals(segment)
                    || segment.startsWith(".")) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "附件路径包含隐藏目录或非法片段：" + path);
            }
            if ("SKILL.md".equalsIgnoreCase(segment)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "SKILL.md 请填写在正文编辑器中，不作为附件上传");
            }
        }
        return path;
    }

    /** 保存或更新技能附件记录。 */
    private void saveResources(String skillName, List<PreparedResource> prepared) {
        for (PreparedResource resource : prepared) {
            ManualSkillResourceEntity entity =
                    resources
                            .findBySkillNameAndPath(skillName, resource.path())
                            .orElseGet(ManualSkillResourceEntity::new);
            entity.setSkillName(skillName);
            entity.setPath(resource.path());
            entity.setContent(resource.content());
            entity.setBinary(resource.binary());
            entity.setSizeBytes(resource.sizeBytes());
            resources.save(entity);
        }
    }

    /** 删除指定路径的技能附件。 */
    private void deleteResources(String skillName, List<String> paths) {
        if (paths == null || paths.isEmpty()) {
            return;
        }
        List<String> normalized =
                paths.stream()
                        .filter(path -> path != null && !path.isBlank())
                        .map(path -> path.trim().replace('\\', '/'))
                        .distinct()
                        .toList();
        if (!normalized.isEmpty()) {
            resources.deleteBySkillNameAndPathIn(skillName, normalized);
        }
    }

    /** 技能附件转前端视图列表。 */
    private List<Map<String, Object>> resourceViews(String skillName) {
        return resources.findBySkillNameOrderByPathAsc(skillName).stream()
                .map(
                        resource -> {
                            Map<String, Object> view = new LinkedHashMap<>();
                            view.put("path", resource.getPath());
                            view.put("sizeBytes", resource.getSizeBytes());
                            view.put("binary", resource.isBinary());
                            return view;
                        })
                .toList();
    }

    /** 校验手动技能的描述与 SKILL.md 内容。 */
    private void validateManualContent(String description, String content) {
        if (description == null || description.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "技能描述不能为空");
        }
        if (description.length() > 2048) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "技能描述不能超过 2048 个字符");
        }
        if (content == null || content.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "SKILL.md 内容不能为空");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "SKILL.md 内容不能超过 256KB");
        }
    }

    /** 预处理后的附件内容。 */
    private record PreparedResource(
            String path, String content, boolean binary, long sizeBytes) {}

    /** 判断技能名称是否已被配置的仓库占用。 */
    private boolean configuredSkillExists(String name) {
        for (SkillRepositoryEntity entity : repositories.findAllByOrderByIdAsc()) {
            try {
                if (build(entity).getAllSkillNames().stream()
                        .anyMatch(name::equalsIgnoreCase)) {
                    return true;
                }
            } catch (Exception e) {
                log.debug(
                        "Skipping unavailable skill repository {} during duplicate check",
                        entity.getLocation(),
                        e);
            }
        }
        return false;
    }

    /** 发布技能配置变更事件，触发智能体缓存刷新。 */
    private void publishChanged(String reason) {
        events.publishEvent(new SkillConfigChangedEvent(reason));
    }

	/** 汇总全部被禁用的技能名称集合。 */
    private Set<String> disabledNames() {
        return disabledSkills.findAll().stream()
                .map(DisabledSkillEntity::getName)
                .collect(Collectors.toSet());
    }
}

