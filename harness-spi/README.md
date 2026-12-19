# harness-spi · 插件内核契约层

定义 DeepSeek Harness 的「一切皆插件」契约，是整个多模块工程的地基。
本模块**只定义接口与数据模型，不包含任何实现**，也不依赖上层模块。

## 核心概念

| 类型 | 作用 |
| --- | --- |
| `Plugin` | 插件统一入口，`name()` + 可选的 `start/stop` 生命周期 |
| `PluginContext` | 插件运行时上下文，提供模式、服务定位与事件发布 |
| `HarnessMode` | 四种运行模式：`standard` / `ptc` / `minimal` / `creative` |
| `ModelProvider` | 模型插件，根据 `ModelConfig` 产出 `io.agentscope.core.model.Model` |
| `ToolProvider` | 工具插件，向 `Toolkit` 注册 `@Tool` 对象 |
| `PermissionPolicyProvider` | 权限策略插件，产出 `PermissionContextState`（allow/ask/deny） |
| `TrajectoryRecord` | append-only 会话轨迹中的一条记录 |
| `TrajectoryStore` | 轨迹存储抽象：追加、查询、分叉、列举会话 |
| `ModelConfig` | 与 provider 无关的模型描述（provider/modelName/apiKey/baseUrl/stream） |

## 设计边界

- 仅依赖 `agentscope-core`，用于引用 `Model` / `Toolkit` / `PermissionContextState` 等基础类型。
- 被 `harness-kernel`、`harness-plugins`、`harness-server` 依赖，自身不依赖任何兄弟模块。
- 新增能力（如新的插件类型）时，先在这里定义契约，再在 kernel / plugins 落地实现。
