# Volcengine Ark Responses API

Volcengine Ark **Responses API** sub-package. The Responses API is Ark's newest interface for LLMs: simpler input/output than the Chat API, native context management via `previous_response_id`, built-in tools, and streaming.

- Migration guide: <https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-migration>
- Text generation / context: <https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-text-generation>
- Deep thinking: <https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-deep-thinking>
- Tool calling: <https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-tool-calling>
- Structured output: <https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-structured-output>
- Context editing: <https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-context-editing>
- Create response: <https://console.volcengine.com/ark/region:cn-beijing/docs/create-model-responses-api>
- Retrieve response: <https://console.volcengine.com/ark/region:cn-beijing/docs/list-model-responses-api>
- List input items: <https://console.volcengine.com/ark/region:cn-beijing/docs/get-response-context-api>
- Delete response: <https://console.volcengine.com/ark/region:cn-beijing/docs/delete-model-responses-api>
- Response lifecycle: <https://console.volcengine.com/ark/region:cn-beijing/docs/response-lifecycle>
- Output item & text: <https://console.volcengine.com/ark/region:cn-beijing/docs/output-and-text>
- Streaming tool events: <https://console.volcengine.com/ark/region:cn-beijing/docs/streaming-responses-tools>
- Transcription & error events: <https://console.volcengine.com/ark/region:cn-beijing/docs/audio-and-errors>
- Endpoint: `POST https://ark.cn-beijing.volces.com/api/v3/responses`, `GET|DELETE /api/v3/responses/{id}`, `GET /api/v3/responses/{id}/input_items`
- Auth: `Authorization: Bearer {api-key}`

> Built on the official SDK (`com.volcengine:ark-runtime`) via the repo's `ArkServiceFactory`. Context-management serialization is corrected with a Jackson mixin because the SDK's oneOf wrapper does not match the documented wire shape (see implementation notes).

## Chat API → Responses API mapping

| Chat API | Responses API |
| --- | --- |
| `messages` | `input` (string, or array of message / `function_call_output` items) |
| `max_completion_tokens` | `max_output_tokens` |
| `response_format` | `text.format` |
| multi-turn via full `messages` history | `previous_response_id` (server-side context; `store=true` by default) |
| `reasoning_content` in `message` | separate `output[]` item `{type:"reasoning", summary:[…]}` |
| tool call in `tool_calls` | separate `output[]` item `{type:"function_call", call_id, name, arguments}` |

## Files

| File | Description |
| --- | --- |
| `ArkResponseRequest.java` | Request DTO: `model`, `input` / `inputItems`, `instructions`, `previousResponseId`, `store`, `maxOutputTokens`, `temperature`, `topP`, `thinking`, `reasoning`, `text` (format), `tools`, `toolChoice`, `contextManagement`, `stream` |
| `ArkResponseResult.java` | Result DTO: `text`, `reasoningSummary`, `encryptedContent`, `functionCalls[]`, `usage` (with `reasoningTokens` / `cachedTokens`), `id`, `status`, `createdAt`, `previousResponseId`, `error`, `incompleteDetails`, `expireAt` |
| `ArkResponseInputItemsResult.java` | Paged input-items DTO: `responseId`, `object`, `data[]` (raw items), `firstId`, `lastId`, `hasMore` |
| `ArkResponseStreamEvent.java` | Stream event summary: `category` (lifecycle / text / reasoning / function_call / transcription / tool / error), `type`, `sequenceNumber`, `itemId`, `outputIndex`, `delta`, `code` / `message` / `param`, `raw` |
| `ArkResponseService.java` | Core service: builds the SDK request for every feature, sync + streaming, retrieve / list input items / delete |
| `ArkResponseController.java` | Debug endpoints under `/volcengine/responses/*`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

Reuses the volcengine root-package configuration; no new properties are required:

```properties
spring.ai.volcengine.api-key=xxx
spring.ai.volcengine.base-url=https://ark.cn-beijing.volces.com
bytedesk.debug=true
```

## Request parameters

