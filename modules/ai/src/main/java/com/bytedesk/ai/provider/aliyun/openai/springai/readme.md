# openai/springai — Spring AI 集成

百炼 OpenAI 兼容协议的 Spring AI 集成层。

## 类

| 类 | 说明 |
| --- | --- |
| `SpringAIAliyunOpenaiChatConfig` | `spring.ai.aliyun_openai.chat.enabled=true` 时装配 `OpenAiChatOptions` |
| `SpringAIAliyunOpenaiService` | 走 Spring AI `ChatClient` 的结构化输出（`processSyncRequest`）；被 `service/BaseModuleAIServiceProvider` 引用 |
| `AliyunOpenaiRobotMigration` | 启动时把仍配置 `dashscope + qwen3.8-max/flash` 的存量机器人迁移到 `aliyun_openai`；有开关与预览模式，不无条件改库 |

## 注意

- 本包被 `modules/ai` 的 `service` 层直接引用，是 `openai/` 中唯一有包外依赖的子包；移动它需同步改 `BaseModuleAIServiceProvider`。
- DashScope 原生协议的对话链路见 [`../../dashscope/chat/`](../../dashscope/chat/readme.md)。
