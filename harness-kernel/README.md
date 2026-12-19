# harness-kernel · 装配与运行时骨架

负责把 SPI 定义的各种插件装配成一个可运行的 `HarnessAgent`，并提供
工具调用流水线与 append-only 轨迹日志两个核心运行时能力。

## 核心类

| 类 | 作用 |
| --- | --- |
| `AgentFactory` | 根据 `HarnessConfig` + 注入的插件列表装配 `HarnessAgent`（模型 / 工具 / 权限 / 中间件 / 状态存储 / 压缩） |
| `HarnessConfig` | 一次装配所需的全部配置（模式、模型、工作区、迭代上限、压缩参数等） |
| `ToolPipelineMiddleware` | 工具调用流水线的 before/after 钩子，基于 AgentScope `MiddlewareBase.onActing`，不 fork agent 循环 |
| `JsonFileTrajectoryStore` | `TrajectoryStore` 的 JSONL 文件实现，每个会话一个 `.jsonl`，支持追加 / 查询 / 分叉 / 列举 |

## 装配流程

1. 按 `ModelConfig.provider` 从 `List<ModelProvider>` 里挑出模型；
2. 按模式（MVP 仅 `standard`）把 `List<ToolProvider>` 注册进 `Toolkit`；
3. 取第一个 `PermissionPolicyProvider` 作为权限上下文；
4. 注入所有 `MiddlewareBase`（含 `ToolPipelineMiddleware`）；
5. 通过 `HarnessAgent.builder()` 构建，返回可共享的单例 agent。

## 设计边界

- 依赖 `harness-spi`（契约）与 `agentscope-harness`（运行时）。
- 通过构造器接收插件列表，**不直接依赖任何具体 provider**，实现可替换。
- 被 `harness-plugins`、`harness-server` 依赖。
