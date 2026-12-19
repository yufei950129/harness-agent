package com.harness.agent.plugin;

import com.harness.agent.spi.ToolProvider;
import com.harness.agent.tool.SimpleTools;
import io.agentscope.core.tool.Toolkit;
import org.springframework.stereotype.Component;

/** 注册基础时间查询工具提供方。 */
@Component
public class SimpleToolsProvider implements ToolProvider {

    /** 插件名称。 */
    @Override
    public String name() {
        return "simple-tools";
    }

    /** 将 {@link SimpleTools} 注册到工具集。 */
    @Override
    public void register(Toolkit toolkit) {
        toolkit.registerTool(new SimpleTools());
    }
}
