package com.harness.agent.spi;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 会话轨迹日志中的一条记录。
 *
 * <p>轨迹是追加写入的，用于历史恢复、分叉和回放。</p>
 */
public class TrajectoryRecord {

    /** 自增序号。 */
    private long seq;
    /** 记录产生时间戳（毫秒）。 */
    private long timestamp;
    /** 所属会话 ID。 */
    private String sessionId;
    /** 来源，例如 user / agent。 */
    private String source;
    /** 记录类型，例如 message / AGENT_START。 */
    private String type;
    /** 附加数据，例如消息正文或事件元数据。 */
    private Map<String, Object> data = new LinkedHashMap<>();

    /** 反序列化用无参构造。 */
    public TrajectoryRecord() {}

    /** 以完整字段构造轨迹记录。 */
    public TrajectoryRecord(
            long seq,
            long timestamp,
            String sessionId,
            String source,
            String type,
            Map<String, Object> data) {
        this.seq = seq;
        this.timestamp = timestamp;
        this.sessionId = sessionId;
        this.source = source;
        this.type = type;
        this.data = data == null ? new LinkedHashMap<>() : new LinkedHashMap<>(data);
    }

    /** 返回序号。 */
    public long getSeq() {
        return seq;
    }

    /** 设置序号。 */
    public void setSeq(long seq) {
        this.seq = seq;
    }

    /** 返回时间戳。 */
    public long getTimestamp() {
        return timestamp;
    }

    /** 设置时间戳。 */
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    /** 返回会话 ID。 */
    public String getSessionId() {
        return sessionId;
    }

    /** 设置会话 ID。 */
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    /** 返回记录来源。 */
    public String getSource() {
        return source;
    }

    /** 设置记录来源。 */
    public void setSource(String source) {
        this.source = source;
    }

    /** 返回记录类型。 */
    public String getType() {
        return type;
    }

    /** 设置记录类型。 */
    public void setType(String type) {
        this.type = type;
    }

    /** 返回附加数据。 */
    public Map<String, Object> getData() {
        return data;
    }

    /** 设置附加数据，传入 null 时转换为空 Map。 */
    public void setData(Map<String, Object> data) {
        this.data = data == null ? new LinkedHashMap<>() : new LinkedHashMap<>(data);
    }
}
