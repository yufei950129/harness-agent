package com.harness.agent.plugin;

import com.harness.agent.spi.ToolProvider;
import com.harness.agent.tool.AnalysisTools;
import io.agentscope.core.tool.Toolkit;
import org.springframework.stereotype.Component;

/** 注册档案分析工具提供方。 */
@Component
public class AnalysisToolsProvider implements ToolProvider {

    /** 插件名称。 */
    @Override
    public String name() {
        return "analysis-tools";
    }

    /** 将 {@link AnalysisTools} 注册到工具集。 */
    @Override
    public void register(Toolkit toolkit) {
        toolkit.registerTool(new AnalysisTools());
    }
}
