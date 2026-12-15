# DeepSeek Models

DeepSeek **model list** (`GET /models`). Returns the available models with machine-readable metadata — display name, context window, output ceiling, input/output modalities, supported reasoning-effort levels, and per-protocol capabilities.

- API reference: <https://api-docs.deepseek.com/zh-cn/api/list-models/>
- Current models & pricing: <https://api-docs.deepseek.com/zh-cn/quick_start/pricing>
- Upstream: `GET https://api.deepseek.com/models`, `Authorization: Bearer {api-key}`

## Files

| File | Description |
| --- | --- |
| `DeepseekModel.java` | `id` / `object` / `owned_by` (required) + optional `name` / `context_window` / `max_output_tokens` / `input_modalities` / `output_modalities` / `effort{supported_levels, default_level}` / `api_capabilities{<protocol>:{…}}` |
| `DeepseekModelListResponse.java` | `object: list` + `data[]` |
| `DeepseekModelService.java` | `list()` — GET + parsing |
| `DeepseekModelRestController.java` | `GET /deepseek/models`, debug only |
| `package-info.java` | Package description |

`api_capabilities` attributes differ per protocol (`anthropic_messages` → `system_prompt_update`, `tool_update`; others may appear), so they are kept as a generic map rather than typed fields.

## Configuration

Reuses the DeepSeek root-package configuration (`spring.ai.deepseek.api-key` / `base-url`); optional `providerUid` query parameter.

## Endpoint

| Method | Path | Response |
| --- | --- | --- |
| GET | `/deepseek/models` | `JsonResult<DeepseekModelListResponse>` |
| POST | `/api/v1/provider/deepseek/models/sync?providerUid=...` | Add missing local models, returning the number added |
| GET | `/api/v1/provider/deepseek/models/missing?providerUid=...` | Preview local models absent from the upstream list |
| POST | `/api/v1/provider/deepseek/models/delete-missing?providerUid=...` | Recheck upstream and model names, then soft-delete the confirmed `{uid, name}` entries |

Admin endpoints require a configured provider API key and `LLM_PROVIDER_READ`; sync also requires `LLM_MODEL_CREATE`, and preview and deletion require `LLM_MODEL_DELETE`. Organization providers are limited to users in that organization or superusers, and platform providers to superusers. Sync does not overwrite, delete, or restore existing records, including soft-deleted models. Missing models are deleted only after manual confirmation. Empty or invalid upstream lists are rejected to prevent accidental deletion. Model ID and display name map to `name` and `nickname`; other upstream metadata is not persisted.

### Notable fields

| Field | Meaning |
| --- | --- |
| `context_window` | Total token capacity (input + output) |
| `max_output_tokens` | Server-side ceiling for `max_tokens` in a single response |
| `input_modalities` | `text`, `image` (which model accepts images) |
| `effort.supported_levels` | Accepted `reasoning_effort` values when thinking is on (excludes `none`) |
| `effort.default_level` | Server default when the request omits `reasoning_effort`; only present if the server defines one |
| `api_capabilities.anthropic_messages.system_prompt_update` | `leading-only` — only the first system prompt applies; `in-history` — later `system` messages update the prompt |
| `api_capabilities.anthropic_messages.tool_update` | `leading-only` — resend the full `tools` array on change; `addition-only` — deferred tools load via `tool_addition` / `tool_reference` |

## Example

```bash
curl 'http://127.0.0.1:9003/deepseek/models'
```

## Errors

HTTP 200 + `JsonResult`: upstream errors pass through their status (`401` auth, `429` rate limit) with the upstream `error.message`; unexpected failures → `code=500`.
