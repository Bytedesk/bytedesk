# Moonshot (Kimi)

Provider package for the Kimi open platform (`https://api.moonshot.cn`). Kimi is compatible with three API formats — OpenAI Chat Completions, OpenAI Responses and Anthropic Messages — so the chat path reuses Spring AI's `MoonshotChatModel` while every other capability calls the REST API directly with `RestClient`.

- API overview: <https://platform.kimi.com/docs/api/overview>
- Chat Completions: <https://platform.kimi.com/docs/api/chat>
- Auth: `Authorization: Bearer {api-key}` for every request

## Packages

| Package | Base path | Notes |
| --- | --- | --- |
| `api/` | — | Spring AI adapters (`MoonshotApi` / `MoonshotChatModel` / `MoonshotChatOptions`); bean names `moonshotApi` / `moonshotChatModel` / `moonshotChatClient` |
| root | `/moonshot/chat/*` | Debug chat endpoints (sync / stream / SSE / custom); `sync` and `custom` require `bytedesk.debug=true` |
| `response/` | `/moonshot/response` | **Responses API**: create as JSON or SSE; function / custom / namespace / `web_search` tools, reasoning, JSON Schema output, context cache |
| `tools/` | `/moonshot/tools/*` | Web search Basic / Pro, page fetch, list models, estimate token count, balance |
| `files/` | `/moonshot/file/*` | OpenAI-compatible `/v1/files`: upload / list / retrieve / content / delete |
| `batch/` | `/moonshot/batch/*` | OpenAI-compatible `/v1/batches`: create / list / retrieve / cancel |
| `hostedagent/` | `/moonshot/hosted-agent/*` | **Kimi Hosted Agents** (`kimi-api-version` beta): agents, environments, sessions, SSE event stream, artifacts, session files |

Controller endpoints in `response/`, `tools/`, `files/`, `batch/` and `hostedagent/` are only available when `bytedesk.debug=true`. `hostedagent/` additionally needs `spring.ai.moonshot.hosted-agent.enabled=true` to be instantiated at all.

## Base URL

All REST sub-packages share `spring.ai.moonshot.base-url` and normalize it through `MoonshotUrlUtils`, which appends `/v1` and a trailing slash:

| Input | Normalized |
| --- | --- |
| *(blank)* | `https://api.moonshot.cn/v1/` |
| `https://api.moonshot.cn` | `https://api.moonshot.cn/v1/` |
| `https://api.moonshot.cn/v1` | `https://api.moonshot.cn/v1/` |
| `https://api.moonshot.cn/v1/` | `https://api.moonshot.cn/v1/` |

`hostedagent/` uses its own `spring.ai.moonshot.hosted-agent.base-url` (same default) and its own `api-key`, falling back to `spring.ai.moonshot.api-key` when blank.

## Configuration

```properties
# Shared API key (required for every REST sub-package)
spring.ai.moonshot.api-key=xxx
# Shared base URL (optional), defaults to https://api.moonshot.cn/v1/
# spring.ai.moonshot.base-url=https://api.moonshot.cn

# Spring AI chat adapter (independent of the REST sub-packages)
spring.ai.moonshot.chat.enabled=true
spring.ai.moonshot.chat.options.model=kimi-k2.6

# Hosted Agents (optional)
spring.ai.moonshot.hosted-agent.enabled=true
# spring.ai.moonshot.hosted-agent.api-key=
spring.ai.moonshot.hosted-agent.api-version=2026-09-01-beta

# Debug endpoints switch
bytedesk.debug=true
```

## Endpoint summary

| Local endpoint | Upstream | Package |
| --- | --- | --- |
| `GET /moonshot/chat/sync` · `/stream` · `/sse` · `/custom` | `/v1/chat/completions` | root |
| `POST /moonshot/response` | `POST /v1/responses` | response |
| `POST /moonshot/tools/search` | `POST /v1/tools/search` | tools |
| `POST /moonshot/tools/search-pro` | `POST /v1/tools/search_pro` | tools |
| `POST /moonshot/tools/fetch` | `POST /v1/tools/fetch` | tools |
| `GET /moonshot/tools/models` | `GET /v1/models` | tools |
| `POST /moonshot/tools/estimate-token-count` | `POST /v1/tokenizers/estimate-token-count` | tools |
| `GET /moonshot/tools/balance` | `GET /v1/users/me/balance` | tools |
| `POST /moonshot/file` · `GET /moonshot/file` · `GET /moonshot/file/{id}` · `GET /moonshot/file/{id}/content` · `DELETE /moonshot/file/{id}` | `/v1/files…` | files |
| `POST /moonshot/batch` · `GET /moonshot/batch` · `GET /moonshot/batch/{id}` · `POST /moonshot/batch/{id}/cancel` | `/v1/batches…` | batch |
| `/moonshot/hosted-agent/agents…` · `/environments…` · `/sessions…` · `/artifacts…` | `/v1/agents…` · `/v1/environments…` · `/v1/sessions…` · `/v1/artifacts…` | hostedagent |

See each sub-package's `readme.md` for request / response shapes, constraints and code samples.

## Implementation notes

- **REST over SDK**: the REST sub-packages use `RestClient` directly, following the same layout as `provider/zhipuai` (`XxxUrlUtils` → DTOs → `XxxService` → `XxxRestController` → `package-info` + `readme`). Bodies are fetched as `String` and deserialized with the Jackson 2 `ObjectMapper`, bypassing the Spring 7 Jackson 3 `HttpMessageConverter` incompatibility.
- **Streaming**: `response/` and `hostedagent/` read SSE on Java 21 virtual threads, ignore `:` keep-alive frames, close the upstream connection as soon as a terminal event arrives (Responses) or when the caller closes the handle, and bridge to Spring `SseEmitter` for browser consumption.
- **Validation before forwarding**: each service mirrors the official constraints locally (ranges, enums, required fields, at most one `web_search` tool, `completion_window` 12h–7d, `.jsonl` for batch files …) and throws `IllegalArgumentException`, which the controllers map to `JsonResult` `code=400`.
