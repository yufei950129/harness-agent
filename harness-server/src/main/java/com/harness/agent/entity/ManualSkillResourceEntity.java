package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** 手动技能的附属资源文件，例如 scripts、references 和 assets。 */
@Entity
@Table(
        name = "t_manual_skill_resources",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_manual_skill_resource_path",
                        columnNames = {"skill_name", "resource_path"}),
        indexes = @Index(name = "idx_manual_skill_resource_name", columnList = "skill_name"))
public class ManualSkillResourceEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所属技能名称。 */
    @Column(name = "skill_name", nullable = false, length = 128)
    private String skillName;

    /** 资源相对路径。 */
    @Column(name = "resource_path", nullable = false, length = 1024)
    private String path;

    /** 资源文本内容；二进制资源保存 Base64。 */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** 是否二进制资源。 */
    @Column(name = "is_binary", nullable = false)
    private boolean binary;

    /** 资源大小（字节）。 */
    @Column(nullable = false)
    private long sizeBytes;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回所属技能名称。 */
    public String getSkillName() {
        return skillName;
    }

    /** 设置所属技能名称。 */
    public void setSkillName(String skillName) {
        this.skillName = skillName;
    }

    /** 返回资源相对路径。 */
    public String getPath() {
        return path;
    }

    /** 设置资源相对路径。 */
    public void setPath(String path) {
        this.path = path;
    }

    /** 返回资源内容。 */
    public String getContent() {
        return content;
    }

    /** 设置资源内容。 */
    public void setContent(String content) {
        this.content = content;
    }

    /** 返回是否二进制资源。 */
    public boolean isBinary() {
        return binary;
    }

    /** 设置是否二进制资源。 */
    public void setBinary(boolean binary) {
        this.binary = binary;
    }

    /** 返回资源大小。 */
    public long getSizeBytes() {
        return sizeBytes;
    }

    /** 设置资源大小。 */
    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }
}
