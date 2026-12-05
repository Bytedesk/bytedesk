# DeepSeek ASR

DeepSeek **speech-to-text** (`POST /v1/tools/asr`). The whole audio file is uploaded in one request and the full transcript is returned; streaming recognition is not supported.

- API reference: <https://api-docs.deepseek.com/zh-cn/api/asr/>
- User guide: <https://api-docs.deepseek.com/zh-cn/guides/asr>
- Upstream: `POST https://api.deepseek.com/v1/tools/asr` (`multipart/form-data`, single `file` field), `Authorization: Bearer {api-key}`
- Input: 16-bit PCM WAV (8 000 / 16 000 / 22 050 / 24 000 / 32 000 / 44 100 / 48 000 Hz) or Ogg Opus; mono or stereo (stereo → left channel only); ≤8 MiB; ≤120 s
- Language is auto-detected (20+ languages), there is no language parameter

> Calls HTTP directly via `RestClient`; do not switch to an SDK model. WAV files are pre-validated locally from the RIFF header (PCM format, 16-bit, supported sample rate, duration ≤120 s); Opus files are left to the upstream check.

## Files

| File | Description |
| --- | --- |
| `DeepseekAsrResponse.java` | `request_id` / `text` / `duration_ms` |
| `DeepseekAsrService.java` | Validation (size / extension / WAV header) + multipart HTTP + parsing |
| `DeepseekAsrRestController.java` | `POST /deepseek/tools/asr`, debug only |
| `package-info.java` | Package description |

## Configuration

Reuses the DeepSeek root-package configuration (`spring.ai.deepseek.api-key` / `base-url`); optional `providerUid` query parameter is supported.

## Endpoint

| Method | Path | Request | Response |
| --- | --- | --- | --- |
| POST | `/deepseek/tools/asr` | `multipart/form-data`: `file` (required), `providerUid` (optional) | `JsonResult<DeepseekAsrResponse>` |

## Example

```bash
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/asr' \
  --form 'file=@speech.wav'
```

## Errors

HTTP 200 + `JsonResult`: local validation failures → `code=400` with a descriptive message; upstream errors pass through their status — `400` (not 16-bit PCM WAV / Ogg Opus, or `file` missing), `408` (upload did not finish within 10 minutes), `413` (file > 8 MiB) — with the upstream `error.message`.
