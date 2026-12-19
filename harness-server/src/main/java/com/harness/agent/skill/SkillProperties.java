package com.harness.agent.skill;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** MySQL 技能仓库后端使用的 {@code skill.mysql.*} 配置。 */
@ConfigurationProperties(prefix = "skill")
public class SkillProperties {

	/** Git 技能仓库的本地同步缓存目录。 */
    private String gitCacheDir =
            System.getProperty("java.io.tmpdir") + "/harness-agent-skill-repositories";

	/** 获取 Git 技能仓库缓存目录。 */
    public String getGitCacheDir() {
        return gitCacheDir;
    }

	/** 设置 Git 技能仓库缓存目录。 */
    public void setGitCacheDir(String gitCacheDir) {
        this.gitCacheDir = gitCacheDir;
    }

	/** MySQL 连接地址。 */
    private String mysqlUrl = "";
	/** MySQL 用户名。 */
    private String mysqlUsername = "";
	/** MySQL 密码。 */
    private String mysqlPassword = "";

	/** 获取 MySQL 连接地址。 */
    public String getMysqlUrl() {
        return mysqlUrl;
    }

	/** 设置 MySQL 连接地址。 */
    public void setMysqlUrl(String mysqlUrl) {
        this.mysqlUrl = mysqlUrl;
    }

	/** 获取 MySQL 用户名。 */
    public String getMysqlUsername() {
        return mysqlUsername;
    }

	/** 设置 MySQL 用户名。 */
    public void setMysqlUsername(String mysqlUsername) {
        this.mysqlUsername = mysqlUsername;
    }

	/** 获取 MySQL 密码。 */
    public String getMysqlPassword() {
        return mysqlPassword;
    }

	/** 设置 MySQL 密码。 */
    public void setMysqlPassword(String mysqlPassword) {
        this.mysqlPassword = mysqlPassword;
    }
}
