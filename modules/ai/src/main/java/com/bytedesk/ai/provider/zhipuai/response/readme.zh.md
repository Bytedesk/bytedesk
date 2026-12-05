# Zhipuai Response

智谱 **Response API** 子包。实现独立的 Responses 协议（与对话补全不同的端点 / 对象模型 / 流式事件）：创建模型响应（同步 JSON 或 SSE 流式）、查询已保存的 Response、分页查询输入项列表、删除 Response。支持文本 / 图片 / 文件输入，函数 / 命名空间 / 自定义 / 服务端 `web_search` 工具，深度思考配置，以及通过 `store` + `previous_response_id` 实现的服务端多轮。

- 接口文档：<https://docs.bigmodel.cn/api-reference/response/创建-response> · <https://docs.bigmodel.cn/api-reference/response/查询-response> · <https://docs.bigmodel.cn/api-reference/response/查询输入项列表> · <https://docs.bigmodel.cn/api-reference/response/删除-response>
- 使用指南：<https://docs.bigmodel.cn/cn/guide/develop/responses/introduction>
- 基址：`https://open.bigmodel.cn/api/v1`（**不是**对话补全 / 工具 API 使用的 `/api/paas/v4`）
- 鉴权方式：`Authorization: Bearer {api-key}`

> z-ai-sdk（0.3.5）未封装 Response API，因此本包通过 `RestClient` 直接调用开放平台 HTTP 接口。与 OpenAI Responses 的差异：默认 `store=false`、流式结束**不发送** `data: [DONE]`、当前无 cancel 接口。

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ZhipuaiResponseCreateRequest.java` | 请求 DTO，覆盖官方全部参数；`input` 支持字符串或输入项列表，内置构造辅助方法（`userMessage` / `inputImage` / `functionTool` / `webSearchTool` 等）与枚举常量 |
| `ZhipuaiResponse.java` | 响应 DTO（`output[]` / `usage` / `status` / `error` 等），提供 `getOutputText()` 与 `getFunctionCalls()` 便捷方法 |
| `ZhipuaiResponseInputItemList.java` | 输入项分页 DTO（`data[]` 以原始 Map 无损透传，`first_id` / `last_id` / `has_more`） |
| `ZhipuaiResponseDeleted.java` | 删除确认 DTO（`id` / `object` / `deleted`） |
| `ZhipuaiResponseStreamEvent.java` | 聚合式 SSE 事件 DTO，含 `type` 常量与 `isTerminal()` / `isDelta()` 判断方法 |
| `ZhipuaiResponseUrlUtils.java` | 规范化 `/api/v1` 基址（误填 `/api/paas/v4` 时自动改写） |
| `ZhipuaiResponseService.java` | 核心 Service：参数校验 + HTTP 调用 + SSE 流式（`EventStream`、`SseEmitter` 桥接、服务端聚合） |
| `ZhipuaiResponseRestController.java` | REST 接口 `/zhipuai/response/**`，仅在 `bytedesk.debug=true` 时可用 |
| `package-info.java` | 包说明 |

## 配置

```properties
# API Key（必填，与其他 zhipuai 功能共用），为空时 Service 标记为不可用
spring.ai.zhipuai.api-key=xxx
# Response API 基址（可选），默认 https://open.bigmodel.cn/api/v1/
# 若误填对话补全地址（…/api/paas/v4），会自动改写为 …/api/v1
# spring.ai.zhipuai.response.base-url=https://open.bigmodel.cn/api/v1
# 调试接口开关
bytedesk.debug=true
```

## 请求参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `model` | string | 是 | 模型编码，例如 `glm-5.3` |
| `input` | string / array | 是 | 用户文本，或输入项列表（`message` / `function_call` / `function_call_output` / `reasoning`） |
| `instructions` | string | 否 | 系统指令 |
| `stream` | boolean | 否 | 是否 SSE 流式返回，默认 `false`；结束时不发送 `data: [DONE]` |
| `temperature` | float | 否 | 采样温度 `[0.0, 1.0]`，不要与 `top_p` 同时调节 |
| `top_p` | float | 否 | 核采样 `[0.01, 1.0]`，不要与 `temperature` 同时调节 |
| `max_output_tokens` | integer | 否 | 最大输出 tokens（含思维链），范围 `1–131072`，默认 `65536` |
| `stop` | string[] | 否 | 遇到其中任一字符串时停止生成 |
| `tools` | array | 否 | `function` / `namespace` / `custom` / `web_search` |
| `tool_choice` | string | 否 | `none` 不调用任何工具；`auto` 由模型判断 |
| `reasoning.effort` | string | 否 | `none` / `minimal` / `low` / `medium` / `high` / `xhigh` / `max`（默认 `max`） |
| `text.format.type` | string | 否 | `text`（默认）/ `json_object` |
| `prompt_cache_key` | string | 否 | 用于集群路由，以提高缓存命中率 |
| `previous_response_id` | string | 否 | 上一轮 `id`，用于多轮；须 `store=true`，有效期 7 天 |
| `store` | boolean | 否 | 是否保存本次响应，默认 `false`；查询 / 列举 / 删除 / 多轮均需 `true` |

以上约束由 `ZhipuaiResponseService#validate` 在调用前校验，不满足时抛出 `IllegalArgumentException`，接口返回 `code=400`。

## 接口

### 创建 Response

`POST http://127.0.0.1:9003/zhipuai/response`

```bash
# 同步
curl -X POST http://127.0.0.1:9003/zhipuai/response \
  -H "Content-Type: application/json" \
  -d '{"model":"glm-5.3","input":"用一句话介绍智谱 GLM。","store":true}'

# 流式（SSE）
curl -N -X POST http://127.0.0.1:9003/zhipuai/response \
  -H "Content-Type: application/json" \
  -d '{"model":"glm-5.3","input":"写一首四句的春天七言诗。","stream":true}'
```

同步返回 `JsonResult<ZhipuaiResponse>`：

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

`stream=true` 时接口返回 `text/event-stream`，每条 `data:` 为智谱原始事件 JSON（`response.created` → `response.output_text.delta` … → `response.completed`）。以 `response.completed` / `failed` / `incomplete` / `error` 作为流结束标志。

### 查询 Response

`GET http://127.0.0.1:9003/zhipuai/response/{responseId}` → `JsonResult<ZhipuaiResponse>`

### 查询输入项列表

`GET http://127.0.0.1:9003/zhipuai/response/{responseId}/input-items?order=desc&limit=20&after=xxx`

| 参数 | 说明 |
| --- | --- |
| `order` | `desc`（默认）/ `asc` |
| `limit` | 单页条数 `1–100`，默认 `20` |
| `after` | 分页游标，取上一页 `last_id`；首页留空 |

### 删除 Response

`DELETE http://127.0.0.1:9003/zhipuai/response/{responseId}` → `JsonResult<ZhipuaiResponseDeleted>`（`deleted: true`）

| 状态 | 说明 |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 参数不满足官方约束（`model` / `input` 为空、同时设置 `temperature` 与 `top_p`、`previous_response_id` 未配 `store=true`、`limit` 超出范围等） |
| `code=500` | 未开启 `bytedesk.debug`、未配置 API Key，或智谱接口调用失败 |

查询 / 列举输入项 / 删除均要求创建时 `store=true`。

## 在代码中调用

```java
@Autowired
private ZhipuaiResponseService responseService;

// 简单文本
ZhipuaiResponse response = responseService.create("用一句话介绍智谱 GLM。");
String text = response.getOutputText();

// 完整参数：多轮 + 函数工具 + 深度思考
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

// 执行工具后，通过 previous_response_id 回传结果
ZhipuaiResponse.OutputItem call = first.getFunctionCalls().get(0);
ZhipuaiResponseCreateRequest second = new ZhipuaiResponseCreateRequest();
second.setInputItems(List.of(ZhipuaiResponseCreateRequest.functionCallOutput(call.getCallId(), "{\"city\":\"北京\",\"weather\":\"晴\"}")));
second.setPreviousResponseId(first.getId());
second.setStore(true);
ZhipuaiResponse answer = responseService.create(second);

// 流式：在虚拟线程上逐事件回调
try (ZhipuaiResponseService.EventStream stream = responseService.createStream(request, event -> {
    if (event.isOutputTextDelta()) {
        System.out.print(event.getDelta());
    }
}, error -> error.printStackTrace())) {
    stream.await();
}

// 流式：在服务端聚合为完整 Response
ZhipuaiResponse aggregated = responseService.createStreaming(request);

// 查询 / 列举输入项 / 删除（需 store=true）
ZhipuaiResponse stored = responseService.retrieve(first.getId());
ZhipuaiResponseInputItemList page = responseService.listInputItems(first.getId(), "asc", 20, null);
ZhipuaiResponseDeleted deleted = responseService.delete(first.getId());

// 未配置 API Key 时为 false，可用于降级
boolean available = responseService.isAvailable();
```

## 实现说明

- **基址规范化**：读取 `spring.ai.zhipuai.response.base-url`，经 `ZhipuaiResponseUrlUtils` 规范化为 `https://open.bigmodel.cn/api/v1/`；不能复用根包 `ZhipuaiUrlUtils`，因为后者会强制补齐对话补全的 `/v4/` 段。
- **流式实现**：`stream=true` 在 Java 21 虚拟线程上运行，逐行解析 SSE `data:`（忽略 `: ping` 注释帧），读到终止事件后立即关闭上游连接。`createStreamToEmitter` 桥接为 Spring `SseEmitter` 供浏览器消费；`createStreaming` 基于终止事件聚合为单个 `ZhipuaiResponse`。
- **响应解析**：先以 `String` 取回原始 JSON，再用 Jackson 2 `ObjectMapper` 反序列化为强类型，绕开 Spring 7 Jackson 3 `HttpMessageConverter` 与本仓库 Jackson 2 类型不兼容的问题（与 `managedagent` / `rerank` / `websearch` 子包处理方式一致）。`output[].content` 可能为单个对象或数组，由 Jackson `ACCEPT_SINGLE_VALUE_AS_ARRAY` 统一处理。
- **异常传播**：参数错误抛 `IllegalArgumentException`；未配置 Key 抛 `IllegalStateException`；智谱接口失败抛 `RestClientException`（流式为携带 HTTP 状态码的 `IllegalStateException`），均由 Controller 统一转为 `JsonResult` 错误响应。