| Parameter | Type | Description |
| --- | --- | --- |
| `model` | string | Model or endpoint ID, default `doubao-seed-2-1-pro-260915` (250615+ models support Responses API) |
| `input` | string | Plain text input. Mutually exclusive with `input_items` |
| `input_items` | array | Structured input: `{role, content}` messages (`content` string or `input_text` / `input_image` / `input_video` / `input_file` / `input_audio` parts) or `{type:"function_call_output", call_id, output}` |
| `instructions` | string | System instructions |
| `previous_response_id` | string | Previous Response id for multi-turn / tool-output rounds (also replays reasoning) |
| `store` | bool | Persist the response (default `true`); required to use `previous_response_id` |
| `max_output_tokens` | int | Max output tokens |
| `temperature` / `top_p` | number | Sampling |
| `thinking.type` | string | `enabled` / `disabled` / `auto` — deep thinking switch |
| `reasoning.effort` | string | `none` / `minimal` / `low` / `medium` / `high` / `xhigh` / `max` — thinking length. **When `thinking.type=disabled`, only `minimal` is allowed** |
| `text.format` | object | `{"type":"json_object"}` or `{"type":"json_schema","name","schema","strict"}` (json_schema requires `name` + `schema`) |
| `tools` | array | Function tools `{type:"function", name, description, parameters}` |
| `tool_choice` | string / object | `auto` / `none` / `required` or `{"type":"function","name":"..."}` |
| `context_management.edits` | array | `{type:"clear_thinking", keep:{"type":"thinking_turns","value":N} or "all"}` / `{type:"clear_tool_uses", trigger:{"type":"tool_uses","value":N}, exclude_tools:[], clear_tool_inputs:bool}`. **`clear_thinking` must come before `clear_tool_uses`** |

All constraints above are enforced by `ArkResponseService#validate`; violations raise `IllegalArgumentException` → `code=400`.

## Response

`output[]` may contain three item kinds, all flattened into `ArkResponseResult`:

```json
{
  "id": "resp_021...",
  "model": "doubao-seed-2-1-pro-260915",
  "status": "completed",
  "created_at": 1765450801,
  "previous_response_id": "resp_020...",
  "text": "Hello! How can I assist you today?",
  "reasoning_summary": "Got it, let's see. The user just said \"Hello.\" ...",
  "encrypted_content": "enc-...",
  "function_calls": [
    { "id": "fc_1", "call_id": "call_abc", "name": "get_weather", "arguments": "{\"location\":\"北京\"}" }
  ],
  "usage": { "input_tokens": 35, "output_tokens": 118, "total_tokens": 153, "cached_tokens": 0, "reasoning_tokens": 82 },
  "expire_at": 1765452661
}
```

`reasoning_tokens` is billed even though only the summary is returned.

Lifecycle (`status`): `in_progress` → `completed` | `incomplete` (with `incomplete_details.reason`, e.g. `max_output_tokens`) | `failed` (with `error.code` / `error.message`).

## Endpoints

### Create (full parameters)

`POST http://127.0.0.1:9003/volcengine/responses`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/responses \
  -H "Content-Type: application/json" \
  -d '{"model":"doubao-seed-2-1-pro-260915","input":"推理模型与非推理模型区别。","thinking":{"type":"enabled"},"reasoning":{"effort":"high"}}'
```

### Text generation (convenience) — multi-turn

`POST /volcengine/responses/text`

```bash
# round 1
curl -X POST http://127.0.0.1:9003/volcengine/responses/text -H "Content-Type: application/json" \
  -d '{"input":"Hi，讲个笑话。"}'
# round 2: pass the returned id as previous_response_id
curl -X POST http://127.0.0.1:9003/volcengine/responses/text -H "Content-Type: application/json" \
  -d '{"input":"这个笑话的笑点在哪？","previous_response_id":"resp_xxx"}'
```

### Deep thinking

`POST /volcengine/responses/thinking`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/responses/thinking -H "Content-Type: application/json" \
  -d '{"input":"推理模型与非推理模型区别。","thinking_type":"enabled","effort":"high"}'
```

### Tool calling (two rounds)

`POST /volcengine/responses/tools` → returns `functionCalls[]`; execute the tool, then `POST /volcengine/responses/tools/output`.

```bash
# round 1: model decides to call get_weather
curl -X POST http://127.0.0.1:9003/volcengine/responses/tools -H "Content-Type: application/json" -d '{
  "input":"查询北京今天的天气",
  "tools":[{"name":"get_weather","description":"根据城市名称查询该城市当日天气",
            "parameters":{"type":"object","properties":{"location":{"type":"string"}},"required":["location"]}}]}'
# → data.functionCalls[0] = {callId:"call_abc", name:"get_weather", arguments:"{\"location\":\"北京\"}"}

# round 2: submit the tool result
curl -X POST http://127.0.0.1:9003/volcengine/responses/tools/output -H "Content-Type: application/json" \
  -d '{"previous_response_id":"resp_xxx","callId":"call_abc","output":"{\"city\":\"北京\",\"condition\":\"晴转多云\",\"temperature\":\"18~28℃\"}"}'
```

