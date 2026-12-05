# Zhipuai Response

Zhipuai **Response API** sub-package. Implements the standalone Responses protocol (separate from Chat Completions): create a model response (synchronous JSON or SSE streaming), retrieve a stored response, page through its input items, and delete it. Supports text / image / file input, function / namespace / custom / server-side `web_search` tools, reasoning effort, and server-side multi-turn via `store` + `previous_response_id`.

- API reference: <https://docs.bigmodel.cn/api-reference/response/创建-response> · <https://docs.bigmodel.cn/api-reference/response/查询-response> · <https://docs.bigmodel.cn/api-reference/response/查询输入项列表> · <https://docs.bigmodel.cn/api-reference/response/删除-response>
- User guide: <https://docs.bigmodel.cn/cn/guide/develop/responses/introduction>
- Base URL: `https://open.bigmodel.cn/api/v1` (NOT the `/api/paas/v4` used by chat / tool APIs)
- Auth: `Authorization: Bearer {api-key}`

> z-ai-sdk (0.3.5) does not wrap the Response API, so this package calls the open-platform HTTP API directly via `RestClient`. Differences from OpenAI Responses: default `store=false`, the stream does **not** send `data: [DONE]`, and there is no cancel endpoint.

## Files

| File | Description |
| --- | --- |
| `ZhipuaiResponseCreateRequest.java` | Request DTO covering every official parameter; `input` accepts a `String` or a list of input items, with builder helpers (`userMessage` / `inputImage` / `functionTool` / `webSearchTool` …) and enum constants |
| `ZhipuaiResponse.java` | Response DTO (`output[]` / `usage` / `status` / `error` …) with `getOutputText()` and `getFunctionCalls()` helpers |
| `ZhipuaiResponseInputItemList.java` | Input-items page DTO (`data[]` kept as raw maps, `first_id` / `last_id` / `has_more`) |
| `ZhipuaiResponseDeleted.java` | Delete confirmation DTO (`id` / `object` / `deleted`) |
| `ZhipuaiResponseStreamEvent.java` | Aggregated SSE event DTO with `type` constants, `isTerminal()` / `isDelta()` helpers |
| `ZhipuaiResponseUrlUtils.java` | Normalizes the `/api/v1` base URL (and rewrites a mistaken `/api/paas/v4`) |
| `ZhipuaiResponseService.java` | Core service: validation + HTTP calls + SSE streaming (`EventStream`, `SseEmitter` bridge, server-side aggregation) |
| `ZhipuaiResponseRestController.java` | REST endpoints under `/zhipuai/response`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

```properties
# API key (required, shared with other zhipuai features). When blank the service reports itself as unavailable
spring.ai.zhipuai.api-key=xxx
# Response API base URL (optional), defaults to https://open.bigmodel.cn/api/v1/
# A mistaken chat-completions URL (…/api/paas/v4) is rewritten to …/api/v1 automatically
# spring.ai.zhipuai.response.base-url=https://open.bigmodel.cn/api/v1
# Debug endpoints switch
bytedesk.debug=true
```

## Request parameters

| Parameter | Type | Required | Description |
| --- | --- | --- | --- |
| `model` | string | yes | Model code, e.g. `glm-5.3` |
| `input` | string / array | yes | User text, or a list of input items (`message` / `function_call` / `function_call_output` / `reasoning`) |
| `instructions` | string | no | System instructions |
| `stream` | boolean | no | SSE streaming, default `false`. No `data: [DONE]` is sent at the end |
| `temperature` | float | no | `[0.0, 1.0]`. Do not adjust together with `top_p` |
| `top_p` | float | no | `[0.01, 1.0]`. Do not adjust together with `temperature` |
| `max_output_tokens` | integer | no | Max output tokens incl. reasoning, `1–131072`, default `65536` |
| `stop` | string[] | no | Stop generating when any of these strings is hit |
| `tools` | array | no | `function` / `namespace` / `custom` / `web_search` |
| `tool_choice` | string | no | `none` (never call tools) / `auto` (model decides) |
| `reasoning.effort` | string | no | `none` / `minimal` / `low` / `medium` / `high` / `xhigh` / `max` (default `max`) |
| `text.format.type` | string | no | `text` (default) / `json_object` |
| `prompt_cache_key` | string | no | Cluster routing key to improve cache hits |
| `previous_response_id` | string | no | Previous `id` for multi-turn; requires `store=true`, valid 7 days |
| `store` | boolean | no | Persist this response, default `false`. Required for retrieve / list / delete / multi-turn |

Constraints are checked by `ZhipuaiResponseService#validate` before calling; violations throw `IllegalArgumentException` and the endpoint returns `code=400`.

## Endpoints

### Create response

`POST http://127.0.0.1:9003/zhipuai/response`

```bash
# Synchronous
curl -X POST http://127.0.0.1:9003/zhipuai/response \
  -H "Content-Type: application/json" \
  -d '{"model":"glm-5.3","input":"用一句话介绍智谱 GLM。","store":true}'

# Streaming (SSE)
curl -N -X POST http://127.0.0.1:9003/zhipuai/response \
  -H "Content-Type: application/json" \
  -d '{"model":"glm-5.3","input":"写一首四句的春天七言诗。","stream":true}'
```

