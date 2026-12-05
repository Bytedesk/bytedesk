# DeepSeek Files

DeepSeek **Files API** sub-package: upload, list, retrieve, and delete files. The returned `file_id` (`file-api-...`) can be referenced from Chat Completions requests (images, plain text, spreadsheets, e-books) or used for document parsing.

- API reference: <https://api-docs.deepseek.com/zh-cn/api/create-file/>, [list](https://api-docs.deepseek.com/zh-cn/api/list-files/), [retrieve](https://api-docs.deepseek.com/zh-cn/api/retrieve-file/), [delete](https://api-docs.deepseek.com/zh-cn/api/delete-file/)
- User guide: <https://api-docs.deepseek.com/zh-cn/guides/files_api>
- Endpoints (upstream): `POST /files`, `GET /files`, `GET /files/{file_id}`, `DELETE /files/{file_id}` on `https://api.deepseek.com`
- Auth: `Authorization: Bearer {api-key}`

> This package calls the open platform directly through `RestClient`. `spring-ai-deepseek` only covers Chat Completions, so Files (and the other tool endpoints) must go straight to HTTP. Do not switch these back to an SDK model.

## Files

| File | Description |
| --- | --- |
| `DeepseekFileObject.java` | File object: `id` / `object` / `bytes` / `created_at` / `filename` / `purpose` / `expires_at` (only when expiry was set) |
| `DeepseekFileListResponse.java` | Cursor-paginated list: `object` / `data[]` / `first_id` / `last_id` / `has_more` |
| `DeepseekFileDeletedResponse.java` | Delete result: `id` / `object` / `deleted` |
| `DeepseekFileService.java` | Core service: validation + multipart HTTP (field order) + response parsing |
| `DeepseekFileRestController.java` | REST endpoints under `/deepseek/files`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

Reuses the DeepSeek root-package configuration; no new properties are required:

```properties
# API key (required). When blank the service reports itself as unavailable
spring.ai.deepseek.api-key=sk-xxx
# Service base URL (optional), defaults to https://api.deepseek.com
# A mistaken /v1, /beta or /anthropic suffix is stripped by DeepseekUrlUtils; each endpoint appends its own path
spring.ai.deepseek.base-url=https://api.deepseek.com
# Debug-endpoint switch
bytedesk.debug=true
```

Every endpoint also accepts an optional `providerUid` query parameter to use a `deepseek` provider stored in the admin console (`bytedesk_ai_provider`) instead of the global key.

## Endpoints

| Method | Path | Description |
| --- | --- | --- |
| POST | `/deepseek/files` (multipart `file` + `purpose` [+ `expires_after_seconds`] [+ `providerUid`]) | Upload |
| GET | `/deepseek/files?after=&limit=&order=&purpose=` | List (cursor pagination, `limit` 1~1000 default 1000, `order` asc/desc) |
| GET | `/deepseek/files/{fileId}` | Retrieve |
| DELETE | `/deepseek/files/{fileId}` | Delete |

### Upload parameters

| Parameter | Type | Required | Description |
| --- | --- | --- | --- |
| `file` | binary | yes | Image ≤64 MiB (JPEG/PNG/GIF/WebP); PDF/Word/PPT ≤100 MiB; plain text / XLSX / EPUB / MOBI ≤32 MiB |
| `purpose` | string | yes | `user_data` (reference in chat), `text_recognition` (text only), `rich_layout_recognition` (text + images) |
| `expires_after_seconds` | integer | no | 3600~2592000; omitted = permanent |
| `providerUid` | string | no | Admin-configured provider uid |

> **Field order matters.** When uploading documents, the official API requires `purpose` to appear **before** `file` in the multipart body; otherwise it returns `400`. `DeepseekFileService` enforces this order (`purpose` → `expires_after[anchor]`/`[seconds]` → `file`) and a unit test guards it.

## Examples

```bash
# Upload an image for chat
curl --request POST 'http://127.0.0.1:9003/deepseek/files' \
  --form 'purpose=user_data' \
  --form 'file=@image.jpg'

# Upload a PDF that expires in 1 hour
curl --request POST 'http://127.0.0.1:9003/deepseek/files' \
  --form 'purpose=text_recognition' \
  --form 'expires_after_seconds=3600' \
  --form 'file=@contract.pdf'

# List newest 20 image files
curl 'http://127.0.0.1:9003/deepseek/files?limit=20&order=desc&purpose=user_data'

# Retrieve / delete
curl 'http://127.0.0.1:9003/deepseek/files/file-api-abc'
curl --request DELETE 'http://127.0.0.1:9003/deepseek/files/file-api-abc'
```

## Errors

Responses always use HTTP 200 with a `JsonResult` body: parameter violations → `code=400`, upstream DeepSeek errors → the upstream HTTP status (`401` auth, `402` balance, `413` too large, `429` rate limit, …) with the upstream `error.message`, unexpected failures → `code=500`.
