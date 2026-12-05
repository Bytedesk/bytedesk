# DeepSeek FIM Completion

DeepSeek **Fill-In-the-Middle completion** (`POST /beta/completions`, Beta). Given a `prompt` (and optionally a `suffix`), the model fills the gap. Unlike Chat Completions this lives under the `/beta` base path and returns a `text_completion` object (`choices[].text`).

- API reference: <https://api-docs.deepseek.com/zh-cn/api/create-completion/>
- Upstream: `POST https://api.deepseek.com/beta/completions`, `Authorization: Bearer {api-key}`
- Models: `deepseek-flash`, `deepseek-v4-pro`

> Streaming here ends with `data: [DONE]` — the official behaviour, **unlike** Responses / Messages which never send it. The `[DONE]` frame is forwarded as-is, then the upstream is closed. Calls go straight to HTTP via `RestClient`; do not switch to an SDK model.

## Files

| File | Description |
| --- | --- |
| `DeepseekCompletionRequest.java` | `model` + `prompt` (required); optional `suffix`, `echo`, `logprobs` (0–20), `max_tokens`, `stop` (string or ≤16 strings), `stream`, `stream_options`, `temperature` (0–2), `top_p` (0–1], `frequency_penalty`, `presence_penalty` |
| `DeepseekCompletionResponse.java` | `id` / `choices[]{text, index, logprobs, finish_reason}` / `created` / `model` / `system_fingerprint` / `object` (`text_completion`) / `usage` + `getText()` |
| `DeepseekCompletionService.java` | `complete()` (sync) and `completeStreamToEmitter()` (forces `stream=true`) |
| `DeepseekCompletionRestController.java` | `POST /deepseek/completions`, routes on `stream`, debug only |
| `package-info.java` | Package description |

## Configuration

Reuses the DeepSeek root-package configuration; optional `providerUid` query parameter.

## Endpoint

| Method | Path | `stream` | Response |
| --- | --- | --- | --- |
| POST | `/deepseek/completions` | `false` / absent | `JsonResult<DeepseekCompletionResponse>` |
| POST | `/deepseek/completions` | `true` | `text/event-stream` — each upstream `data:` frame as-is, ending with `data: [DONE]` |

### Validation rules (enforced locally → `code=400`)

| Rule | Reason |
| --- | --- |
| `echo` cannot be combined with `suffix` or `logprobs` | Official constraint |
| `logprobs` 0–20 | Official range |
| `stop`: at most 16 items, none null / empty — **whitespace-only is allowed** (e.g. `"\n\n"`, the classic FIM stop) | Official: "each string cannot be empty" |
| `stream_options` requires `stream=true` | Upstream returns 400 otherwise |
| `temperature` 0–2, `top_p` (0–1], `max_tokens` ≥ 0 | Official ranges |

## Examples

```bash
# FIM: fill the body of a function
curl --request POST 'http://127.0.0.1:9003/deepseek/completions' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","prompt":"def add(a, b):\n    ","suffix":"\n    return a + b"}'

# Stream
curl --no-buffer --request POST 'http://127.0.0.1:9003/deepseek/completions' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","prompt":"def fib(n):\n    ","stream":true}'
```

## Errors

Sync: HTTP 200 + `JsonResult`, `code=400` for the rules above, upstream status otherwise. Stream: non-2xx upstream responses end the emitter with an error before any frame; a close before `[DONE]` is treated as incomplete.
