package com.harness.agent.config;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 统一模型配置上线后，物理删除用户、智能体和定时任务表中的旧模型字段。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LegacyModelColumnMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyModelColumnMigration.class);
    private static final List<String> DROP_COLUMNS =
            List.of(
                    "ALTER TABLE t_users DROP COLUMN IF EXISTS model_provider",
                    "ALTER TABLE t_users DROP COLUMN IF EXISTS model_name",
                    "ALTER TABLE t_users DROP COLUMN IF EXISTS api_key",
                    "ALTER TABLE t_users DROP COLUMN IF EXISTS base_url",
                    "ALTER TABLE t_custom_agents DROP COLUMN IF EXISTS model_provider",
                    "ALTER TABLE t_custom_agents DROP COLUMN IF EXISTS model_name",
                    "ALTER TABLE t_custom_agents DROP COLUMN IF EXISTS api_key",
                    "ALTER TABLE t_custom_agents DROP COLUMN IF EXISTS base_url",
                    "ALTER TABLE scheduled_tasks DROP COLUMN IF EXISTS model_provider",
                    "ALTER TABLE scheduled_tasks DROP COLUMN IF EXISTS model_name",
                    "ALTER TABLE scheduled_tasks DROP COLUMN IF EXISTS api_key",
                    "ALTER TABLE scheduled_tasks DROP COLUMN IF EXISTS base_url");

    private final JdbcTemplate jdbc;

    public LegacyModelColumnMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String sql : DROP_COLUMNS) {
            try {
                jdbc.execute(sql);
            } catch (RuntimeException error) {
                log.warn("Unable to remove legacy model column: {}", sql, error);
            }
        }
        try {
            jdbc.update(
                    "DELETE FROM sys_role_menu WHERE menu_id IN (SELECT id FROM sys_menu WHERE perms = ? AND menu_type = 'F')",
                    "system:model:view");
            jdbc.update(
                    "DELETE FROM sys_menu WHERE perms = ? AND menu_type = 'F'", "system:model:view");
        } catch (RuntimeException error) {
            log.warn("Unable to remove legacy model permission", error);
        }
    }
}