Synchronous returns `JsonResult<ZhipuaiResponse>`:

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "resp_xxx",
    "object": "response",
    "status": "completed",
    "model": "glm-5.3",
    "output": [{ "type": "message", "role": "assistant", "content": [{ "type": "output_text", "text": "…" }] }],
    "usage": { "input_tokens": 12, "output_tokens": 34 }
  }
}
```

With `stream=true` the endpoint produces `text/event-stream`; each `data:` line is the raw Zhipuai event JSON (`response.created` → `response.output_text.delta` … → `response.completed`). Treat `response.completed` / `failed` / `incomplete` / `error` as end-of-stream.

### Retrieve response

`GET http://127.0.0.1:9003/zhipuai/response/{responseId}` → `JsonResult<ZhipuaiResponse>`

### List input items

`GET http://127.0.0.1:9003/zhipuai/response/{responseId}/input-items?order=desc&limit=20&after=xxx`

| Query | Description |
| --- | --- |
| `order` | `desc` (default) / `asc` |
| `limit` | Page size `1–100`, default `20` |
| `after` | Cursor, the `last_id` of the previous page; omit on the first page |

### Delete response

`DELETE http://127.0.0.1:9003/zhipuai/response/{responseId}` → `JsonResult<ZhipuaiResponseDeleted>` (`deleted: true`)

| Status | Description |
| --- | --- |
| `code=200` | Success |
| `code=400` | Parameter violates the official constraints (blank `model` / `input`, `temperature` and `top_p` both set, `previous_response_id` without `store=true`, `limit` out of range …) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Zhipuai call failed |

Retrieve / list / delete require the response to have been created with `store=true`.

## Using in code

```java
@Autowired
private ZhipuaiResponseService responseService;

// Simple text
ZhipuaiResponse response = responseService.create("用一句话介绍智谱 GLM。");
String text = response.getOutputText();

// Full parameters: multi-turn + function tool + reasoning
ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
request.setModel("glm-5.3");
request.setInputItems(List.of(ZhipuaiResponseCreateRequest.userMessage("北京今天天气怎么样？")));
request.setTools(List.of(ZhipuaiResponseCreateRequest.functionTool(
        "get_weather", "获取指定城市的天气",
        Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string")), "required", List.of("city")))));
request.setToolChoice(ZhipuaiResponseCreateRequest.TOOL_CHOICE_AUTO);
request.setReasoning(ZhipuaiResponseCreateRequest.reasoning(ZhipuaiResponseCreateRequest.REASONING_EFFORT_HIGH));
request.setStore(true);
ZhipuaiResponse first = responseService.create(request);

// Execute the tool call and feed the result back using previous_response_id
ZhipuaiResponse.OutputItem call = first.getFunctionCalls().get(0);
ZhipuaiResponseCreateRequest second = new ZhipuaiResponseCreateRequest();
second.setInputItems(List.of(ZhipuaiResponseCreateRequest.functionCallOutput(call.getCallId(), "{\"city\":\"北京\",\"weather\":\"晴\"}")));
second.setPreviousResponseId(first.getId());
second.setStore(true);
ZhipuaiResponse answer = responseService.create(second);

// Streaming: per-event callback on a virtual thread
try (ZhipuaiResponseService.EventStream stream = responseService.createStream(request, event -> {
    if (event.isOutputTextDelta()) {
        System.out.print(event.getDelta());
    }
}, error -> error.printStackTrace())) {
    stream.await();
}

// Streaming: aggregate server-side into a full Response
ZhipuaiResponse aggregated = responseService.createStreaming(request);

// Retrieve / list input items / delete (store=true required)
ZhipuaiResponse stored = responseService.retrieve(first.getId());
ZhipuaiResponseInputItemList page = responseService.listInputItems(first.getId(), "asc", 20, null);
ZhipuaiResponseDeleted deleted = responseService.delete(first.getId());

// Unavailable (no API key) → false, useful for degradation
boolean available = responseService.isAvailable();
```

## Implementation notes

- **Base URL**: uses `spring.ai.zhipuai.response.base-url` normalized by `ZhipuaiResponseUrlUtils` to `https://open.bigmodel.cn/api/v1/`; the root `ZhipuaiUrlUtils` cannot be reused because it forces the `/v4/` chat-completions segment.
- **Streaming**: `stream=true` runs on a Java 21 virtual thread, parses SSE `data:` lines (ignoring `: ping` comments), and closes the upstream connection as soon as a terminal event arrives. `createStreamToEmitter` bridges to a Spring `SseEmitter` for browser consumption; `createStreaming` aggregates into a single `ZhipuaiResponse` from the terminal event.
- **Response parsing**: bodies are fetched as `String` and deserialized with the Jackson 2 `ObjectMapper`, bypassing the Spring 7 Jackson 3 `HttpMessageConverter` incompatibility (same approach as the `managedagent` / `rerank` / `websearch` sub-packages). `output[].content` may be a single object or an array; Jackson's `ACCEPT_SINGLE_VALUE_AS_ARRAY` handles both.
- **Error propagation**: parameter errors throw `IllegalArgumentException`; missing key throws `IllegalStateException`; Zhipuai failures throw `RestClientException` (or an `IllegalStateException` carrying the HTTP status for streams). The controller maps all of them to `JsonResult` error responses.
