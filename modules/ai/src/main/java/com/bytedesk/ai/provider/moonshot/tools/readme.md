# Moonshot Tools

Moonshot **tool APIs** sub-package. Wraps the Kimi open-platform helper endpoints that sit beside chat completions: web search (Basic / Pro), page fetch, model listing, token estimation and account balance.

- Web search Basic: <https://platform.kimi.com/docs/api/tools-search> — `/v1/tools/search`
- Web search Pro: <https://platform.kimi.com/docs/api/tools-search-pro> — `/v1/tools/search_pro`
- Page fetch: <https://platform.kimi.com/docs/api/tools-fetch> — `/v1/tools/fetch`
- List models: <https://platform.kimi.com/docs/api/list-models> — `/v1/models`
- Estimate token count: <https://platform.kimi.com/docs/api/estimate> — `/v1/tokenizers/estimate-token-count`
- Balance: <https://platform.kimi.com/docs/api/balance> — `/v1/users/me/balance`
- Base URL: `https://api.moonshot.cn/v1`
- Auth: `Authorization: Bearer {api-key}`

> Billing: Basic / Pro search is charged once per request that returns a non-empty `search_results`; fetch is charged once when `markdown` is non-blank. Failed or empty responses are not billed. Search and fetch responses also carry `X-Msh-Track-Id` / `X-Msh-Chat-Id` headers for troubleshooting.

## Files

| File | Description |
| --- | --- |
| `MoonshotSearchRequest.java` | Shared request DTO for Basic / Pro (`text_query` / `timeout_seconds` / `limit` / `include_content` / `sites` / `time_window`) with range constants |
| `MoonshotSearchResponse.java` | Search response DTO (`search_results[]` with `chunks[]` for Pro) |
| `MoonshotFetchRequest.java` | Fetch request / response DTOs (`url` / `markdown` / `title`) |
| `MoonshotModelListResponse.java` | Model list DTO (`id` / `context_length` / `supports_image_in` / `supports_video_in` / `supports_reasoning`) |
| `MoonshotEstimateTokenRequest.java` | Token estimation request / response DTOs (`data.total_tokens`) |
| `MoonshotBalanceResponse.java` | Balance DTO (`available_balance` / `voucher_balance` / `cash_balance`, in CNY) |
| `MoonshotToolsService.java` | Core service: validation + HTTP calls |
| `MoonshotToolsRestController.java` | REST endpoints under `/moonshot/tools`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

```properties
# API key (required, shared with other moonshot features). When blank the service reports itself as unavailable
spring.ai.moonshot.api-key=xxx
# Base URL (optional), defaults to https://api.moonshot.cn/v1/
# spring.ai.moonshot.base-url=https://api.moonshot.cn
# Debug endpoints switch
bytedesk.debug=true
```

## Endpoints

| Local endpoint | Upstream | Description |
| --- | --- | --- |
| `POST /moonshot/tools/search` | `POST /v1/tools/search` | Web search Basic |
| `POST /moonshot/tools/search-pro` | `POST /v1/tools/search_pro` | Web search Pro (site + time-window constraints, returns `chunks`) |
| `POST /moonshot/tools/fetch` | `POST /v1/tools/fetch` | Fetch page as Markdown (http / https only) |
| `GET /moonshot/tools/models` | `GET /v1/models` | List models |
| `POST /moonshot/tools/estimate-token-count` | `POST /v1/tokenizers/estimate-token-count` | Estimate token count |
| `GET /moonshot/tools/balance` | `GET /v1/users/me/balance` | Account balance |

### Search Basic

```bash
curl -X POST http://127.0.0.1:9003/moonshot/tools/search \
  -H "Content-Type: application/json" \
  -d '{"text_query":"Kimi K2 模型 发布","limit":5,"timeout_seconds":10,"include_content":true}'
```

| Parameter | Type | Required | Range / default |
| --- | --- | --- | --- |
| `text_query` | string | yes | non-blank |
| `timeout_seconds` | integer | no | `1–60`; omitted = no separate timeout |
| `limit` | integer | no | `1–20`, default `5` |
| `include_content` | boolean | no | default `false`; `true` fills `search_results[].text` |

