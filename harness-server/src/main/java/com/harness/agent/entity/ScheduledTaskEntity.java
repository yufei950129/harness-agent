package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 用户定义的定时智能体任务实体。 */
@Entity
@Table(name = "scheduled_tasks")
public class ScheduledTaskEntity {

	/** 主键，自增。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

	/** 所属用户名。 */
    @Column(nullable = false, length = 64)
    private String username;

	/** 任务名称。 */
    @Column(nullable = false, length = 128)
    private String name;

	/** 调度模式（CRON/FIXED_RATE/FIXED_DELAY）。 */
    @Column(nullable = false, length = 32)
    private String scheduleMode;

	/** cron 表达式（CRON 模式使用）。 */
    @Column(length = 128)
    private String cronExpression;

	/** 固定间隔秒数（FIXED_RATE/FIXED_DELAY 模式使用）。 */
    @Column
    private Long intervalSeconds;

	/** 时区标识。 */
    @Column(length = 64)
    private String zoneId;

	/** 触发时执行的提示词。 */
    @Column(length = 2000)
    private String prompt;

	/** 是否启用。 */
    @Column(nullable = false)
    private boolean enabled;

	/** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回所属用户名。 */
    public String getUsername() {
        return username;
    }

    /** 设置所属用户名。 */
    public void setUsername(String username) {
        this.username = username;
    }

    /** 返回任务名称。 */
    public String getName() {
        return name;
    }

    /** 设置任务名称。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回调度模式。 */
    public String getScheduleMode() {
        return scheduleMode;
    }

    /** 设置调度模式。 */
    public void setScheduleMode(String scheduleMode) {
        this.scheduleMode = scheduleMode;
    }

    /** 返回 cron 表达式。 */
    public String getCronExpression() {
        return cronExpression;
    }

    /** 设置 cron 表达式。 */
    public void setCronExpression(String cronExpression) {
        this.cronExpression = cronExpression;
    }

    /** 返回固定间隔秒数。 */
    public Long getIntervalSeconds() {
        return intervalSeconds;
    }

    /** 设置固定间隔秒数。 */
    public void setIntervalSeconds(Long intervalSeconds) {
        this.intervalSeconds = intervalSeconds;
    }

    /** 返回时区标识。 */
    public String getZoneId() {
        return zoneId;
    }

    /** 设置时区标识。 */
    public void setZoneId(String zoneId) {
        this.zoneId = zoneId;
    }

    /** 返回触发提示词。 */
    public String getPrompt() {
        return prompt;
    }

    /** 设置触发提示词。 */
    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }

    /** 返回是否启用。 */
    public boolean isEnabled() {
        return enabled;
    }

    /** 设置是否启用。 */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** 返回创建时间。 */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 设置创建时间。 */
    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
