# Volcengine Ark Tool Calling

Volcengine Ark **tool calling** sub-package. It wraps the Responses API `tools[]` field and supports six kinds of tools, freely mixable in one request:

| Tool | `type` | Required fields | Beta header (auto-added) |
| --- | --- | --- | --- |
| Function calling | `function` | `name` | — |
| Web search (Doubao Custom / content plugin) | `web_search` | — | — |
| Image process | `image_process` | — | `ark-beta-image-process: true` |
| Knowledge search (private KB) | `knowledge_search` | `knowledgeResourceId` | `ark-beta-knowledge-search: true` |
| Remote MCP | `mcp` | `serverLabel`, `serverUrl` | `ark-beta-mcp: true` |
| Doubao assistant | `doubao_app` | — | `ark-beta-doubao-app: true` |

- Overview: <https://console.volcengine.com/ark/region:cn-beijing/docs/tools-overview>
- Web search: <https://console.volcengine.com/ark/region:cn-beijing/docs/web-search>
- Image process: <https://console.volcengine.com/ark/region:cn-beijing/docs/image-process>
- Knowledge search: <https://console.volcengine.com/ark/region:cn-beijing/docs/knowledge-search>
- MCP: <https://console.volcengine.com/ark/region:cn-beijing/docs/mcp-remote-mcp>

## Files

| File | Description |
| --- | --- |
| `ArkToolDefinition.java` | One `tools[]` entry: `type` plus the fields for that type (function / web_search / image_process / knowledge_search / mcp / doubao_app), with static factories |
| `ArkToolRequest.java` | Request: Responses API fields (`input` / `inputItems` / `instructions` / `previousResponseId` / `thinkingType` / `effort` …) + `tools[]`, `toolChoice`, `maxToolCalls` |
| `ArkToolService.java` | Maps each definition to an SDK `Tool`, computes the beta headers, delegates to `ArkResponseService`; MCP approval round 2 |
| `ArkToolController.java` | Debug endpoints under `/volcengine/tools/*`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

Reuses the volcengine root-package configuration; no new properties are required.

## Request parameters

### Top level

| Parameter | Type | Description |
| --- | --- | --- |
| `input` | string | Plain text input |
| `input_items` | array | Structured input (messages with `input_image` etc., `function_call_output`, `mcp_approval_response`) |
| `instructions` | string | System instructions |
| `previous_response_id` | string | Previous Response id (multi-turn / tool output / MCP approval) |
| `thinking_type` | string | `enabled` / `disabled` / `auto` |
| `effort` | string | `none` / `minimal` / `low` / `medium` / `high` / `xhigh` / `max` |
| `tools` | array | Tool definitions (see below), mixable |
| `tool_choice` | string / object | `auto` / `none` / `required` or `{"type":"function","name":"..."}` |
| `max_tool_calls` | int | Max tool-call rounds per response, `1`–`10`, default `3` |
| `stream` | bool | Streaming |

### Tool definitions

**`function`** — `name` (required), `description`, `parameters` (JSON Schema).

**`web_search`** —
- `sources`: Doubao Custom edition is fixed to `["doubao"]` and cannot be combined; content plugin defaults to `search_engine` and accepts `douyin` / `moji` / `toutiao`. When `sources=["doubao"]`, the fields below are ignored.
- `limit`: max results per search round, `1`–`50`, default `10`.
- `max_keyword`: cap on rewritten search keywords.
- `user_location`: `{"type":"approximate","country","region","city"}`.
- `filters`: `allowed_domains` / `blocked_domains` / `auth_info_level`.

**`image_process`** — `point` / `grounding` / `zoom` / `rotate`, each `{"type":"enabled"|"disabled"}`. Requires an `input_image` in the input.

**`knowledge_search`** — `knowledge_resource_id` (required, flagship KB only), `knowledge_limit`, `ranking_options` (e.g. `{"get_attachment_link":true}`), `doc_filter`, `dense_weight`, `knowledge_max_keyword`. The doc recommends `thinking_type=disabled` and `max_tool_calls=1`.

