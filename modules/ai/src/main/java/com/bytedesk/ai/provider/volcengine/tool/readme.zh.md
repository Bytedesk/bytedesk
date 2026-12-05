# Volcengine Ark 工具调用

火山引擎方舟 **工具调用** 子包。封装 Responses API 的 `tools[]` 字段，支持六类工具并可在同一请求中任意混合：

| 工具 | `type` | 必填字段 | Beta 请求头（自动追加） |
| --- | --- | --- | --- |
| 自定义函数 Function Calling | `function` | `name` | — |
| 联网搜索（豆包搜索 Custom 版 / 联网内容插件） | `web_search` | — | — |
| 图像处理 | `image_process` | — | `ark-beta-image-process: true` |
| 私域知识库搜索 | `knowledge_search` | `knowledgeResourceId` | `ark-beta-knowledge-search: true` |
| 云部署 MCP / Remote MCP | `mcp` | `serverLabel`、`serverUrl` | `ark-beta-mcp: true` |
| 豆包助手 | `doubao_app` | — | `ark-beta-doubao-app: true` |

- 工具概述：<https://console.volcengine.com/ark/region:cn-beijing/docs/tools-overview>
- 联网搜索：<https://console.volcengine.com/ark/region:cn-beijing/docs/web-search>
- 图像处理：<https://console.volcengine.com/ark/region:cn-beijing/docs/image-process>
- 私域知识库搜索：<https://console.volcengine.com/ark/region:cn-beijing/docs/knowledge-search>
- 云部署 MCP / Remote MCP：<https://console.volcengine.com/ark/region:cn-beijing/docs/mcp-remote-mcp>

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ArkToolDefinition.java` | 单个 `tools[]` 项：`type` + 该类型对应字段（function / web_search / image_process / knowledge_search / mcp / doubao_app），含静态工厂 |
| `ArkToolRequest.java` | 请求：Responses API 字段（`input` / `inputItems` / `instructions` / `previousResponseId` / `thinkingType` / `effort` 等）+ `tools[]`、`toolChoice`、`maxToolCalls` |
| `ArkToolService.java` | 把每个定义映射为 SDK `Tool`，计算 Beta 头，委托 `ArkResponseService`；含 MCP 审批第二轮 |
| `ArkToolController.java` | 调试接口 `/volcengine/tools/*`，仅在 `bytedesk.debug=true` 时可用 |
| `package-info.java` | 包说明 |

## 配置

复用 volcengine 根包配置，无需新增配置项。

## 请求参数

### 顶层

| 参数 | 类型 | 说明 |
| --- | --- | --- |
| `input` | string | 纯文本输入 |
| `input_items` | array | 结构化输入（含 `input_image` 的消息、`function_call_output`、`mcp_approval_response`） |
| `instructions` | string | 系统指令 |
| `previous_response_id` | string | 上一轮 Response id（多轮 / 工具结果回传 / MCP 审批） |
| `thinking_type` | string | `enabled` / `disabled` / `auto` |
| `effort` | string | `none` / `minimal` / `low` / `medium` / `high` / `xhigh` / `max` |
| `tools` | array | 工具定义（见下），可混合 |
| `tool_choice` | string / object | `auto` / `none` / `required` 或 `{"type":"function","name":"..."}` |
| `max_tool_calls` | int | 一次响应最多工具调用轮次，`1`~`10`，默认 `3` |
| `stream` | bool | 是否流式 |

### 工具定义

**`function`** — `name`（必填）、`description`、`parameters`（JSON Schema）。

**`web_search`** —

- `sources`：豆包搜索 Custom 版固定 `["doubao"]`，不能与其他来源同时配置；联网内容插件默认 `search_engine`，可追加 `douyin` / `moji` / `toutiao`。`sources=["doubao"]` 时下列参数不生效。
- `limit`：单轮搜索最大结果数，`1`~`50`，默认 `10`。
- `max_keyword`：限制改写后的搜索关键词个数。
- `user_location`：`{"type":"approximate","country","region","city"}`。
- `filters`：`allowed_domains` / `blocked_domains` / `auth_info_level`。

**`image_process`** — `point` / `grounding` / `zoom` / `rotate`，各为 `{"type":"enabled"|"disabled"}`。输入需包含 `input_image`。

**`knowledge_search`** — `knowledge_resource_id`（必填，仅旗舰版知识库）、`knowledge_limit`、`ranking_options`（如 `{"get_attachment_link":true}`）、`doc_filter`、`dense_weight`、`knowledge_max_keyword`。文档建议 `thinking_type=disabled` 且 `max_tool_calls=1`。

**`mcp`** — `server_label` / `server_url`（必填，仅支持 Streamable HTTP）、`require_approval`（`always` / `never`）、`allowed_tools.tool_names[]`、`headers`（如 `{"Authorization":"Bearer <token>"}`）、`server_description`。

**`doubao_app`** — `feature.{chat|deep_chat|ai_search|reasoning_search}` 各为 `{"type":"enabled","role_description":"..."}`，另有 `doubao_app_user_location`。

以上约束由 `ArkToolService` 校验，违反时抛出 `IllegalArgumentException`，接口返回 `code=400`。

## 响应

返回 `ArkResponseResult`（来自 Responses API），相关字段：

```json
{
  "id": "resp_...",
  "text": "今日 AI 热点：...",
  "function_calls": [ { "call_id": "call_abc", "name": "get_weather", "arguments": "{\"location\":\"北京\"}" } ],
  "output_items": [
    { "type": "web_search_call", "id": "ws_1", "status": "completed", "data": { "action": { "type": "search", "query": "AI 热点" } } },
    { "type": "mcp_approval_request", "id": "mapr_abc", "data": { "name": "...", "server_label": "...", "arguments": "..." } }
  ],
  "usage": { "input_tokens": 10, "output_tokens": 5, "total_tokens": 15 }
}
```

- `function_calls`：待执行的自定义函数，执行后以 `POST /volcengine/responses/tools/output` 回传。
- `output_items`：内置工具调用记录（`web_search_call`、`knowledge_search_call`、`image_process_call`、`mcp_call`、`mcp_approval_request`、`doubao_app_call` 等）。`data` 为该项原始 JSON；`mcp_approval_request` 的 `id` 即第二轮使用的**审批 id**。

## 接口

| 接口 | 说明 |
| --- | --- |
| `POST /volcengine/tools` | 任意工具混合 |
| `POST /volcengine/tools/stream` | 流式（SSE 事件 `text` / `reasoning` / `done` / `error`） |
| `POST /volcengine/tools/web-search` | 联网搜索（`sources`、`limit`、`maxKeyword`、`maxToolCalls`） |
| `POST /volcengine/tools/image-process` | 图像处理（`prompt` + `imageUrl`，`point`/`grounding`/`zoom`/`rotate`） |
| `POST /volcengine/tools/knowledge-search` | 私域知识库搜索（`knowledgeResourceId`、`limit`、`rankingOptions` 等） |
| `POST /volcengine/tools/mcp` | Remote MCP（`serverLabel`、`serverUrl`、`requireApproval`、`headers`、`allowedTools`） |
| `POST /volcengine/tools/mcp/approve` | MCP 审批第二轮（`approvalRequestId`、`approve`、`tools`） |
| `POST /volcengine/tools/doubao-app` | 豆包助手（`aiSearchRole` / `chatRole` / `deepChatRole` / `reasoningSearchRole`） |

### 示例

```bash
# 联网搜索（豆包搜索 Custom 版）
curl -X POST http://127.0.0.1:9003/volcengine/tools/web-search -H "Content-Type: application/json" \
  -d '{"input":"今天有什么 AI 领域的热点新闻？","sources":["doubao"]}'

# 图像处理（仅缩放）
curl -X POST http://127.0.0.1:9003/volcengine/tools/image-process -H "Content-Type: application/json" \
  -d '{"prompt":"前方路牌写了什么？","imageUrl":"https://x/a.jpg","zoom":"enabled"}'

# 私域知识库搜索
curl -X POST http://127.0.0.1:9003/volcengine/tools/knowledge-search -H "Content-Type: application/json" \
  -d '{"input":"如何选择该航班不同价格的机票？","knowledgeResourceId":"kr-xxx","limit":2,"rankingOptions":{"get_attachment_link":true}}'

# Remote MCP，需审批 → 返回 output_items[].type = mcp_approval_request
curl -X POST http://127.0.0.1:9003/volcengine/tools/mcp -H "Content-Type: application/json" \
  -d '{"input":"分析今日直播间竞价推广数据","serverLabel":"qianchuan-mcp","serverUrl":"https://mcp.qianchuan.com/mcp","requireApproval":"always"}'

# MCP 审批第二轮
curl -X POST http://127.0.0.1:9003/volcengine/tools/mcp/approve -H "Content-Type: application/json" \
  -d '{"previousResponseId":"resp_xxx","approvalRequestId":"mapr_xxx","approve":true,
       "tools":[{"type":"mcp","serverLabel":"qianchuan-mcp","serverUrl":"https://mcp.qianchuan.com/mcp","requireApproval":"always"}]}'
```

| Code | Meaning |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 违反约束（无 `tools`、`doubao` 与其他来源混用、`limit` 不在 1~50、缺 `knowledge_resource_id` / `server_label` / `server_url`、`require_approval` 非法、`type` 不支持） |
| `code=500` | `bytedesk.debug` 未开启、API Key 缺失或方舟调用失败 |

## 代码中使用

```java
@Autowired
private ArkToolService toolService;

// 联网搜索
ArkResponseResult r = toolService.webSearch("今天有什么热点新闻？");

// 混合：联网搜索 + 自定义函数
r = toolService.execute(ArkToolRequest.builder()
        .input("北京天气如何？")
        .tools(List.of(ArkToolDefinition.webSearch(),
                       ArkToolDefinition.function("get_weather", "desc", Map.of("type", "object"))))
        .maxToolCalls(2L)
        .build());

// 执行模型请求的自定义函数，再回传
if (r.hasFunctionCalls()) {
    var call = r.getFunctionCalls().get(0);
    String out = myWeatherApi(call.getArguments());
    r = toolService.submitFunctionOutput(r.getId(), call.getCallId(), out);
}

// Remote MCP（需审批）
r = toolService.mcp("分析数据", "qianchuan-mcp", "https://mcp.qianchuan.com/mcp");
var approval = r.getOutputItems().stream().filter(i -> "mcp_approval_request".equals(i.getType())).findFirst().orElseThrow();
r = toolService.approveMcp(r.getId(), approval.getId(), true, null, List.of(ArkToolDefinition.builder()
        .type("mcp").serverLabel("qianchuan-mcp").serverUrl("https://mcp.qianchuan.com/mcp").requireApproval("always").build()));

// 流式
toolService.executeStream(request, new ArkResponseService.StreamListener() {
    public void onText(String delta) { /* ... */ }
    public void onComplete(ArkResponseResult result) { /* ... */ }
});
```

## 实现说明

- **分层于 `response/`**：`ArkToolService` 构建 SDK `Tool` 对象，经 `ArkResponseRequest.sdkTools`（仅进程内传递，`@JsonIgnore`）交给 `ArkResponseService`，并通过新增的 `create(request, headers)` / `createStream(request, listener, headers)` 重载透传 Beta 头。纯 Responses API 行为不变。
- **按工具计算 Beta 头**：`image_process` → `ark-beta-image-process`，`knowledge_search` → `ark-beta-knowledge-search`，`mcp` → `ark-beta-mcp`，`doubao_app` → `ark-beta-doubao-app`。以 Retrofit `@HeaderMap` 随 `/api/v3/responses` 发送。
- **`allowed_tools` 线格式修正**：SDK 的 `McpAllowedTools.ofList(...)` 会序列化为裸数组，而官方文档要求 `{"tool_names":[...]}`。本服务使用 `ofMcpAllowedToolsFilter(...)` 得到文档结构。`require_approval` 序列化为 `"always"` / `"never"`，与文档一致。
- **MCP 审批第二轮**：`InputItem.ofMcpApprovalResponse(approvalId, approve, reason)` → SDK `ItemFunctionMcpApprovalResponse` → 线格式 `{"type":"mcp_approval_response","approval_request_id":...,"approve":true}`。
- **内置工具输出**：`ArkResponseResult.outputItems` 现在携带所有非 message / reasoning 的输出项（`type`、`id`、`status`、原始 `data`），调用方无需接触 SDK 类即可读取搜索动作、MCP 输出与审批请求。
- **错误传播**：参数非法抛出 `IllegalArgumentException`；未配置 API Key 抛出 `IllegalStateException`；上游失败抛出 `ArkHttpException`。Controller 统一转换为 `JsonResult` 错误响应。
