# Moonshot（Kimi）

Kimi 开放平台（`https://api.moonshot.cn`）提供方包。Kimi 兼容三种 API 格式——OpenAI Chat Completions、OpenAI Responses 与 Anthropic Messages，因此对话链路复用 Spring AI 的 `MoonshotChatModel`，其余能力均通过 `RestClient` 直接调用 REST API。

- API 概述：<https://platform.kimi.com/docs/api/overview>
- Chat Completions：<https://platform.kimi.com/docs/api/chat>
- 认证：所有请求携带 `Authorization: Bearer {api-key}`

## 子包

| 子包 | 基路径 | 说明 |
| --- | --- | --- |
| `api/` | — | Spring AI 适配（`MoonshotApi` / `MoonshotChatModel` / `MoonshotChatOptions`）；Bean 名 `moonshotApi` / `moonshotChatModel` / `moonshotChatClient` |
| 根包 | `/moonshot/chat/*` | 调试对话接口（sync / stream / SSE / custom）；`sync` 与 `custom` 需 `bytedesk.debug=true` |
| `response/` | `/moonshot/response` | **Responses API**：同步 JSON 或 SSE 创建；函数 / 自定义 / 命名空间 / `web_search` 工具、推理强度、JSON Schema 结构化输出、上下文缓存 |
| `tools/` | `/moonshot/tools/*` | 联网搜索 Basic / Pro、网页抓取、列出模型、计算 Token、查询余额 |
| `files/` | `/moonshot/file/*` | OpenAI 兼容的 `/v1/files`：上传 / 列出 / 详情 / 内容 / 删除 |
| `batch/` | `/moonshot/batch/*` | OpenAI 兼容的 `/v1/batches`：创建 / 列出 / 详情 / 取消 |
| `hostedagent/` | `/moonshot/hosted-agent/*` | **Kimi 托管智能体**（`kimi-api-version` beta）：智能体、执行环境、会话、SSE 事件流、产物、会话文件 |

`response/`、`tools/`、`files/`、`batch/`、`hostedagent/` 中的 Controller 接口仅在 `bytedesk.debug=true` 时可用；`hostedagent/` 还需 `spring.ai.moonshot.hosted-agent.enabled=true` 才会被装配。

## 基址

所有 REST 子包共用 `spring.ai.moonshot.base-url`，经 `MoonshotUrlUtils` 规范化（自动补齐 `/v1` 与结尾斜杠）：

| 输入 | 规范化结果 |
| --- | --- |
| *（空）* | `https://api.moonshot.cn/v1/` |
| `https://api.moonshot.cn` | `https://api.moonshot.cn/v1/` |
| `https://api.moonshot.cn/v1` | `https://api.moonshot.cn/v1/` |
| `https://api.moonshot.cn/v1/` | `https://api.moonshot.cn/v1/` |

`hostedagent/` 使用独立的 `spring.ai.moonshot.hosted-agent.base-url`（默认值相同）与 `api-key`，为空时回退到 `spring.ai.moonshot.api-key`。

## 配置

```properties
# 共享 API Key（所有 REST 子包必填）
spring.ai.moonshot.api-key=xxx
# 共享基址（可选），默认 https://api.moonshot.cn/v1/
# spring.ai.moonshot.base-url=https://api.moonshot.cn

# Spring AI 对话适配（与 REST 子包相互独立）
spring.ai.moonshot.chat.enabled=true
spring.ai.moonshot.chat.options.model=kimi-k2.6

# 托管智能体（可选）
spring.ai.moonshot.hosted-agent.enabled=true
# spring.ai.moonshot.hosted-agent.api-key=
spring.ai.moonshot.hosted-agent.api-version=2026-09-01-beta

# 调试接口开关
bytedesk.debug=true
```

## 接口一览

| 本地接口 | 上游 | 子包 |
| --- | --- | --- |
| `GET /moonshot/chat/sync` · `/stream` · `/sse` · `/custom` | `/v1/chat/completions` | 根包 |
| `POST /moonshot/response` | `POST /v1/responses` | response |
| `POST /moonshot/tools/search` | `POST /v1/tools/search` | tools |
| `POST /moonshot/tools/search-pro` | `POST /v1/tools/search_pro` | tools |
| `POST /moonshot/tools/fetch` | `POST /v1/tools/fetch` | tools |
| `GET /moonshot/tools/models` | `GET /v1/models` | tools |
| `POST /moonshot/tools/estimate-token-count` | `POST /v1/tokenizers/estimate-token-count` | tools |
| `GET /moonshot/tools/balance` | `GET /v1/users/me/balance` | tools |
| `POST /moonshot/file` · `GET /moonshot/file` · `GET /moonshot/file/{id}` · `GET /moonshot/file/{id}/content` · `DELETE /moonshot/file/{id}` | `/v1/files…` | files |
| `POST /moonshot/batch` · `GET /moonshot/batch` · `GET /moonshot/batch/{id}` · `POST /moonshot/batch/{id}/cancel` | `/v1/batches…` | batch |
| `/moonshot/hosted-agent/agents…` · `/environments…` · `/sessions…` · `/artifacts…` | `/v1/agents…` · `/v1/environments…` · `/v1/sessions…` · `/v1/artifacts…` | hostedagent |

请求 / 响应结构、参数约束与代码示例见各子包的 `readme.md`。

## 实现说明

- **REST 直连而非 SDK**：REST 子包直接使用 `RestClient`，布局与 `provider/zhipuai` 一致（`XxxUrlUtils` → DTO → `XxxService` → `XxxRestController` → `package-info` + `readme`）。响应体以 `String` 读取后用 Jackson 2 `ObjectMapper` 反序列化，绕开 Spring 7 Jackson 3 `HttpMessageConverter` 的兼容问题。
- **流式**：`response/` 与 `hostedagent/` 在 Java 21 虚拟线程上读取 SSE，忽略 `:` 保活帧；Responses 读到终止事件即关闭上游连接，托管智能体在调用方关闭句柄时释放；两者均可桥接为 Spring `SseEmitter` 供浏览器消费。
- **转发前本地校验**：各 Service 按官方约束本地校验（范围、枚举、必填项、最多一个 `web_search` 工具、`completion_window` 12h–7d、批处理文件须为 `.jsonl` 等），不满足时抛出 `IllegalArgumentException`，Controller 统一映射为 `JsonResult` `code=400`。
