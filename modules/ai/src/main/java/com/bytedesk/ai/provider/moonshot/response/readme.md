# Moonshot Response

Moonshot **Responses API** sub-package. Implements the OpenAI Responses-compatible protocol of the Kimi open platform: create a model response as synchronous JSON or as an SSE stream, with text / image input, function / custom (`apply_patch`) / namespace / server-side `web_search` tools, reasoning effort, JSON Schema structured output, and context-cache controls.

- API reference: <https://platform.kimi.com/docs/api/responses>
- Overview: <https://platform.kimi.com/docs/api/overview>
- Base URL: `https://api.moonshot.cn/v1` (shared with chat / files / batch / tools)
- Auth: `Authorization: Bearer {api-key}`

> Differences from OpenAI / Zhipuai Responses: Kimi only exposes `POST /v1/responses` (no retrieve / input-items / delete / cancel), `store` is always `false`, `previous_response_id` is always `null`, so multi-turn is done by the caller appending the previous `output` to the next `input`. `tool_choice` only accepts `auto`. Reasoning events are `response.reasoning_summary_*` (not `reasoning_text`).

## Files

| File | Description |
| --- | --- |
| `MoonshotResponseCreateRequest.java` | Request DTO covering every official parameter; `input` accepts a `String` or a list of input items, with builder helpers (`userMessage` / `inputImage` / `functionTool` / `webSearchTool` / `textFormat` …) and enum constants |
| `MoonshotResponse.java` | Response DTO (`output[]` / `usage` / `status` / `error` …) with `getOutputText()`, `getReasoningText()`, `getFunctionCalls()`, `getCustomToolCalls()`, `getWebSearchCalls()` helpers |
| `MoonshotResponseStreamEvent.java` | Aggregated SSE event DTO with `type` constants, `isTerminal()` / `isDelta()` helpers |
| `MoonshotResponseService.java` | Core service: validation + HTTP call + SSE streaming (`EventStream`, `SseEmitter` bridge, server-side aggregation) |
| `MoonshotResponseRestController.java` | REST endpoint under `/moonshot/response`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

```properties
# API key (required, shared with other moonshot features). When blank the service reports itself as unavailable
spring.ai.moonshot.api-key=xxx
# Base URL (optional), defaults to https://api.moonshot.cn/v1/; a value without /v1 is normalized automatically
# spring.ai.moonshot.base-url=https://api.moonshot.cn
# Debug endpoints switch
bytedesk.debug=true
```

## Request parameters

| Parameter | Type | Required | Description |
| --- | --- | --- | --- |
| `model` | string | yes | Model ID, e.g. `kimi-k3.1-pro` / `kimi-k3.1-pro-highspeed` / `kimi-k3` |
| `input` | string / array | yes | User text, or a list of input items (`message` / `reasoning` / `function_call` / `function_call_output` / `custom_tool_call` / `custom_tool_call_output` / `web_search_call` / `additional_tools`); a missing `type` is treated as `message` |
| `instructions` | string | no | Top-level system instruction |
| `stream` | boolean | no | SSE streaming, default `false` |
| `max_output_tokens` | integer | no | Max generated tokens, default `131072`, max `1048576`; hitting it yields `status=incomplete` |
| `reasoning.effort` | string | no | `low` / `high` / `max` (default `max`) |
| `text.format` | object | no | `json_schema` structured output (`name` / `schema` / `strict`) |
| `tools` | array | no | `function` / `custom` (`apply_patch` only) / `namespace` / `web_search`; at most one `web_search` |
| `tool_choice` | string | no | `auto` only |
| `include` | string[] | no | `web_search_call.action.sources` / `web_search_call.results` |
| `prompt_cache_key` | string | no | Cache routing key for better hit rate |
| `prompt_cache_options` | object | no | `{ "mode": "implicit", "ttl": "5m" | "1h" }`, default `5m` |
| `safety_identifier` | string | no | Stable identifier for policy-violation detection |

Constraints are checked by `MoonshotResponseService#validate` before calling; violations throw `IllegalArgumentException` and the endpoint returns `code=400`.

## Endpoints

### Create response

`POST http://127.0.0.1:9003/moonshot/response`

```bash
# Synchronous
curl -X POST http://127.0.0.1:9003/moonshot/response \
  -H "Content-Type: application/json" \
  -d '{"model":"kimi-k3.1-pro","input":"用一句话解释什么是上下文缓存。"}'

# Streaming (SSE)
curl -N -X POST http://127.0.0.1:9003/moonshot/response \
  -H "Content-Type: application/json" \
  -d '{"model":"kimi-k3.1-pro","input":"写一首四句的春天七言诗。","stream":true}'
```

