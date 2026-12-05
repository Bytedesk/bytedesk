# DeepSeek TTS

DeepSeek **text-to-speech** (`POST /v1/tools/tts`). Audio is synthesized and streamed back; this package forwards it to the client without buffering in memory (a single response may be up to 30 minutes long).

- API reference: <https://api-docs.deepseek.com/zh-cn/api/tts/>
- User guide: <https://api-docs.deepseek.com/zh-cn/guides/tts>
- Upstream: `POST https://api.deepseek.com/v1/tools/tts`, `Authorization: Bearer {api-key}`
- Output: `audio/wav` (default) or `audio/pcm` (24 kHz / 16-bit signed / mono raw PCM)

> The streaming WebSocket variant (`wss://api.deepseek.com/v1/tools/tts`) for sending text in chunks is **not** part of this package (planned for phase 3). This package calls HTTP directly via `RestClient`; do not switch to an SDK model.

## Files

| File | Description |
| --- | --- |
| `DeepseekTtsRequest.java` | `text` (required), `voice_id` (`stella`/`tide`, default `stella`), `format` (`wav`/`pcm`, default `wav`), `filter_markdown` (default `true`) |
| `DeepseekTtsService.java` | Opens the upstream stream and returns an `AudioStream` (body + content type + sample rate); caller must close |
| `DeepseekTtsRestController.java` | `POST /deepseek/tools/tts`, streams via `StreamingResponseBody`, debug only |
| `package-info.java` | Package description |

## Configuration

Reuses the DeepSeek root-package configuration (`spring.ai.deepseek.api-key` / `base-url`). Optional `providerUid` query parameter is supported. The shared `spring.ai.deepseek.read-timeout` (default `180s`) applies between streamed chunks, not to the whole response.

## Endpoint

| Method | Path | Success response | Error response |
| --- | --- | --- | --- |
| POST | `/deepseek/tools/tts` | Audio bytes with upstream `Content-Type`, `Content-Disposition: attachment; filename=speech.{wav\|pcm}`, `X-Audio-Sample-Rate` (`24000` for pcm) | `JsonResult` (HTTP 200, `code=400/500` or upstream status) |

### Request parameters

| Parameter | Type | Required | Description |
| --- | --- | --- | --- |
| `text` | string | yes | Non-empty; whole request body ≤64 KiB |
| `voice_id` | string | no | `stella` (female, default) / `tide` (male) |
| `format` | string | no | `wav` (default) / `pcm` |
| `filter_markdown` | boolean | no | Strip Markdown before reading; default `true` |

## Example

```bash
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/tts' \
  --header 'Content-Type: application/json' \
  --data '{"text":"Hello from DeepSeek.","voice_id":"stella"}' \
  --output speech.wav

# Raw PCM (24 kHz, 16-bit, mono)
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/tts' \
  --header 'Content-Type: application/json' \
  --data '{"text":"你好，我是 DeepSeek。","voice_id":"tide","format":"pcm"}' \
  --output speech.pcm
```

## Errors

If the upstream returns a non-2xx status, or a 2xx with a JSON body instead of audio, the service raises `DeepseekApiException` and the controller answers with a `JsonResult` whose `code` is the upstream status (`400`, `402` balance, `429` rate limit, …) and whose `message` is the upstream `error.message`.
