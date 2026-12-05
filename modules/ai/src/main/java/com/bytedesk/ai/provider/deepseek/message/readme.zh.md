# DeepSeek Messages

DeepSeek **Messages API**（`POST /anthropic/v1/messages`）—— Anthropic Messages API 格式。每次请求都需在 `messages` 中提供完整对话历史。

- 接口文档：<https://api-docs.deepseek.com/zh-cn/api/create-message/>
- 使用指南：<https://api-docs.deepseek.com/zh-cn/guides/anthropic_api>
- 上游：`POST https://api.deepseek.com/anthropic/v1/messages`（Anthropic SDK 的 base 为 `https://api.deepseek.com/anthropic`，SDK 自动追加 `/v1/messages`）
- 鉴权：`Authorization: Bearer {api-key}`（或 `x-api-key`；两者同时提供时 `Authorization` 优先）

> 参数迭代很快，因此请求体以 JSON 树<b>透传</b>——只校验 `model` 与非空 `messages` 数组、读取 `stream`。兼容字段 `container`、`mcp_servers`、`service_tier`、`top_k` 由上游忽略。通过 `RestClient` 直连 HTTP，不要切回 SDK 模型。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekMessageRequest.java` | 包装原始 `ObjectNode`；`getModel()`、`isStream()`、`setStream()`、`ofUserText(model, text)` |
| `DeepseekMessageService.java` | `create()`（同步）与 `createStreamToEmitter()`（强制 `stream=true`）；透传可选 `anthropic-*` 请求头 |
| `DeepseekMessageRestController.java` | `POST /deepseek/messages`，按 `stream` 分流，仅 debug 可用 |
| `package-info.java` | 包说明 |

流式复用根包的 [`DeepseekSseForwarder`](../DeepseekSseForwarder.java)，并使用 Messages 专属的终止判定：`message_stop` 正常结束，<b>无名错误帧</b>以错误结束。

## 配置

复用 DeepSeek 根包配置（`spring.ai.deepseek.api-key` / `base-url`），支持可选 `providerUid` 查询参数。

## 接口

| 方法 | 路径 | `stream` | 响应 |
| --- | --- | --- | --- |
| POST | `/deepseek/messages` | `false` / 缺省 | `JsonResult<JsonNode>` —— Anthropic `message` 对象原样返回 |
| POST | `/deepseek/messages` | `true` | `text/event-stream` —— 每条上游事件以 `event: <name>` + `data: <payload>` 写出 |

### 可选请求头

| 请求头 | 用途 |
| --- | --- |
| `anthropic-version` | 原样透传（上游对 `/messages` 忽略） |
| `anthropic-beta` | 图片使用 `source.type=file` 时上游要求携带 —— 发送 `files-api-2025-04-14` |

### 流式语义

- 顺序：`message_start` → `content_block_start` / `content_block_delta` / `content_block_stop` → `message_delta` → `message_stop`。期间可能穿插 `ping` 事件与保活注释（`: …`）；注释丢弃，`ping` 透传。
- <b>不发送</b> `data: [DONE]`。终止事件为 `message_stop`。
- <b>无名错误帧</b>：等待生成开始超时时，服务端可能发送 `data: {"error":{"message":"…"}}`（无 `event:` 名）后关闭连接。该帧先透传给客户端，随后 emitter 以错误结束。
- 在 `message_stop` 前关闭视为不完整，emitter 以错误结束。
- 工具入参的 JSON 片段需由客户端拼接，并在 `content_block_stop` 后再解析。

## 示例

```bash
# 同步
curl --request POST 'http://127.0.0.1:9003/deepseek/messages' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","max_tokens":1024,"messages":[{"role":"user","content":"Hello!"}]}'

# 流式（开启思考）
curl --no-buffer --request POST 'http://127.0.0.1:9003/deepseek/messages' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","max_tokens":2048,"thinking":{"type":"enabled"},"messages":[{"role":"user","content":"你好"}],"stream":true}'
```

## 错误

同步：HTTP 200 + `JsonResult`，缺 `model` / `messages` 为空 → `code=400`，上游错误透传其状态码。上游错误体为 Anthropic 形态 `{type:"error", error:{type,message}}`，解析后进入结果 message。流式：上游非 2xx 在任何事件之前以错误结束 emitter。
