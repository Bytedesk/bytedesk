# DeepSeek Provider

Bytedesk 的 DeepSeek 集成。`com.bytedesk.ai.provider.deepseek` 下并存两层：

1. **Chat（经 Spring AI）** —— `SpringAIDeepseekChatConfig` / `SpringAIDeepseekChatService` / `SpringAIDeepseekService` / `SpringAIDeepseekChatController` 封装 `DeepSeekChatModel`，由 `spring.ai.deepseek.chat.enabled=true` 启用。这是机器人对话主链路，本次未改动。
2. **直连 REST（经 `RestClient`）** —— 调用 `spring-ai-deepseek` **不覆盖**的官方 HTTP 接口的子包。仅受 `bytedesk.debug=true` 门禁（**不受** `chat.enabled` 约束），均支持可选 `providerUid` 查询参数，用于指定后台配置的 `deepseek` provider。

> 不要在这里引入 z-ai-sdk 或任何 SDK 模型。`spring-ai-deepseek` 只暴露 chat；Files / Tools / TTS / ASR 必须保持直连 HTTP。

- 官方文档：<https://api-docs.deepseek.com/zh-cn/>
- 规划文档：[`docs/plans/done/2026-12-02-deepseek-provider-rest-api-plan.md`](../../../../../../../docs/plans/done/2026-12-02-deepseek-provider-rest-api-plan.md)
- 机器人对话工具调用：[DeepSeek 机器人工具调用链](robot-tools.zh.md)

## 共用基础设施（根包）

| 类 | 职责 |
| --- | --- |
| `DeepseekProperties` | `spring.ai.deepseek.base-url`（默认 `https://api.deepseek.com`）、`api-key`、`connect-timeout`（10 s）、`read-timeout`（**180 s**，按 OCR 最慢接口设定） |
| `DeepseekUrlUtils` | 规范化 baseUrl：trim、去尾 `/`、剥离误填的 `/v1`、`/beta`、`/anthropic` 尾段。因上游前缀不统一（`/files`、`/v1/tools/*`、`/beta/completions`、`/anthropic/v1/messages`），各接口自行拼接完整路径 |
| `DeepseekCredentialsResolver` | 按 `providerUid`（须 `type=deepseek`）解析 `(baseUrl, apiKey)`，否则回落全局配置 |
| `DeepseekRestClientFactory` | 克隆 Boot 自动配置的 `RestClient.Builder`（保留其 request factory 与拦截器），追加 `Authorization: Bearer`、`Accept-Encoding: identity`（DeepSeek gzip/SSE 规避）、把 OpenAI 风格 `error{message,type,code}` 解析为 `DeepseekApiException` 的状态处理器，并按 `(baseUrl, sha256(apiKey))` 缓存 |
| `DeepseekApiException` | 携带上游 HTTP 状态码 + `type` + `code` + `message` |
| `DeepseekSseForwarder` | Responses / Messages 共用的 SSE 透传骨架：原样转发每行 `event:` / `data:`、丢弃保活注释、读到终止事件关闭上游、区分正常终止与错误帧终止 |

## REST 接口（第 1~3 期 —— 官方 16 个接口已全部覆盖）

| 方法 | 路径 | 子包 | 上游 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/deepseek/files` | [file](file/readme.zh.md) | `POST /files` | multipart；**`purpose` 必须排在 `file` 之前**；可选 `expires_after_seconds` 3600~2592000 |
| GET | `/deepseek/files` | file | `GET /files` | `after` / `limit`（1~1000）/ `order`（asc/desc）/ `purpose` |
| GET | `/deepseek/files/{fileId}` | file | `GET /files/{id}` | |
| DELETE | `/deepseek/files/{fileId}` | file | `DELETE /files/{id}` | |
| POST | `/deepseek/tools/search` | [tool](tool/readme.zh.md) | `POST /v1/tools/search` | `query` 1~128 字符、`count` 1~50、`need_content` |
| POST | `/deepseek/tools/fetch` | tool | `POST /v1/tools/fetch` | 返回 `title` + Markdown `content`；抓不到正文时 404 |
| POST | `/deepseek/tools/tts` | [tts](tts/readme.zh.md) | `POST /v1/tools/tts` | 流式透传 `audio/wav` / `audio/pcm`，不聚合；`X-Audio-Sample-Rate` |
| POST | `/deepseek/tools/asr` | [asr](asr/readme.zh.md) | `POST /v1/tools/asr` | multipart；16 位 PCM WAV（本地预校验头）或 Ogg Opus；≤8 MiB / ≤120 秒 |
| POST | `/deepseek/responses` | [response](response/readme.zh.md) | `POST /responses` | OpenAI Responses 格式，**无状态**；请求体透传；`stream=true` → SSE（`response.completed/incomplete/failed`，无 `[DONE]`） |
| POST | `/deepseek/messages` | [message](message/readme.zh.md) | `POST /anthropic/v1/messages` | Anthropic Messages 格式；请求体透传；可选 `anthropic-version` / `anthropic-beta`；`stream=true` → SSE（`message_stop`，无 `[DONE]`） |
| GET | `/deepseek/models` | [model](model/readme.zh.md) | `GET /models` | 强类型 DTO：上下文窗口、输出上限、模态、推理档位、按协议能力 |
| GET | `/deepseek/user/balance` | [balance](balance/readme.zh.md) | `GET /user/balance` | 强类型 DTO；金额保持字符串 |
| POST | `/deepseek/tools/ocr` | [ocr](ocr/readme.zh.md) | `POST /v1/tools/ocr` | multipart；**`purpose` 排在 `file` 之前**；按页结果；≤100 MiB / ≤1000 页 |
| POST | `/deepseek/completions` | [completion](completion/readme.zh.md) | `POST /beta/completions` | FIM（`prompt` + `suffix`）；强类型 DTO；`stream=true` → SSE，以 `data: [DONE]` 结尾 |
| WS | `/ws/deepseek/tts` | [tts/websocket](tts/websocket/readme.zh.md) | `wss://…/v1/tools/tts` | **需显式开启**的桥接（`spring.ai.deepseek.tts.websocket.enabled=true`）；后端注入 Bearer；文本↔文本、二进制音频原样转发 |

