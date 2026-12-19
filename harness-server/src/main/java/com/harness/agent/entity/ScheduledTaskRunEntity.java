package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 定时任务的一次执行记录实体。 */
@Entity
@Table(name = "scheduled_task_runs")
public class ScheduledTaskRunEntity {

	/** 主键，自增。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

	/** 所属定时任务 id。 */
    @Column(nullable = false)
    private Long taskId;

	/** 执行时间。 */
    @Column(nullable = false)
    private Instant runAt;

	/** 执行状态（SUCCESS/FAILED）。 */
    @Column(nullable = false, length = 16)
    private String status;

	/** 执行结果文本，完整保存智能体输出，供分页列表与 Markdown 详情展示。 */
    @Column(columnDefinition = "text")
    private String resultText;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回所属任务 ID。 */
    public Long getTaskId() {
        return taskId;
    }

    /** 设置所属任务 ID。 */
    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }

    /** 返回执行时间。 */
    public Instant getRunAt() {
        return runAt;
    }

    /** 设置执行时间。 */
    public void setRunAt(Instant runAt) {
        this.runAt = runAt;
    }

    /** 返回执行状态。 */
    public String getStatus() {
        return status;
    }

    /** 设置执行状态。 */
    public void setStatus(String status) {
        this.status = status;
    }

    /** 返回执行结果文本。 */
    public String getResultText() {
        return resultText;
    }

    /** 设置执行结果文本。 */
    public void setResultText(String resultText) {
        this.resultText = resultText;
    }
}
