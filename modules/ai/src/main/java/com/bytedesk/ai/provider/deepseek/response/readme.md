# DeepSeek Responses

DeepSeek **Responses API** (`POST /responses`) — OpenAI Responses API format. The endpoint is **stateless**: the server stores nothing, so `store`, `previous_response_id` and `background` are ignored and multi-turn conversations must resend the full history in `input`.

- API reference: <https://api-docs.deepseek.com/zh-cn/api/create-response/>
- User guide: <https://api-docs.deepseek.com/zh-cn/guides/responses_api>
- Upstream: `POST https://api.deepseek.com/responses`, `Authorization: Bearer {api-key}`

> The official parameter list is large and evolves quickly, so the request body is **passed through** as a JSON tree — only `model` is validated and `stream` is read. Streaming events are forwarded line by line, preserving the `event:` name. Calls go straight to HTTP via `RestClient`; do not switch to an SDK model.

## Files

| File | Description |
| --- | --- |
| `DeepseekResponseCreateRequest.java` | Wraps the raw `ObjectNode`; `getModel()`, `isStream()`, `setStream()`, `ofText(model, input)` |
| `DeepseekResponseService.java` | `create()` (sync, returns `JsonNode`) and `createStreamToEmitter()` (forces `stream=true`) |
| `DeepseekResponseRestController.java` | `POST /deepseek/responses`, routes on `stream`, debug only |
| `package-info.java` | Package description |

Streaming is implemented by the shared [`DeepseekSseForwarder`](../DeepseekSseForwarder.java) (root package), also used by the Messages sub-package.

## Configuration

Reuses the DeepSeek root-package configuration (`spring.ai.deepseek.api-key` / `base-url`); optional `providerUid` query parameter.

## Endpoint

| Method | Path | `stream` | Response |
| --- | --- | --- | --- |
| POST | `/deepseek/responses` | `false` / absent | `JsonResult<JsonNode>` — upstream response body as-is |
| POST | `/deepseek/responses` | `true` | `text/event-stream` — each upstream event re-emitted as `event: <name>` + `data: <payload>` |

### Streaming semantics

- Terminal events: `response.completed`, `response.incomplete`, `response.failed`. After the terminal event the upstream connection is closed and the emitter completes.
- **No `data: [DONE]`** is sent or added.
- Keep-alive comment lines (`: …`) are dropped. Unnamed `data:` frames (no `event:`) are forwarded with data only.
- If the upstream closes before a terminal event the response is incomplete and the emitter ends with an error.

## Examples

```bash
# Sync
curl --request POST 'http://127.0.0.1:9003/deepseek/responses' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","input":"用一句话介绍你自己。"}'

# Stream (reasoning enabled)
curl --no-buffer --request POST 'http://127.0.0.1:9003/deepseek/responses' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","input":"你好","reasoning":{"effort":"high"},"stream":true}'
```

## Errors

Sync: HTTP 200 + `JsonResult`, `code=400` for a blank `model`, the upstream status for DeepSeek errors. Stream: non-2xx upstream responses surface before any event and end the emitter with an error; parameter errors return a `JsonResult` instead of an emitter.