**`mcp`** — `server_label` / `server_url` (required, Streamable HTTP only), `require_approval` (`always` / `never`), `allowed_tools.tool_names[]`, `headers` (e.g. `{"Authorization":"Bearer <token>"}`), `server_description`.

**`doubao_app`** — `feature.{chat|deep_chat|ai_search|reasoning_search}` each `{"type":"enabled","role_description":"..."}`, plus `doubao_app_user_location`.

All constraints are enforced by `ArkToolService`; violations raise `IllegalArgumentException` → `code=400`.

## Response

`ArkResponseResult` (from the Responses API) with three relevant fields:

```json
{
  "id": "resp_...",
  "text": "Today's AI news: ...",
  "function_calls": [ { "call_id": "call_abc", "name": "get_weather", "arguments": "{\"location\":\"北京\"}" } ],
  "output_items": [
    { "type": "web_search_call", "id": "ws_1", "status": "completed", "data": { "action": { "type": "search", "query": "AI news" } } },
    { "type": "mcp_approval_request", "id": "mapr_abc", "data": { "name": "...", "server_label": "...", "arguments": "..." } }
  ],
  "usage": { "input_tokens": 10, "output_tokens": 5, "total_tokens": 15 }
}
```

- `function_calls`: custom functions you must execute, then submit via `POST /volcengine/responses/tools/output`.
- `output_items`: records of built-in tool calls (`web_search_call`, `knowledge_search_call`, `image_process_call`, `mcp_call`, `mcp_approval_request`, `doubao_app_call` …). `data` is the raw item JSON. For `mcp_approval_request`, `id` is the **approval id** used in round 2.

## Endpoints

| Endpoint | Description |
| --- | --- |
| `POST /volcengine/tools` | Any mix of tools |
| `POST /volcengine/tools/stream` | Streaming (SSE events `text` / `reasoning` / `done` / `error`) |
| `POST /volcengine/tools/web-search` | Web search (`sources`, `limit`, `maxKeyword`, `maxToolCalls`) |
| `POST /volcengine/tools/image-process` | Image process (`prompt` + `imageUrl`, `point`/`grounding`/`zoom`/`rotate`) |
| `POST /volcengine/tools/knowledge-search` | Knowledge search (`knowledgeResourceId`, `limit`, `rankingOptions`…) |
| `POST /volcengine/tools/mcp` | Remote MCP (`serverLabel`, `serverUrl`, `requireApproval`, `headers`, `allowedTools`) |
| `POST /volcengine/tools/mcp/approve` | MCP approval round 2 (`approvalRequestId`, `approve`, `tools`) |
| `POST /volcengine/tools/doubao-app` | Doubao assistant (`aiSearchRole` / `chatRole` / `deepChatRole` / `reasoningSearchRole`) |

### Examples

```bash
# Web search (Doubao Custom edition)
curl -X POST http://127.0.0.1:9003/volcengine/tools/web-search -H "Content-Type: application/json" \
  -d '{"input":"今天有什么 AI 领域的热点新闻？","sources":["doubao"]}'

# Image process (zoom only)
curl -X POST http://127.0.0.1:9003/volcengine/tools/image-process -H "Content-Type: application/json" \
  -d '{"prompt":"前方路牌写了什么？","imageUrl":"https://x/a.jpg","zoom":"enabled"}'

# Knowledge search
curl -X POST http://127.0.0.1:9003/volcengine/tools/knowledge-search -H "Content-Type: application/json" \
  -d '{"input":"如何选择该航班不同价格的机票？","knowledgeResourceId":"kr-xxx","limit":2,"rankingOptions":{"get_attachment_link":true}}'

# Remote MCP, approval required -> returns output_items[].type = mcp_approval_request
curl -X POST http://127.0.0.1:9003/volcengine/tools/mcp -H "Content-Type: application/json" \
  -d '{"input":"分析今日直播间竞价推广数据","serverLabel":"qianchuan-mcp","serverUrl":"https://mcp.qianchuan.com/mcp","requireApproval":"always"}'

# MCP approval round 2
curl -X POST http://127.0.0.1:9003/volcengine/tools/mcp/approve -H "Content-Type: application/json" \
  -d '{"previousResponseId":"resp_xxx","approvalRequestId":"mapr_xxx","approve":true,
       "tools":[{"type":"mcp","serverLabel":"qianchuan-mcp","serverUrl":"https://mcp.qianchuan.com/mcp","requireApproval":"always"}]}'
```

