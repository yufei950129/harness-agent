# harness-plugins · 具体插件实现

提供 DeepSeek Harness 的第一批「开箱即用」插件，以 Spring `@Component` 形式暴露，
由 `harness-server` 的自动装配收集并注入 kernel。

## 插件清单

| 类 | 实现的 SPI | 作用 |
| --- | --- | --- |
| `DeepSeekModelProvider` | `ModelProvider` | 用 OpenAI 兼容协议 + `DeepSeekFormatter` 指向 DeepSeek API |
| `SimpleToolsProvider` | `ToolProvider` | 注册 `get_current_time` 工具 |
| `AnalysisToolsProvider` | `ToolProvider` | 注册 `get_archive_num` 工具 |
| `DefaultPermissionPolicyProvider` | `PermissionPolicyProvider` | 默认权限策略，放行只读工具 |

## 工具 POJO

- `com.harness.agent.tool.SimpleTools` —— `@Tool get_current_time`
- `com.harness.agent.tool.AnalysisTools` —— `@Tool get_archive_num`

## 设计边界

- 依赖 `harness-spi`（契约）、`harness-kernel`（工厂）、`agentscope-extensions-model-openai`（OpenAI/DeepSeek 模型）。
- 一个 provider 只做一件事；新增能力就新增一个 provider 类，改动不侵入 kernel / server。
