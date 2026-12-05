# DeepSeek Responses

DeepSeek **Responses API**（`POST /responses`）—— OpenAI Responses API 格式。该接口<b>无状态</b>：服务端不存储任何内容，`store`、`previous_response_id`、`background` 均被忽略，多轮对话需在 `input` 中回传完整历史。

- 接口文档：<https://api-docs.deepseek.com/zh-cn/api/create-response/>
- 使用指南：<https://api-docs.deepseek.com/zh-cn/guides/responses_api>
- 上游：`POST https://api.deepseek.com/responses`，`Authorization: Bearer {api-key}`

> 官方参数众多且迭代很快，因此请求体以 JSON 树<b>透传</b>——只校验 `model`、读取 `stream`。流式事件逐行透传并保留 `event:` 名。通过 `RestClient` 直连 HTTP，不要切回 SDK 模型。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekResponseCreateRequest.java` | 包装原始 `ObjectNode`；`getModel()`、`isStream()`、`setStream()`、`ofText(model, input)` |
| `DeepseekResponseService.java` | `create()`（同步，返回 `JsonNode`）与 `createStreamToEmitter()`（强制 `stream=true`） |
| `DeepseekResponseRestController.java` | `POST /deepseek/responses`，按 `stream` 分流，仅 debug 可用 |
| `package-info.java` | 包说明 |

流式由根包共享的 [`DeepseekSseForwarder`](../DeepseekSseForwarder.java) 实现，Messages 子包同样复用。

## 配置

复用 DeepSeek 根包配置（`spring.ai.deepseek.api-key` / `base-url`），支持可选 `providerUid` 查询参数。

## 接口

| 方法 | 路径 | `stream` | 响应 |
| --- | --- | --- | --- |
| POST | `/deepseek/responses` | `false` / 缺省 | `JsonResult<JsonNode>` —— 上游响应体原样返回 |
| POST | `/deepseek/responses` | `true` | `text/event-stream` —— 每条上游事件以 `event: <name>` + `data: <payload>` 重新写出 |

### 流式语义

- 终止事件：`response.completed`、`response.incomplete`、`response.failed`。读到终止事件后关闭上游连接并完成 emitter。
- <b>不发送也不追加</b> `data: [DONE]`。
- 保活注释行（`: …`）丢弃；无名 `data:` 帧（无 `event:`）仅透传 data。
- 上游在终止事件前关闭连接视为不完整，emitter 以错误结束。

## 示例

```bash
# 同步
curl --request POST 'http://127.0.0.1:9003/deepseek/responses' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","input":"用一句话介绍你自己。"}'

# 流式（开启思考）
curl --no-buffer --request POST 'http://127.0.0.1:9003/deepseek/responses' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","input":"你好","reasoning":{"effort":"high"},"stream":true}'
```

## 错误

同步：HTTP 200 + `JsonResult`，`model` 为空 → `code=400`，上游错误透传其状态码。流式：上游非 2xx 在任何事件之前暴露并以错误结束 emitter；参数错误直接返回 `JsonResult` 而非 emitter。