### Structured output

| Endpoint | Mode |
| --- | --- |
| `POST /volcengine/responses/structured/json-object` | `text.format.type=json_object` (valid JSON only) |
| `POST /volcengine/responses/structured/json-schema` | `text.format.type=json_schema` with `name` / `schema` / `strict` (recommended) |

```bash
curl -X POST http://127.0.0.1:9003/volcengine/responses/structured/json-schema -H "Content-Type: application/json" -d '{
  "input":"return in json format how can I solve 8x + 7 = -23",
  "thinking_type":"disabled",
  "name":"math_reasoning","strict":true,
  "schema":{"type":"object","properties":{"final_answer":{"type":"string"}},"required":["final_answer"]}}'
```

### Context editing (beta)

`POST /volcengine/responses/context-editing`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/responses/context-editing -H "Content-Type: application/json" \
  -d '{"input":"推理模型与非推理模型区别。","thinking_type":"enabled","clear_thinking_turns":3,"clear_tool_uses":5}'
```

### Streaming (SSE)

`POST /volcengine/responses/stream` (any `ArkResponseRequest` body). Events:

| Event | data |
| --- | --- |
| `text` | output_text delta |
| `reasoning` | reasoning summary delta |
| `function_call_arguments` | `{item_id, output_index, delta}` — `response.function_call_arguments.delta` |
| `transcription` | `{delta, transcription_index, start_time, end_time}` — `response.transcription_text.delta` |
| `event` | every raw event as `ArkResponseStreamEvent` JSON; `category` = `lifecycle` (`response.created` / `in_progress` / `completed` / `incomplete` / `failed`, `output_item.*`), `text`, `reasoning`, `function_call`, `transcription`, `tool` (web_search / knowledge_search / image_process / mcp / doubao_app / agent_tool_call), `error` |
| `done` | final `ArkResponseResult` JSON (with usage and `status` / `error` / `incomplete_details`) |
| `error` | error message |

The stream ends on `response.completed`, `response.incomplete` or `response.failed`. A server-side `error` event is surfaced through `StreamListener#onError` as `ArkResponseException` (code / message / param), and the final result carries `status=failed` + `error`. Deep thinking has higher inter-chunk latency; the controller uses a 3-minute SSE timeout.

### Manage responses

| Endpoint | Description |
| --- | --- |
| `GET /volcengine/responses/{responseId}` | Retrieve a stored response (an error code is returned while it is still generating) |
| `GET /volcengine/responses/{responseId}/input_items` | Paged input items of a response, including items linked through `previous_response_id`. Query: `after` / `before` (cursors), `limit` [1,100] (default 20), `order` `asc`\|`desc` (default desc), `include` (`message.input_image.image_url`). Returns `{object:"list", data[], first_id, last_id, has_more}` |
| `DELETE /volcengine/responses/{responseId}` | Delete a response — used for **context window truncation** (later `previous_response_id` chains no longer include it) |

| Code | Meaning |
| --- | --- |
| `code=200` | Success |
| `code=400` | Constraint violation (no input, `thinking.type=disabled` with `effort≠minimal`, json_schema without name/schema, edits in wrong order, invalid `tool_choice`) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Ark call failed (message includes the Ark error) |

## Usage in code

