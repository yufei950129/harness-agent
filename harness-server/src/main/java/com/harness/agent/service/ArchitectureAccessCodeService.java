package com.harness.agent.service;

import com.harness.agent.entity.ArchitectureAccessCodeEntity;
import com.harness.agent.repository.ArchitectureAccessCodeRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 架构图访问授权码管理及校验。 */
@Service
public class ArchitectureAccessCodeService {

    private static final String CODE_PREFIX = "ARCH-";
    private static final char[] CODE_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_LABEL_LENGTH = 128;

    private final ArchitectureAccessCodeRepository repository;
    private final String diagramHtml;

    public ArchitectureAccessCodeService(ArchitectureAccessCodeRepository repository) {
        this.repository = repository;
        try (InputStream stream =
                new ClassPathResource("architecture/architecture.html").getInputStream()) {
            this.diagramHtml = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("无法加载架构图资源", error);
        }
    }

    /** 管理员获取授权码列表。 */
    @Transactional(readOnly = true)
    public List<AccessCodeView> list() {
        return repository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(AccessCodeView::from)
                .toList();
    }

    /** 生成新的随机授权码。 */
    @Transactional
    public AccessCodeView create(CreateInput input, String operator) {
        String label = normalizeLabel(input == null ? null : input.label());
        String code = generateUniqueCode();
        ArchitectureAccessCodeEntity entity = new ArchitectureAccessCodeEntity();
        entity.setCode(code);
        entity.setLabel(label);
        entity.setEnabled(true);
        entity.setUsedCount(0);
        entity.setCreatedBy(
                operator == null || operator.isBlank() ? "system" : operator.trim());
        entity.setCreatedAt(Instant.now());
        return AccessCodeView.from(repository.save(entity));
    }

    /** 启用或停用授权码。 */
    @Transactional
    public AccessCodeView setEnabled(Long id, Boolean enabled) {
        ArchitectureAccessCodeEntity entity =
                repository
                        .findById(id)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "授权码不存在"));
        entity.setEnabled(Boolean.TRUE.equals(enabled));
        return AccessCodeView.from(repository.save(entity));
    }

    /** 删除授权码。 */
    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "授权码不存在");
        }
        repository.deleteById(id);
    }

    /** 校验授权码，成功时返回受保护的架构图页面内容。 */
    @Transactional
    public VerifyResult verify(String rawCode) {
        String code = normalizeCode(rawCode);
        if (code.isEmpty()) {
            return new VerifyResult(false, "请输入授权码", null);
        }
        Optional<ArchitectureAccessCodeEntity> found = repository.findByCode(code);
        if (found.isEmpty() || !Boolean.TRUE.equals(found.get().getEnabled())) {
            return new VerifyResult(false, "授权码无效或已停用", null);
        }
        ArchitectureAccessCodeEntity entity = found.get();
        entity.setUsedCount((entity.getUsedCount() == null ? 0 : entity.getUsedCount()) + 1);
        entity.setLastUsedAt(Instant.now());
        repository.save(entity);
        return new VerifyResult(true, null, diagramHtml);
    }

    private static String normalizeCode(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeLabel(String value) {
        String label = value == null ? "" : value.trim();
        if (label.isEmpty()) {
            return "架构图授权码";
        }
        if (label.length() > MAX_LABEL_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "备注长度不能超过 128 个字符");
        }
        return label;
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder builder = new StringBuilder(CODE_PREFIX);
            for (int group = 0; group < 4; group++) {
                if (group > 0) builder.append('-');
                for (int i = 0; i < 4; i++) {
                    builder.append(CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)]);
                }
            }
            String candidate = builder.toString();
            if (!repository.existsByCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("无法生成唯一授权码");
    }

    public record CreateInput(String label) {}

    public record SetEnabledInput(Boolean enabled) {}

    public record AccessCodeView(
            Long id,
            String code,
            String label,
            boolean enabled,
            int usedCount,
            String createdBy,
            Instant createdAt,
            Instant lastUsedAt) {
        static AccessCodeView from(ArchitectureAccessCodeEntity entity) {
            return new AccessCodeView(
                    entity.getId(),
                    entity.getCode(),
                    entity.getLabel(),
                    Boolean.TRUE.equals(entity.getEnabled()),
                    entity.getUsedCount() == null ? 0 : entity.getUsedCount(),
                    entity.getCreatedBy(),
                    entity.getCreatedAt(),
                    entity.getLastUsedAt());
        }
    }

    public record VerifyResult(boolean valid, String message, String html) {}
}
