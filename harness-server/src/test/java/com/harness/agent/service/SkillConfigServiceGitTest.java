package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.harness.agent.entity.SkillRepositoryEntity;
import com.harness.agent.repository.DisabledSkillRepo;
import com.harness.agent.repository.ManualSkillRepo;
import com.harness.agent.repository.ManualSkillResourceRepo;
import com.harness.agent.repository.SkillRepositoryRepo;
import com.harness.agent.repository.SkillScopeRepo;
import com.harness.agent.skill.SkillProperties;
import io.agentscope.core.skill.AgentSkill;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SkillConfigServiceGitTest {

    @TempDir Path temporary;

    @Mock private SkillRepositoryRepo repositories;
    @Mock private DisabledSkillRepo disabledSkills;
    @Mock private ManualSkillRepo manualSkills;
    @Mock private SkillScopeRepo scopes;
    @Mock private ManualSkillResourceRepo resources;
    @Mock private ApplicationEventPublisher events;

    private SkillConfigService service;

    @BeforeEach
    void setUp() {
        SkillProperties properties = new SkillProperties();
        properties.setGitCacheDir(temporary.resolve("git-cache").toString());
        service = new SkillConfigService(
                repositories, disabledSkills, manualSkills, scopes, resources, properties, events);
        lenient().when(manualSkills.findAllByOrderByIdAsc()).thenReturn(List.of());
        lenient().when(disabledSkills.findAll()).thenReturn(List.of());
        lenient().when(scopes.findAll()).thenReturn(List.of());
        lenient().when(scopes.findById(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void listsAndReadsSkillWhenGitRepositoryStoresSkillMarkdownAtRoot() throws Exception {
        Path remote = temporary.resolve("single-skill-remote");
        Files.createDirectories(remote);
        Files.writeString(
                remote.resolve("SKILL.md"),
                """
                ---
                name: math-subjective-grader
                description: 数学主观题自动批改
                ---

                # 批改流程

                按参考答案逐步评分。
                """,
                StandardCharsets.UTF_8);
        Files.createDirectories(remote.resolve("references"));
        Files.writeString(remote.resolve("references/guide.md"), "评分细则", StandardCharsets.UTF_8);
        Files.createDirectories(remote.resolve("scripts"));
        Files.writeString(remote.resolve("scripts/grader.py"), "print('ok')", StandardCharsets.UTF_8);
        commitAll(remote, "add root skill");

        SkillRepositoryEntity entity = gitRepository(3L, remote);
        when(repositories.findAllByOrderByIdAsc()).thenReturn(List.of(entity));

        List<Map<String, Object>> skills = service.listSkills();

        assertEquals(1, skills.size());
        assertEquals("math-subjective-grader", skills.get(0).get("name"));
        assertEquals(3L, skills.get(0).get("repoId"));
        assertTrue(String.valueOf(skills.get(0).get("source")).startsWith("git:"));

        List<Map<String, Object>> repositoryViews = service.listRepositories();
        assertEquals(1, repositoryViews.get(0).get("skillCount"));
        assertFalse(repositoryViews.get(0).containsKey("error"));

        Map<String, Object> detail = service.getSkillDetail("math-subjective-grader");
        assertEquals("数学主观题自动批改", detail.get("description"));
        assertTrue(String.valueOf(detail.get("content")).contains("按参考答案逐步评分"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> detailResources = (List<Map<String, Object>>) detail.get("resources");
        assertTrue(detailResources.stream().anyMatch(item -> "references/guide.md".equals(item.get("path"))));
        assertTrue(detailResources.stream().anyMatch(item -> "scripts/grader.py".equals(item.get("path"))));
    }

    @Test
    void keepsSupportingMultiSkillLayoutInSkillsSubdirectory() throws Exception {
        Path remote = temporary.resolve("multi-skill-remote");
        writeSkill(remote.resolve("skills/alpha"), "alpha", "Alpha skill");
        writeSkill(remote.resolve("skills/beta"), "beta", "Beta skill");
        commitAll(remote, "add skills");

        SkillRepositoryEntity entity = gitRepository(4L, remote);
        when(repositories.findAllByOrderByIdAsc()).thenReturn(List.of(entity));

        List<Map<String, Object>> skills = service.listSkills();

        assertEquals(List.of("alpha", "beta"), skills.stream().map(item -> item.get("name")).toList());
    }

    @Test
    void repositoriesExposeRootSkillResourcesToTheAgentRuntime() throws Exception {
        Path remote = temporary.resolve("runtime-skill-remote");
        writeSkill(remote, "runtime-skill", "Runtime skill");
        Files.createDirectories(remote.resolve("references"));
        Files.writeString(remote.resolve("references/guide.md"), "runtime guide", StandardCharsets.UTF_8);
        commitAll(remote, "add runtime skill");
        when(repositories.findAllByOrderByIdAsc())
                .thenReturn(List.of(gitRepository(5L, remote)));

        AgentSkill skill = service.repositories().get(0).getSkill("runtime-skill");

        assertEquals("runtime guide", skill.getResource("references/guide.md"));
    }

    private static SkillRepositoryEntity gitRepository(long id, Path remote) {
        SkillRepositoryEntity entity = new SkillRepositoryEntity();
        ReflectionTestUtils.setField(entity, "id", id);
        entity.setType("git");
        entity.setLocation(remote.toUri().toString());
        entity.setCreatedAt(Instant.now());
        return entity;
    }

    private static void writeSkill(Path directory, String name, String description) throws Exception {
        Files.createDirectories(directory);
        Files.writeString(
                directory.resolve("SKILL.md"),
                "---\nname: " + name + "\ndescription: " + description + "\n---\n\n# " + name + "\n",
                StandardCharsets.UTF_8);
    }

    private static void commitAll(Path directory, String message) throws Exception {
        try (Git git = directory.resolve(".git").toFile().exists()
                ? Git.open(directory.toFile())
                : Git.init().setDirectory(directory.toFile()).call()) {
            git.add().addFilepattern(".").call();
            git.commit()
                    .setMessage(message)
                    .setAuthor("Harness Test", "harness@example.test")
                    .call();
        }
    }
}
