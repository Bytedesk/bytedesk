# DeepSeek Provider

DeepSeek integration for Bytedesk. Two layers live side by side under `com.bytedesk.ai.provider.deepseek`:

1. **Chat (via Spring AI)** — `SpringAIDeepseekChatConfig` / `SpringAIDeepseekChatService` / `SpringAIDeepseekService` / `SpringAIDeepseekChatController` wrap `DeepSeekChatModel`. Enabled by `spring.ai.deepseek.chat.enabled=true`. This is the robot conversation path and is unchanged.
2. **Direct REST (via `RestClient`)** — sub-packages that call the official HTTP endpoints `spring-ai-deepseek` does **not** cover. They are gated only by `bytedesk.debug=true` (not by `chat.enabled`) and all accept an optional `providerUid` query parameter to use a `deepseek` provider stored in the admin console.

> Do not introduce the z-ai-sdk / any SDK model here. `spring-ai-deepseek` only exposes chat; Files, Tools, TTS and ASR must stay on direct HTTP.

- Official docs: <https://api-docs.deepseek.com/zh-cn/>
- Plan: [`docs/plans/done/2026-12-02-deepseek-provider-rest-api-plan.md`](../../../../../../../docs/plans/done/2026-12-02-deepseek-provider-rest-api-plan.md)

## Shared infrastructure (root package)

| Class | Responsibility |
| --- | --- |
| `DeepseekProperties` | `spring.ai.deepseek.base-url` (default `https://api.deepseek.com`), `api-key`, `connect-timeout` (10 s), `read-timeout` (**180 s**, sized for OCR) |
| `DeepseekUrlUtils` | Normalizes the base URL: trim, strip trailing `/`, strip mistaken `/v1`, `/beta`, `/anthropic` suffixes. Each endpoint appends its own full path because upstream prefixes differ (`/files`, `/v1/tools/*`, `/beta/completions`, `/anthropic/v1/messages`) |
| `DeepseekCredentialsResolver` | Resolves `(baseUrl, apiKey)` from `providerUid` (must be `type=deepseek`) or falls back to global properties |
| `DeepseekRestClientFactory` | Clones the Boot auto-configured `RestClient.Builder` (keeps its request factory + interceptors), adds `Authorization: Bearer`, `Accept-Encoding: identity` (DeepSeek gzip/SSE workaround), a status handler that parses OpenAI-style `error{message,type,code}` into `DeepseekApiException`, and caches per `(baseUrl, sha256(apiKey))` |
| `DeepseekApiException` | Carries upstream HTTP status + `type` + `code` + `message` |
| `DeepseekSseForwarder` | Shared SSE passthrough for Responses / Messages: forwards each `event:` / `data:` line verbatim, drops keep-alive comments, closes the upstream after the terminal event, distinguishes a normal terminal from an error-frame terminal |

## REST endpoints (phases 1–3 — all 16 official endpoints covered)

