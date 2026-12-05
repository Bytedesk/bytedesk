# DeepSeek Messages

DeepSeek **Messages API** (`POST /anthropic/v1/messages`) — Anthropic Messages API format. The conversation history must be supplied in `messages` on every request.

- API reference: <https://api-docs.deepseek.com/zh-cn/api/create-message/>
- User guide: <https://api-docs.deepseek.com/zh-cn/guides/anthropic_api>
- Upstream: `POST https://api.deepseek.com/anthropic/v1/messages` (the Anthropic SDK uses base `https://api.deepseek.com/anthropic` and appends `/v1/messages`)
- Auth: `Authorization: Bearer {api-key}` (or `x-api-key`; `Authorization` wins when both are present)

> The parameter list evolves quickly, so the request body is **passed through** as a JSON tree — only `model` and a non-empty `messages` array are validated, and `stream` is read. Compatibility fields `container`, `mcp_servers`, `service_tier` and `top_k` are ignored upstream. Calls go straight to HTTP via `RestClient`; do not switch to an SDK model.

## Files

| File | Description |
| --- | --- |
| `DeepseekMessageRequest.java` | Wraps the raw `ObjectNode`; `getModel()`, `isStream()`, `setStream()`, `ofUserText(model, text)` |
| `DeepseekMessageService.java` | `create()` (sync) and `createStreamToEmitter()` (forces `stream=true`); forwards optional `anthropic-*` headers |
| `DeepseekMessageRestController.java` | `POST /deepseek/messages`, routes on `stream`, debug only |
| `package-info.java` | Package description |

Streaming uses the shared [`DeepseekSseForwarder`](../DeepseekSseForwarder.java) with a Messages-specific terminal predicate: `message_stop` ends normally, an **unnamed error frame** ends with an error.

## Configuration

Reuses the DeepSeek root-package configuration (`spring.ai.deepseek.api-key` / `base-url`); optional `providerUid` query parameter.

## Endpoint

| Method | Path | `stream` | Response |
| --- | --- | --- | --- |
| POST | `/deepseek/messages` | `false` / absent | `JsonResult<JsonNode>` — Anthropic `message` object as-is |
| POST | `/deepseek/messages` | `true` | `text/event-stream` — `event: <name>` + `data: <payload>` per upstream event |

### Optional headers

| Header | Purpose |
| --- | --- |
| `anthropic-version` | Forwarded as-is (upstream ignores it for `/messages`) |
| `anthropic-beta` | Required by the upstream when images use `source.type=file` — send `files-api-2025-04-14` |

### Streaming semantics

- Order: `message_start` → `content_block_start` / `content_block_delta` / `content_block_stop` → `message_delta` → `message_stop`. `ping` events and keep-alive comments (`: …`) may be interleaved; comments are dropped, `ping` is forwarded.
- **No `data: [DONE]`**. Terminal event is `message_stop`.
- **Unnamed error frame**: if waiting for generation to start times out, the server may send `data: {"error":{"message":"…"}}` with no `event:` name and then close. The frame is forwarded to the client, then the emitter ends with an error.
- A close before `message_stop` is treated as incomplete and ends the emitter with an error.
- Tool-input JSON deltas must be concatenated by the client and parsed after `content_block_stop`.

## Examples

```bash
# Sync
curl --request POST 'http://127.0.0.1:9003/deepseek/messages' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","max_tokens":1024,"messages":[{"role":"user","content":"Hello!"}]}'

# Stream with thinking enabled
curl --no-buffer --request POST 'http://127.0.0.1:9003/deepseek/messages' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","max_tokens":2048,"thinking":{"type":"enabled"},"messages":[{"role":"user","content":"你好"}],"stream":true}'
```

## Errors

Sync: HTTP 200 + `JsonResult`, `code=400` for missing `model` / empty `messages`, the upstream status for DeepSeek errors. Upstream error bodies use the Anthropic shape `{type:"error", error:{type,message}}` and are parsed into the result message. Stream: non-2xx upstream responses end the emitter with an error before any event.
