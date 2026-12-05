# DeepSeek Tools (Search / Fetch)

DeepSeek **standalone web tools**: web search (`POST /v1/tools/search`) and page fetch (`POST /v1/tools/fetch`), returning structured results and Markdown page content respectively.

- API reference: [search](https://api-docs.deepseek.com/zh-cn/api/search/), [fetch](https://api-docs.deepseek.com/zh-cn/api/fetch/)
- User guide: <https://api-docs.deepseek.com/zh-cn/guides/search>
- Upstream base: `https://api.deepseek.com/v1/tools/*`
- Auth: `Authorization: Bearer {api-key}`

> These are **standalone HTTP endpoints** billed per successful request. They are different from the hosted tools `deepseek_web_search` / `deepseek_read_url` that are declared *inside* a Chat Completions request (handled by `DeepSeekChatModel`). Calls go straight to HTTP via `RestClient`; do not switch to an SDK model.

## Files

| File | Description |
| --- | --- |
| `DeepseekSearchRequest.java` | `query` (required, 1~128 chars), `count` (1~50, default 10), `ori_question`, `localization`, `need_content` |
| `DeepseekSearchResponse.java` | `results[]`: `rerank_score` / `title` / `url` / `snippet` / `summary` / `content` / `site_name` / `site_icon` / `date` / `authority` |
| `DeepseekSearchService.java` | Search service: validation + JSON call + parsing |
| `DeepseekSearchRestController.java` | `POST /deepseek/tools/search`, debug only |
| `DeepseekFetchRequest.java` | `url` (required) |
| `DeepseekFetchResponse.java` | `title` / `content` (Markdown) |
| `DeepseekFetchService.java` | Fetch service: URL validation + JSON call + parsing |
| `DeepseekFetchRestController.java` | `POST /deepseek/tools/fetch`, debug only |
| `package-info.java` | Package description |

## Configuration

Reuses the DeepSeek root-package configuration (`spring.ai.deepseek.api-key` / `base-url`); see [../file/readme.md](../file/readme.md). Both endpoints accept an optional `providerUid` query parameter.

## Endpoints

| Method | Path | Description |
| --- | --- | --- |
| POST | `/deepseek/tools/search` | Web search |
| POST | `/deepseek/tools/fetch` | Fetch a page as Markdown |

### Search parameters

| Parameter | Type | Required | Description |
| --- | --- | --- | --- |
| `query` | string | yes | 1~128 Unicode chars; supports `site:`, `-site:`, `lang:`, `after:`, `before:`, quotes |
| `count` | integer | no | 1~50, default 10 |
| `ori_question` | string | no | Original user question, 1~128 chars, improves intent |
| `localization` | string | no | IP used to localize results |
| `need_content` | boolean | no | Return page body in `content`; default `false` (then `content=""`) |

### Fetch parameters

| Parameter | Type | Required | Description |
| --- | --- | --- | --- |
| `url` | string | yes | ≤8192 chars, http/https with host, no username/password |

## Examples

```bash
# Search, 5 results without page bodies
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/search' \
  --header 'Content-Type: application/json' \
  --data '{"query":"DeepSeek API documentation","count":5,"need_content":false}'

# Restrict to a site and include page bodies
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/search' \
  --header 'Content-Type: application/json' \
  --data '{"query":"DeepSeek site:github.com","count":10,"need_content":true}'

# Fetch a page as Markdown
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/fetch' \
  --header 'Content-Type: application/json' \
  --data '{"url":"https://api-docs.deepseek.com/zh-cn/"}'
```

## Errors

HTTP 200 + `JsonResult`: parameter violations → `code=400`; upstream errors pass through their status (`402` insufficient balance, `404` fetch found no extractable content, `413` body too large, `429` QPS limit) with the upstream `error.message`; unexpected → `code=500`. Per the official guide, retry only on `408` / `429` / `5xx`.