```java
@Autowired
private ArkResponseService responseService;

// Text
ArkResponseResult r = responseService.create("hello");

// Multi-turn
ArkResponseResult first = responseService.create("Hi，讲个笑话。");
ArkResponseResult second = responseService.create(ArkResponseRequest.builder()
        .input("这个笑话的笑点在哪？").previousResponseId(first.getId()).build());

// Deep thinking
r = responseService.create(ArkResponseRequest.builder().input("复杂问题")
        .thinking(ArkResponseRequest.Thinking.enabled())
        .reasoning(ArkResponseRequest.Reasoning.builder().effort("high").build()).build());

// Tool calling, two rounds
r = responseService.create(ArkResponseRequest.builder().input("查询北京今天的天气").store(true)
        .tools(List.of(FunctionToolDef.of("get_weather", "desc", Map.of("type","object")))).build());
if (r.hasFunctionCalls()) {
    var call = r.getFunctionCalls().get(0);
    String output = myWeatherApi(call.getArguments());
    r = responseService.submitToolOutput(r.getId(), call.getCallId(), output);
}

// Structured output
r = responseService.create(ArkResponseRequest.builder().input("solve 8x+7=-23")
        .text(ArkResponseRequest.TextFormatWrapper.jsonSchema("math", schemaMap, true)).build());

// Context editing
r = responseService.create(ArkResponseRequest.builder().input("...").thinking(ArkResponseRequest.Thinking.enabled())
        .contextManagement(ArkResponseRequest.ContextManagement.builder()
                .edits(List.of(ContextEdit.clearThinking(3), ContextEdit.clearToolUses(5))).build()).build());

// Streaming
responseService.createStream(ArkResponseRequest.builder().input("hello").build(), new ArkResponseService.StreamListener() {
    public void onText(String delta) { /* forward to client */ }
    public void onReasoning(String delta) { /* reasoning summary */ }
    public void onFunctionCallArguments(String itemId, Long outputIndex, String delta) { /* tool-call argument deltas */ }
    public void onTranscription(String delta, Long index, Long startMs, Long endMs) { /* audio transcription */ }
    public void onEvent(ArkResponseStreamEvent event) { /* every event: category / type / raw — pass lifecycle & tool events through */ }
    public void onComplete(ArkResponseResult result) { /* final, with status / usage */ }
    public void onError(Throwable error) { /* ArkHttpException or ArkResponseException */ }
});

// Input items of a response (paged)
ArkResponseInputItemsResult page = responseService.listInputItems(first.getId(), null, null, 20, "asc", null);

// Window truncation
responseService.delete(second.getId());

// false when no API key is configured
boolean available = responseService.isAvailable();
```

## Implementation notes

- **SDK types, not hand-rolled JSON**: the request is a SDK `ResponsesRequest`, serialized by the Retrofit Jackson converter. Verified wire shapes: `"input":"hello"` for string input; `input[]` as `{type:"message", role, content}` / `{type:"function_call_output", call_id, output}`; `thinking` / `reasoning` / `text.format` / `tools` all snake_case.
- **`tool_choice`**: string options serialize as plain `"auto"` / `"none"` / `"required"` (OpenAI wire shape), object as `{"type":"function","name":"..."}`.
- **`context_management` serialization fix**: the SDK's `ClearThinkingKeep` is a oneOf wrapper that emits `{"thinking_turn_params":{…}}` / `{"all":"all"}`, but the official docs require `{"type":"thinking_turns","value":N}` / `"all"`; and `ClearToolUses.clearToolInputs` is annotated `ALWAYS`, emitting `null`. `ArkServiceFactory#responsesObjectMapper()` registers a mixin (custom serializer for `ClearThinkingKeep`, a null-suppressing property writer for `clear_tool_inputs`) so the wire shape matches the docs. This mapper is used **only** by `ArkResponseService`.
- **Streaming**: reuses `ArkServiceFactory#stream(call, ResponseStreamEvent.class)`; `ResponseStreamEvent` is polymorphic (`@JsonTypeInfo(use=NAME)`), handled natively. `StreamAggregator` dispatches every event: text / reasoning / function-call-argument / transcription deltas go to the typed callbacks, and every event is also summarised into `ArkResponseStreamEvent` (common fields are read from the raw snake_case JSON so all 60+ event types work without per-class `instanceof`). `createStream` blocks until the stream ends and returns the final result from `response.completed` / `response.incomplete` / `response.failed`, falling back to accumulated deltas if none of them arrives.
- **Input items**: `GET /responses/{id}/input_items` is mapped via `ArkApi#listResponseInputItems`; `data[]` keeps the raw snake_case JSON of each item because it has exactly the shape of the original `input`, so callers dispatch on `type` themselves.
- **`ArkSseCallback` `[DONE]`**: handled before parsing, never emitted.
- **Error propagation**: invalid parameters raise `IllegalArgumentException`; a missing API key raises `IllegalStateException`; upstream failures raise `ArkHttpException` (`statusCode` / `requestId`). The controller converts all of them into `JsonResult` error responses.
