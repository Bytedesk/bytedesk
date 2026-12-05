# Volcengine Ark Responses API

火山引擎方舟 **Responses API** 子包。Responses API 是方舟最新推出的模型接口：输入输出比 Chat API 更简洁，原生支持上下文管理（`previous_response_id`）、内置工具与流式输出。

- 迁移指南：<https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-migration>
- 文本生成 / 上下文管理：<https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-text-generation>
- 深度思考：<https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-deep-thinking>
- 工具调用：<https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-tool-calling>
- 结构化输出：<https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-structured-output>
- 上下文编辑：<https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-context-editing>
- 创建 Response：<https://console.volcengine.com/ark/region:cn-beijing/docs/create-model-responses-api>
- 查询 Response 详情：<https://console.volcengine.com/ark/region:cn-beijing/docs/list-model-responses-api>
- 查询输入项列表：<https://console.volcengine.com/ark/region:cn-beijing/docs/get-response-context-api>
- 删除 Response：<https://console.volcengine.com/ark/region:cn-beijing/docs/delete-model-responses-api>
- Response 生命周期：<https://console.volcengine.com/ark/region:cn-beijing/docs/response-lifecycle>
- Output Item 与文本回答：<https://console.volcengine.com/ark/region:cn-beijing/docs/output-and-text>
- 工具调用事件：<https://console.volcengine.com/ark/region:cn-beijing/docs/streaming-responses-tools>
- 语音转写与错误事件：<https://console.volcengine.com/ark/region:cn-beijing/docs/audio-and-errors>
- 接口地址：`POST https://ark.cn-beijing.volces.com/api/v3/responses`，`GET|DELETE /api/v3/responses/{id}`，`GET /api/v3/responses/{id}/input_items`
- 鉴权方式：`Authorization: Bearer {api-key}`

> 基于方舟官方 SDK（`com.volcengine:ark-runtime`）实现，经本仓库 `ArkServiceFactory` 构建。上下文编辑的序列化通过 Jackson mixin 修正（SDK 的 oneOf 包装结构与官方文档线格式不一致，见实现说明）。

## Chat API → Responses API 映射