| Code | Meaning |
| --- | --- |
| `code=200` | Success |
| `code=400` | Constraint violation (no `tools`, `doubao` mixed with other sources, `limit` out of 1–50, missing `knowledge_resource_id` / `server_label` / `server_url`, bad `require_approval`, unsupported `type`) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Ark call failed |

## Usage in code

```java
@Autowired
private ArkToolService toolService;

// Web search
ArkResponseResult r = toolService.webSearch("今天有什么热点新闻？");

// Mixed: web search + a custom function
r = toolService.execute(ArkToolRequest.builder()
        .input("北京天气如何？")
        .tools(List.of(ArkToolDefinition.webSearch(),
                       ArkToolDefinition.function("get_weather", "desc", Map.of("type", "object"))))
        .maxToolCalls(2L)
        .build());

// Execute the custom function the model asked for, then submit
if (r.hasFunctionCalls()) {
    var call = r.getFunctionCalls().get(0);
    String out = myWeatherApi(call.getArguments());
    r = toolService.submitFunctionOutput(r.getId(), call.getCallId(), out);
}

// Remote MCP with approval
r = toolService.mcp("分析数据", "qianchuan-mcp", "https://mcp.qianchuan.com/mcp");
var approval = r.getOutputItems().stream().filter(i -> "mcp_approval_request".equals(i.getType())).findFirst().orElseThrow();
r = toolService.approveMcp(r.getId(), approval.getId(), true, null, List.of(ArkToolDefinition.builder()
        .type("mcp").serverLabel("qianchuan-mcp").serverUrl("https://mcp.qianchuan.com/mcp").requireApproval("always").build()));

// Streaming
toolService.executeStream(request, new ArkResponseService.StreamListener() {
    public void onText(String delta) { /* ... */ }
    public void onComplete(ArkResponseResult result) { /* ... */ }
});
```

## Implementation notes

- **Layered on `response/`**: `ArkToolService` builds SDK `Tool` objects, hands them to `ArkResponseService` via `ArkResponseRequest.sdkTools` (in-process only, `@JsonIgnore`), and passes beta headers through the new `create(request, headers)` / `createStream(request, listener, headers)` overloads. Nothing about the plain Responses API changes.
- **Beta headers are computed per tool**: `image_process` → `ark-beta-image-process`, `knowledge_search` → `ark-beta-knowledge-search`, `mcp` → `ark-beta-mcp`, `doubao_app` → `ark-beta-doubao-app`. They are sent as a Retrofit `@HeaderMap` on `/api/v3/responses`.
- **`allowed_tools` wire-shape fix**: the SDK's `McpAllowedTools.ofList(...)` serializes as a bare array, but the docs require `{"tool_names":[...]}`. The service uses `ofMcpAllowedToolsFilter(...)` to get the documented shape. `require_approval` serializes as a plain `"always"` / `"never"`, matching the docs.
- **MCP approval round 2**: `InputItem.ofMcpApprovalResponse(approvalId, approve, reason)` → SDK `ItemFunctionMcpApprovalResponse` → wire `{"type":"mcp_approval_response","approval_request_id":...,"approve":true}`.
- **Built-in tool outputs**: `ArkResponseResult.outputItems` now carries every non-message/non-reasoning output item (`type`, `id`, `status`, raw `data`), so callers can read search actions, MCP outputs and approval requests without touching SDK classes.
- **Error propagation**: invalid parameters raise `IllegalArgumentException`; a missing API key raises `IllegalStateException`; upstream failures raise `ArkHttpException`. The controller converts all of them into `JsonResult` error responses.