| Method | Path | Sub-package | Upstream | Notes |
| --- | --- | --- | --- | --- |
| POST | `/deepseek/files` | [file](file/readme.md) | `POST /files` | multipart; **`purpose` must precede `file`**; optional `expires_after_seconds` 3600~2592000 |
| GET | `/deepseek/files` | file | `GET /files` | `after` / `limit` (1~1000) / `order` (asc/desc) / `purpose` |
| GET | `/deepseek/files/{fileId}` | file | `GET /files/{id}` | |
| DELETE | `/deepseek/files/{fileId}` | file | `DELETE /files/{id}` | |
| POST | `/deepseek/tools/search` | [tool](tool/readme.md) | `POST /v1/tools/search` | `query` 1~128 chars, `count` 1~50, `need_content` |
| POST | `/deepseek/tools/fetch` | tool | `POST /v1/tools/fetch` | returns `title` + Markdown `content`; 404 when nothing extractable |
| POST | `/deepseek/tools/tts` | [tts](tts/readme.md) | `POST /v1/tools/tts` | streams `audio/wav` / `audio/pcm`, no buffering; `X-Audio-Sample-Rate` |
| POST | `/deepseek/tools/asr` | [asr](asr/readme.md) | `POST /v1/tools/asr` | multipart; 16-bit PCM WAV (header pre-validated) or Ogg Opus; ≤8 MiB / ≤120 s |
| POST | `/deepseek/responses` | [response](response/readme.md) | `POST /responses` | OpenAI Responses format, **stateless**; body passed through; `stream=true` → SSE (`response.completed/incomplete/failed`, no `[DONE]`) |
| POST | `/deepseek/messages` | [message](message/readme.md) | `POST /anthropic/v1/messages` | Anthropic Messages format; body passed through; optional `anthropic-version` / `anthropic-beta`; `stream=true` → SSE (`message_stop`, no `[DONE]`) |
| GET | `/deepseek/models` | [model](model/readme.md) | `GET /models` | typed DTO: context window, output ceiling, modalities, effort levels, per-protocol capabilities |
| GET | `/deepseek/user/balance` | [balance](balance/readme.md) | `GET /user/balance` | typed DTO; amounts kept as strings |
| POST | `/deepseek/tools/ocr` | [ocr](ocr/readme.md) | `POST /v1/tools/ocr` | multipart; **`purpose` before `file`**; per-page results; ≤100 MiB / ≤1000 pages |
| POST | `/deepseek/completions` | [completion](completion/readme.md) | `POST /beta/completions` | FIM (`prompt` + `suffix`); typed DTO; `stream=true` → SSE ending with `data: [DONE]` |
| WS | `/ws/deepseek/tts` | [tts/websocket](tts/websocket/readme.md) | `wss://…/v1/tools/tts` | **opt-in** bridge (`spring.ai.deepseek.tts.websocket.enabled=true`); backend injects Bearer; relays text↔text and binary audio |

Every REST endpoint returns **HTTP 200** with a `JsonResult` body on failure: `code=400` for parameter violations, the upstream status for DeepSeek errors (with the upstream `error.message`), `code=500` otherwise. Exceptions on success: HTTP TTS returns raw audio bytes; Responses / Messages / FIM with `stream=true` return `text/event-stream`; the TTS WebSocket bridge speaks WebSocket.

### Streaming passthrough rules (Responses / Messages)

- Each upstream event is re-emitted as `event: <name>` + `data: <payload>` — the `event:` name is preserved (unlike the zhipuai helper, which drops it).
- Keep-alive comment lines (`: …`) are dropped; Messages `ping` events are forwarded.
- After the terminal event the upstream connection is closed and the `SseEmitter` completes — the client does not hang waiting for a FIN.
- **No `data: [DONE]`** is sent or added.
- Upstream closing before the terminal event → the emitter ends with an error (incomplete response).
- Messages may deliver an **unnamed** `data: {"error":{…}}` frame (generation-start timeout): it is forwarded, then the emitter ends with an error rather than silently succeeding.
- **FIM completion is the exception**: its upstream stream *does* end with `data: [DONE]`, which is forwarded as-is before closing.

### TTS WebSocket bridge

Browsers cannot set an `Authorization` header on a WebSocket handshake, so `/ws/deepseek/tts` is a backend bridge: it opens the upstream `wss://` with the API key and relays frames verbatim. Opt-in via `spring.ai.deepseek.tts.websocket.enabled=true` (default **off**, so the endpoint is not even registered); still gated by `bytedesk.debug=true`. See [tts/websocket/readme.md](tts/websocket/readme.md) for the protocol.

### Coverage

All **16** endpoints in the official sidebar are now covered: Chat Completions (Spring AI, pre-existing) + Files ×4, Search, Fetch, TTS, ASR, Responses, Messages, Models, Balance, OCR, FIM, and the TTS WebSocket.

## Configuration

```properties
# Shared by chat and direct REST (required)
spring.ai.deepseek.api-key=sk-xxx
spring.ai.deepseek.base-url=https://api.deepseek.com
# Optional, direct REST only
spring.ai.deepseek.connect-timeout=10s
spring.ai.deepseek.read-timeout=180s
# Gate for the direct REST controllers
bytedesk.debug=true
```

## Quick test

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

Unit tests: `modules/ai/src/test/java/com/bytedesk/ai/provider/deepseek/**` (`./starter/mvnw -f modules/ai/pom.xml test -Dtest='Deepseek*Test'`).