| Chat API | Responses API |
| --- | --- |
| `messages` | `input`（字符串，或消息 / `function_call_output` 项数组） |
| `max_completion_tokens` | `max_output_tokens` |
| `response_format` | `text.format` |
| 多轮需传完整 `messages` 历史 | `previous_response_id`（服务端管理上下文，默认 `store=true`） |
| `message.reasoning_content` | 独立 `output[]` 项 `{type:"reasoning", summary:[…]}` |
| `tool_calls` | 独立 `output[]` 项 `{type:"function_call", call_id, name, arguments}` |

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ArkResponseRequest.java` | 请求 DTO：`model`、`input` / `inputItems`、`instructions`、`previousResponseId`、`store`、`maxOutputTokens`、`temperature`、`topP`、`thinking`、`reasoning`、`text`（format）、`tools`、`toolChoice`、`contextManagement`、`stream` |
| `ArkResponseResult.java` | 结果 DTO：`text`、`reasoningSummary`、`encryptedContent`、`functionCalls[]`、`usage`（含 `reasoningTokens` / `cachedTokens`）、`id`、`status`、`createdAt`、`previousResponseId`、`error`、`incompleteDetails`、`expireAt` |
| `ArkResponseInputItemsResult.java` | 输入项分页 DTO：`responseId`、`object`、`data[]`（原始项）、`firstId`、`lastId`、`hasMore` |
| `ArkResponseStreamEvent.java` | 流式事件摘要：`category`（lifecycle / text / reasoning / function_call / transcription / tool / error）、`type`、`sequenceNumber`、`itemId`、`outputIndex`、`delta`、`code` / `message` / `param`、`raw` |
| `ArkResponseService.java` | 核心 Service：按能力构建 SDK 请求，同步 + 流式，查询 / 输入项列表 / 删除 |
| `ArkResponseController.java` | 调试接口 `/volcengine/responses/*`，仅在 `bytedesk.debug=true` 时可用 |
| `package-info.java` | 包说明 |

## 配置

复用 volcengine 根包配置，无需新增配置项：

```properties
spring.ai.volcengine.api-key=xxx
spring.ai.volcengine.base-url=https://ark.cn-beijing.volces.com
bytedesk.debug=true
```

## 请求参数

| 参数 | 类型 | 说明 |
| --- | --- | --- |
| `model` | string | 模型或接入点 ID，默认 `doubao-seed-2-1-pro-260915`（250615 及之后版本支持 Responses API） |
| `input` | string | 纯文本输入，与 `input_items` 互斥 |
| `input_items` | array | 结构化输入：`{role, content}` 消息（`content` 为字符串或 `input_text` / `input_image` / `input_video` / `input_file` / `input_audio` 数组），或 `{type:"function_call_output", call_id, output}` |
| `instructions` | string | 系统指令 |
| `previous_response_id` | string | 上一轮 Response id，用于多轮 / 工具结果回传（自动回传思考内容） |
| `store` | bool | 是否持久化（默认 `true`），使用 `previous_response_id` 需开启 |
| `max_output_tokens` | int | 最大输出 token 数 |
| `temperature` / `top_p` | number | 采样参数 |
| `thinking.type` | string | `enabled` / `disabled` / `auto`，深度思考开关 |
| `reasoning.effort` | string | `none` / `minimal` / `low` / `medium` / `high` / `xhigh` / `max`，思考长度。**`thinking.type=disabled` 时仅支持 `minimal`** |
| `text.format` | object | `{"type":"json_object"}` 或 `{"type":"json_schema","name","schema","strict"}`（json_schema 必填 `name` 与 `schema`） |
| `tools` | array | 自定义函数 `{type:"function", name, description, parameters}` |
| `tool_choice` | string / object | `auto` / `none` / `required` 或 `{"type":"function","name":"..."}` |
| `context_management.edits` | array | `{type:"clear_thinking", keep:{"type":"thinking_turns","value":N} 或 "all"}` / `{type:"clear_tool_uses", trigger:{"type":"tool_uses","value":N}, exclude_tools:[], clear_tool_inputs:bool}`。**`clear_thinking` 必须排在 `clear_tool_uses` 之前** |

以上约束由 `ArkResponseService#validate` 在调用前校验，违反时抛出 `IllegalArgumentException`，接口返回 `code=400`。

## 响应

`output[]` 可能包含三类项，统一提炼为 `ArkResponseResult`：

```json
{
  "id": "resp_021...",
  "model": "doubao-seed-2-1-pro-260915",
  "status": "completed",
  "created_at": 1765450801,
  "previous_response_id": "resp_020...",
  "text": "你好！有什么可以帮你？",
  "reasoning_summary": "让我想想。用户只是打了个招呼……",
  "encrypted_content": "enc-...",
  "function_calls": [
    { "id": "fc_1", "call_id": "call_abc", "name": "get_weather", "arguments": "{\"location\":\"北京\"}" }
  ],
  "usage": { "input_tokens": 35, "output_tokens": 118, "total_tokens": 153, "cached_tokens": 0, "reasoning_tokens": 82 },
  "expire_at": 1765452661
}
```

`reasoning_tokens` 为原始思考内容 token，虽只返回摘要但仍按原始思考内容计费。

生命周期（`status`）：`in_progress` → `completed` | `incomplete`（附 `incomplete_details.reason`，如 `max_output_tokens`）| `failed`（附 `error.code` / `error.message`）。

## 接口

### 完整参数调用

`POST http://127.0.0.1:9003/volcengine/responses`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/responses \
  -H "Content-Type: application/json" \
  -d '{"model":"doubao-seed-2-1-pro-260915","input":"推理模型与非推理模型区别。","thinking":{"type":"enabled"},"reasoning":{"effort":"high"}}'
```

### 文本生成（便捷接口）— 多轮对话

`POST /volcengine/responses/text`

```bash
# 第一轮
curl -X POST http://127.0.0.1:9003/volcengine/responses/text -H "Content-Type: application/json" \
  -d '{"input":"Hi，讲个笑话。"}'
# 第二轮：把上一轮返回的 id 作为 previous_response_id
curl -X POST http://127.0.0.1:9003/volcengine/responses/text -H "Content-Type: application/json" \
  -d '{"input":"这个笑话的笑点在哪？","previous_response_id":"resp_xxx"}'
```

### 深度思考

`POST /volcengine/responses/thinking`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/responses/thinking -H "Content-Type: application/json" \
  -d '{"input":"推理模型与非推理模型区别。","thinking_type":"enabled","effort":"high"}'
```

### 工具调用（两轮）

`POST /volcengine/responses/tools` → 返回 `functionCalls[]`；执行工具后 `POST /volcengine/responses/tools/output`。

```bash
# 第一轮：模型决定调用 get_weather
curl -X POST http://127.0.0.1:9003/volcengine/responses/tools -H "Content-Type: application/json" -d '{
  "input":"查询北京今天的天气",
  "tools":[{"name":"get_weather","description":"根据城市名称查询该城市当日天气",
            "parameters":{"type":"object","properties":{"location":{"type":"string"}},"required":["location"]}}]}'
# → data.functionCalls[0] = {callId:"call_abc", name:"get_weather", arguments:"{\"location\":\"北京\"}"}

# 第二轮：回传工具结果
curl -X POST http://127.0.0.1:9003/volcengine/responses/tools/output -H "Content-Type: application/json" \
  -d '{"previous_response_id":"resp_xxx","callId":"call_abc","output":"{\"city\":\"北京\",\"condition\":\"晴转多云\",\"temperature\":\"18~28℃\"}"}'
```

### 结构化输出

| 接口 | 模式 |
| --- | --- |
| `POST /volcengine/responses/structured/json-object` | `text.format.type=json_object`（仅保证合法 JSON） |
| `POST /volcengine/responses/structured/json-schema` | `text.format.type=json_schema`，带 `name` / `schema` / `strict`（推荐） |

```bash
curl -X POST http://127.0.0.1:9003/volcengine/responses/structured/json-schema -H "Content-Type: application/json" -d '{
  "input":"return in json format how can I solve 8x + 7 = -23",
  "thinking_type":"disabled",
  "name":"math_reasoning","strict":true,
  "schema":{"type":"object","properties":{"final_answer":{"type":"string"}},"required":["final_answer"]}}'
```

### 上下文编辑（beta）

`POST /volcengine/responses/context-editing`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/responses/context-editing -H "Content-Type: application/json" \
  -d '{"input":"推理模型与非推理模型区别。","thinking_type":"enabled","clear_thinking_turns":3,"clear_tool_uses":5}'
```

### 流式输出（SSE）

`POST /volcengine/responses/stream`（请求体为任意 `ArkResponseRequest`）。事件：

| 事件 | data |
| --- | --- |
| `text` | 输出文本增量 |
| `reasoning` | 思考摘要增量 |
| `function_call_arguments` | `{item_id, output_index, delta}`，对应 `response.function_call_arguments.delta` |
| `transcription` | `{delta, transcription_index, start_time, end_time}`，对应 `response.transcription_text.delta` |
| `event` | 所有原始事件的 `ArkResponseStreamEvent` 摘要；`category` 取值 `lifecycle`（`response.created` / `in_progress` / `completed` / `incomplete` / `failed`、`output_item.*`）、`text`、`reasoning`、`function_call`、`transcription`、`tool`（web_search / knowledge_search / image_process / mcp / doubao_app / agent_tool_call）、`error` |
| `done` | 最终完整结果 JSON（含 usage 及 `status` / `error` / `incomplete_details`） |
| `error` | 错误信息 |

流在 `response.completed`、`response.incomplete` 或 `response.failed` 时结束；服务端 `error` 事件通过 `StreamListener#onError` 抛出 `ArkResponseException`（code / message / param），最终结果 `status=failed` 并携带 `error`。

深度思考开启时包间延迟较高，Controller 使用 3 分钟 SSE 超时。

### 响应管理

| 接口 | 说明 |
| --- | --- |
| `GET /volcengine/responses/{responseId}` | 查询已存储的 Response（仍在生成中时返回错误码） |
| `GET /volcengine/responses/{responseId}/input_items` | 分页查询输入项列表，含通过 `previous_response_id` 关联的历史输入项。Query：`after` / `before`（游标）、`limit` [1,100]（默认 20）、`order` `asc`\|`desc`（默认 desc）、`include`（`message.input_image.image_url`）。返回 `{object:"list", data[], first_id, last_id, has_more}` |
| `DELETE /volcengine/responses/{responseId}` | 删除 Response，用于**窗口截断**（其后的 `previous_response_id` 链不再包含该轮） |

| Code | Meaning |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 违反约束（无输入、`thinking.type=disabled` 但 `effort≠minimal`、json_schema 缺 name/schema、编辑顺序错误、`tool_choice` 非法） |
| `code=500` | `bytedesk.debug` 未开启、API Key 缺失或方舟调用失败（message 含方舟错误） |

## 代码中使用

```java
@Autowired
private ArkResponseService responseService;

// 文本
ArkResponseResult r = responseService.create("hello");

// 多轮
ArkResponseResult first = responseService.create("Hi，讲个笑话。");
ArkResponseResult second = responseService.create(ArkResponseRequest.builder()
        .input("这个笑话的笑点在哪？").previousResponseId(first.getId()).build());

// 深度思考
r = responseService.create(ArkResponseRequest.builder().input("复杂问题")
        .thinking(ArkResponseRequest.Thinking.enabled())
        .reasoning(ArkResponseRequest.Reasoning.builder().effort("high").build()).build());

// 工具调用两轮
r = responseService.create(ArkResponseRequest.builder().input("查询北京今天的天气").store(true)
        .tools(List.of(FunctionToolDef.of("get_weather", "desc", Map.of("type","object")))).build());
if (r.hasFunctionCalls()) {
    var call = r.getFunctionCalls().get(0);
    String output = myWeatherApi(call.getArguments());
    r = responseService.submitToolOutput(r.getId(), call.getCallId(), output);
}

// 结构化输出
r = responseService.create(ArkResponseRequest.builder().input("solve 8x+7=-23")
        .text(ArkResponseRequest.TextFormatWrapper.jsonSchema("math", schemaMap, true)).build());

// 上下文编辑
r = responseService.create(ArkResponseRequest.builder().input("...").thinking(ArkResponseRequest.Thinking.enabled())
        .contextManagement(ArkResponseRequest.ContextManagement.builder()
                .edits(List.of(ContextEdit.clearThinking(3), ContextEdit.clearToolUses(5))).build()).build());

// 流式
responseService.createStream(ArkResponseRequest.builder().input("hello").build(), new ArkResponseService.StreamListener() {
    public void onText(String delta) { /* 转发给客户端 */ }
    public void onReasoning(String delta) { /* 思考摘要 */ }
    public void onFunctionCallArguments(String itemId, Long outputIndex, String delta) { /* 工具调用参数增量 */ }
    public void onTranscription(String delta, Long index, Long startMs, Long endMs) { /* 语音转写 */ }
    public void onEvent(ArkResponseStreamEvent event) { /* 所有事件：category / type / raw，透传生命周期与工具事件 */ }
    public void onComplete(ArkResponseResult result) { /* 最终结果，含 status / usage */ }
    public void onError(Throwable error) { /* ArkHttpException 或 ArkResponseException */ }
});

