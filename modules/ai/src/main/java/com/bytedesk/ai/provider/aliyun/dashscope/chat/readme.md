# dashscope/chat — 文本对话

基于 Spring AI `ChatClient` 的百炼文本对话链路，以及 `DashScopeChatModel` 适配层。

- 规划文档：`docs/plans/2026-09-04-dashscope-springai-chatmodel-chatmemory-plan.md`

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeChatService` | 按机器人 LLM 配置动态创建 `DashScopeChatOptions`，走 Spring AI `ChatClient` |
| `DashScopeChatModel` / `DashScopeChatOptions` | DashScope `ChatModel` 适配；内置手动观测（`gen_ai_client_operation_seconds`） |
| `DashscopeChatConfig` | Spring AI 装配 |
| `DashscopeChatController` | 对话接口：同步 / 流式 / SSE / 结构化输出 / System One 等示例 |

## 端点

`/chat/client`、`/chat/client/stream`、`/chat/client/system`、`/chat/custom`、`/chat/sse`、`/chat/stream`、`/chat/sync`、`/dashscope`、`/format`、`/structured`。

## 约束

- 这是业务对话链路（机器人），与 `openai/springai` 的 OpenAI 兼容对话服务并存，协议不同。
- `decision` 子包的决策模型不走本包，见 [`../decision/`](../decision/readme.decision.zh.md)。