### Search Pro

```bash
curl -X POST http://127.0.0.1:9003/moonshot/tools/search-pro \
  -H "Content-Type: application/json" \
  -d '{"text_query":"Kimi K2 模型 发布","limit":5,"sites":["moonshot.cn","kimi.com"],"time_window":{"start":"2026-01","end":"2026-09"}}'
```

| Parameter | Type | Required | Range / default |
| --- | --- | --- | --- |
| `text_query` | string | yes | non-blank |
| `timeout_seconds` | integer | no | `1–60` |
| `limit` | integer | no | `1–20`, default `5` |
| `sites` | string[] | no | at most `5`, OR-combined; each non-blank, no whitespace / parentheses |
| `time_window` | object | no | `{ start, end }`, each `YYYY` / `YYYY-MM` / `YYYY-MM-DD`; normalized to the first day of the period, `start` must not be after `end` (enforced server-side) |

`include_content` is not supported on Pro; `sites` / `time_window` are not supported on Basic. The service strips the not-applicable fields before forwarding so a shared request DTO does not trigger an upstream `400`.

### Fetch

```bash
curl -X POST http://127.0.0.1:9003/moonshot/tools/fetch \
  -H "Content-Type: application/json" \
  -d '{"url":"https://platform.kimi.com/docs/api/overview"}'
```

Returns `{ "url", "markdown", "title" }`. Only `http` / `https` URLs are accepted; `ftp://` etc. are rejected locally with `code=400`.

### List models / Estimate tokens / Balance

```bash
curl http://127.0.0.1:9003/moonshot/tools/models
curl -X POST http://127.0.0.1:9003/moonshot/tools/estimate-token-count \
  -H "Content-Type: application/json" \
  -d '{"model":"kimi-k3.1-pro","messages":[{"role":"user","content":"你好，1+1等于多少？"}]}'
curl http://127.0.0.1:9003/moonshot/tools/balance
```

| Status | Description |
| --- | --- |
| `code=200` | Success |
| `code=400` | Parameter violates the official constraints (blank `text_query` / `url`, `limit` out of `1–20`, `timeout_seconds` out of `1–60`, more than 5 `sites`, bad `time_window` format, non-http URL, empty `messages` …) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Kimi call failed |

## Using in code

```java
@Autowired
private MoonshotToolsService toolsService;

// Basic search
MoonshotSearchResponse basic = toolsService.search("Kimi K2 模型 发布");

// Pro search with site + time-window constraints
MoonshotSearchResponse pro = toolsService.searchPro("Kimi K2 模型 发布",
        List.of("moonshot.cn", "kimi.com"),
        new MoonshotSearchRequest.TimeWindow("2026-01", "2026-09"));

// Fetch a page as Markdown
MoonshotFetchRequest.FetchResponse page = toolsService.fetch("https://platform.kimi.com/docs/api/overview");

// Models / tokens / balance
MoonshotModelListResponse models = toolsService.listModels();
int tokens = toolsService.estimateTokenCount("kimi-k3.1-pro",
        List.of(Map.of("role", "user", "content", "你好")));
MoonshotBalanceResponse balance = toolsService.balance();

// Unavailable (no API key) → false
boolean available = toolsService.isAvailable();
```

## Implementation notes

- **Base URL**: uses `spring.ai.moonshot.base-url` normalized by `MoonshotUrlUtils` to `https://api.moonshot.cn/v1/`.
- **Response parsing**: bodies are fetched as `String` and deserialized with the Jackson 2 `ObjectMapper`, bypassing the Spring 7 Jackson 3 `HttpMessageConverter` incompatibility (same approach as the other provider sub-packages).
- **Error propagation**: parameter errors throw `IllegalArgumentException`; missing key throws `IllegalStateException`; Kimi failures throw `RestClientException`. The controller maps all of them to `JsonResult` error responses.