Synchronous returns `JsonResult<MoonshotResponse>`:

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "resp_68f0c1c2d3e4f5a6b7c8d9e0",
    "object": "response",
    "status": "completed",
    "model": "kimi-k3.1-pro",
    "output": [
      { "type": "reasoning", "id": "rs_1", "summary": [{ "type": "summary_text", "text": "…" }] },
      { "type": "message", "role": "assistant", "status": "completed", "id": "msg_1",
        "content": [{ "type": "output_text", "text": "…" }] }
    ],
    "usage": { "input_tokens": 12, "output_tokens": 34, "total_tokens": 46 }
  }
}
```

With `stream=true` the endpoint produces `text/event-stream`; each frame has `event: <type>` and `data:` is the raw Kimi event JSON (`response.created` → `response.output_text.delta` … → `response.completed`). Treat `response.completed` / `incomplete` / `failed` / `error` as end-of-stream.

| Status | Description |
| --- | --- |
| `code=200` | Success |
| `code=400` | Parameter violates the official constraints (blank `model` / `input`, unknown `tools[].type`, more than one `web_search`, `max_output_tokens` out of range, `text.format` without `schema` …) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Kimi call failed |

## Using in code

```java
@Autowired
private MoonshotResponseService responseService;

// Simple text
MoonshotResponse response = responseService.create("用一句话解释什么是上下文缓存。");
String text = response.getOutputText();

// Full parameters: function tool + reasoning + JSON Schema output + 1h cache
MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
request.setInputItems(List.of(MoonshotResponseCreateRequest.userMessage("北京今天天气怎么样？")));
request.setTools(List.of(MoonshotResponseCreateRequest.functionTool(
        "get_weather", "获取指定城市的天气",
        Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string")), "required", List.of("city")))));
request.setReasoning(MoonshotResponseCreateRequest.reasoning(MoonshotResponseCreateRequest.REASONING_EFFORT_HIGH));
request.setPromptCacheOptions(MoonshotResponseCreateRequest.promptCacheOptions(MoonshotResponseCreateRequest.PROMPT_CACHE_TTL_1H));
MoonshotResponse first = responseService.create(request);

// Execute the tool call and replay the previous output + result (Kimi has no previous_response_id)
MoonshotResponse.OutputItem call = first.getFunctionCalls().get(0);
MoonshotResponseCreateRequest second = new MoonshotResponseCreateRequest();
second.setInputItems(List.of(
        MoonshotResponseCreateRequest.userMessage("北京今天天气怎么样？"),
        MoonshotResponseCreateRequest.functionCall(call.getCallId(), call.getName(), call.getArguments()),
        MoonshotResponseCreateRequest.functionCallOutput(call.getCallId(), "{\"city\":\"北京\",\"weather\":\"晴\"}")));
second.setTools(request.getTools());
MoonshotResponse answer = responseService.create(second);

// Streaming: per-event callback on a virtual thread
try (MoonshotResponseService.EventStream stream = responseService.createStream(request, event -> {
    if (event.isOutputTextDelta()) {
        System.out.print(event.getDelta());
    }
}, error -> error.printStackTrace())) {
    stream.await();
}

// Streaming: aggregate server-side into a full Response
MoonshotResponse aggregated = responseService.createStreaming(request);

// Unavailable (no API key) → false, useful for degradation
boolean available = responseService.isAvailable();
```

## Implementation notes

- **Base URL**: uses `spring.ai.moonshot.base-url` normalized by `MoonshotUrlUtils` to `https://api.moonshot.cn/v1/`.
- **Streaming**: `stream=true` runs on a Java 21 virtual thread, parses SSE `data:` lines (ignoring `:` comment / keep-alive frames), and closes the upstream connection as soon as a terminal event arrives. `createStreamToEmitter` bridges to a Spring `SseEmitter` and forwards the event `type` as the SSE event name; `createStreaming` aggregates into a single `MoonshotResponse` from the terminal event.
- **Response parsing**: bodies are fetched as `String` and deserialized with the Jackson 2 `ObjectMapper`, bypassing the Spring 7 Jackson 3 `HttpMessageConverter` incompatibility (same approach as the `zhipuai` sub-packages). `output[].content` may be a single object or an array; Jackson's `ACCEPT_SINGLE_VALUE_AS_ARRAY` handles both.
- **Error propagation**: parameter errors throw `IllegalArgumentException`; missing key throws `IllegalStateException`; Kimi failures throw `RestClientException` (or an `IllegalStateException` carrying the HTTP status for streams). The controller maps all of them to `JsonResult` error responses.