// 分页查询输入项列表
ArkResponseInputItemsResult page = responseService.listInputItems(first.getId(), null, null, 20, "asc", null);

// 窗口截断
responseService.delete(second.getId());

// 未配置 API Key 时为 false
boolean available = responseService.isAvailable();
```

## 实现说明

- **使用 SDK 类型而非手写 JSON**：请求为 SDK `ResponsesRequest`，由 Retrofit Jackson 转换器序列化。已验证线格式：字符串输入为 `"input":"hello"`；`input[]` 为 `{type:"message", role, content}` / `{type:"function_call_output", call_id, output}`；`thinking` / `reasoning` / `text.format` / `tools` 均为下划线命名。
- **`tool_choice`**：字符串选项序列化为 `"auto"` / `"none"` / `"required"`（OpenAI 线格式），对象为 `{"type":"function","name":"..."}`。
- **`context_management` 序列化修正**：SDK 的 `ClearThinkingKeep` 为 oneOf 包装类，会输出 `{"thinking_turn_params":{…}}` / `{"all":"all"}`，而官方文档要求 `{"type":"thinking_turns","value":N}` / `"all"`；且 `ClearToolUses.clearToolInputs` 标注 `ALWAYS` 会发出 `null`。`ArkServiceFactory#responsesObjectMapper()` 注册 mixin（`ClearThinkingKeep` 自定义序列化器 + `clear_tool_inputs` 空值抑制属性写入器）使线格式与文档一致。该 mapper **仅**由 `ArkResponseService` 使用。
- **流式**：复用 `ArkServiceFactory#stream(call, ResponseStreamEvent.class)`；`ResponseStreamEvent` 为多态（`@JsonTypeInfo(use=NAME)`），SDK 原生支持。`StreamAggregator` 分发每个事件：文本 / 思考 / 工具参数 / 转写增量走类型化回调，同时每个事件都汇总为 `ArkResponseStreamEvent`（公共字段直接从原始 snake_case JSON 提取，60+ 事件类型无需逐一 instanceof）。`createStream` 阻塞至流结束，返回 `response.completed` / `response.incomplete` / `response.failed` 中的最终结果；若均缺失则以累积增量兜底。
- **输入项列表**：`GET /responses/{id}/input_items` 经 `ArkApi#listResponseInputItems` 调用；`data[]` 保留每项原始 snake_case JSON（与创建时 `input` 结构完全一致），调用方按 `type` 自行分发。
- **`ArkSseCallback` 的 `[DONE]`**：在解析前即被处理，不会被发出。
- **错误传播**：参数非法抛出 `IllegalArgumentException`；未配置 API Key 抛出 `IllegalStateException`；上游失败抛出 `ArkHttpException`（含 `statusCode` / `requestId`）。Controller 统一转换为 `JsonResult` 错误响应。
