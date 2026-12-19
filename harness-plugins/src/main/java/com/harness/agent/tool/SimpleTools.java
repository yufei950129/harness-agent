package com.harness.agent.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** 基础工具集合。 */
public class SimpleTools {

    /** 查询指定 IANA 时区的当前时间。 */
    @Tool(
            name = "get_current_time",
            description = "获取指定IANA时区的当前时间。",
            readOnly = true,
            concurrencySafe = true)
    public String getCurrentTime(
            /** IANA 时区，例如 Asia/Shanghai。 */
            @ToolParam(name = "timezone", description = "IANA时区，例如 Asia/Shanghai")
            String timezone) {
        return LocalDateTime.now(ZoneId.of(timezone))
                .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }
}