所有 REST 接口失败时返回 **HTTP 200** + `JsonResult`：参数错误 `code=400`，DeepSeek 上游错误透传其状态码（带上游 `error.message`），其它 `code=500`。成功时的例外：HTTP TTS 返回音频二进制；Responses / Messages / FIM 在 `stream=true` 时返回 `text/event-stream`；TTS WebSocket 桥接走 WebSocket。

### 流式透传规则（Responses / Messages）

- 每条上游事件以 `event: <name>` + `data: <payload>` 重新写出，<b>保留</b> `event:` 名（与 zhipuai 的辅助类不同，后者会丢弃它）。
- 保活注释行（`: …`）丢弃；Messages 的 `ping` 事件透传。
- 读到终止事件后关闭上游连接并完成 `SseEmitter`，客户端不会为等待 FIN 而悬挂。
- <b>不发送也不追加</b> `data: [DONE]`。
- 上游在终止事件前关闭 → emitter 以错误结束（响应不完整）。
- Messages 可能出现<b>无名</b> `data: {"error":{…}}` 帧（等待生成开始超时）：先透传，再以错误结束 emitter，而非静默成功。
- <b>FIM 补全是例外</b>：其上游流*确实*以 `data: [DONE]` 结尾，原样透传后再关闭。

### TTS WebSocket 桥接

浏览器无法给 WebSocket 握手加 `Authorization` 头，因此 `/ws/deepseek/tts` 是后端桥接：用 API Key 连上游 `wss://`，原样转发帧。通过 `spring.ai.deepseek.tts.websocket.enabled=true` 显式开启（默认<b>关闭</b>，端点根本不注册）；仍受 `bytedesk.debug=true` 门禁。协议见 [tts/websocket/readme.zh.md](tts/websocket/readme.zh.md)。

### 覆盖范围

官方侧边栏全部 **16** 个接口已覆盖：Chat Completions（Spring AI，原有）+ Files ×4、Search、Fetch、TTS、ASR、Responses、Messages、Models、Balance、OCR、FIM，以及 TTS WebSocket。

## 配置

```properties
# chat 与直连 REST 共用（必填）
spring.ai.deepseek.api-key=sk-xxx
spring.ai.deepseek.base-url=https://api.deepseek.com
# 可选，仅直连 REST 使用
spring.ai.deepseek.connect-timeout=10s
spring.ai.deepseek.read-timeout=180s
# 直连 REST Controller 门禁
bytedesk.debug=true
```

## 快速验证

```bash
curl 'http://127.0.0.1:9003/deepseek/files?limit=5'
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/search' \
  -H 'Content-Type: application/json' -d '{"query":"DeepSeek API documentation","count":3}'
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/tts' \
  -H 'Content-Type: application/json' -d '{"text":"你好"}' --output speech.wav
curl --no-buffer --request POST 'http://127.0.0.1:9003/deepseek/responses' \
  -H 'Content-Type: application/json' -d '{"model":"deepseek-flash","input":"你好","stream":true}'
curl 'http://127.0.0.1:9003/deepseek/models'
curl 'http://127.0.0.1:9003/deepseek/user/balance'
curl --request POST 'http://127.0.0.1:9003/deepseek/completions' \
  -H 'Content-Type: application/json' -d '{"model":"deepseek-flash","prompt":"def add(a, b):\n    ","suffix":"\n    return a + b"}'
```

单元测试：`modules/ai/src/test/java/com/bytedesk/ai/provider/deepseek/**`（`./starter/mvnw -f modules/ai/pom.xml test -Dtest='Deepseek*Test'`）。
