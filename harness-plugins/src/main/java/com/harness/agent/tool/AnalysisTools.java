package com.harness.agent.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;


/** 档案分析工具集合。 */
public class AnalysisTools {
    /** 查询指定部门档案数量，示例工具，仅供演示。 */
    @Tool(
            name = "get_archive_num",
            description = "获取档案的数量",
            readOnly = true, //是否只读、不产生副作用
            concurrencySafe = true)//是否可并发调用
    public String getCurrentTime(
            /** 需要查询的部门名称。 */
            @ToolParam(name = "deptName", description = "需要查询的部门名称")
            String deptName) {
        return deptName+":23人";
    }
}
