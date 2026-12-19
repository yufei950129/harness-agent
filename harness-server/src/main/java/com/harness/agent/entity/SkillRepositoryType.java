package com.harness.agent.entity;

/** 受支持的技能仓库后端（有意省略 PostgreSQL）。 */
public enum SkillRepositoryType {
	/** 本地文件系统。 */
    FILESYSTEM("filesystem", "本地文件系统"),
	/** Classpath 资源。 */
    CLASSPATH("classpath", "Classpath 资源"),
	/** Git 仓库。 */
    GIT("git", "Git 仓库"),
	/** MySQL 数据库。 */
    MYSQL("mysql", "MySQL 数据库");

	/** 类型标识。 */
    private final String id;
	/** 展示标签。 */
    private final String label;

	/** 构造枚举常量。 */
    SkillRepositoryType(String id, String label) {
        this.id = id;
        this.label = label;
    }

	/** 返回类型标识。 */
    public String id() {
        return id;
    }

	/** 返回展示标签。 */
    public String label() {
        return label;
    }

	/** 按标识（忽略大小写）解析枚举，不支持时抛错。 */
    public static SkillRepositoryType fromId(String id) {
        for (SkillRepositoryType t : values()) {
            if (t.id.equalsIgnoreCase(id)) {
                return t;
            }
        }
        throw new IllegalArgumentException("不支持的技能仓库类型：" + id);
    }
}
