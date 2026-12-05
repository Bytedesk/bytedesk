# 火山引擎方舟 Provider — 子包说明

`com.bytedesk.ai.provider.volcengine` 将火山方舟 API 接入微语。每个子包都是对官方 SDK（`com.volcengine:ark-runtime`）的薄封装；SDK 未覆盖的接口则直接走 `RestClient`。所有 Controller 均为**调试接口**，仅在 `bytedesk.debug=true` 时可用。

## 公共基础设施

| 类 | 说明 |
| --- | --- |
| `ArkServiceFactory` | 构建 `ArkApi`（Retrofit + Jackson + apiKey 鉴权）。`defaultObjectMapper()` 用于模型类接口；`responsesObjectMapper()` 修正上下文编辑线格式；`platformObjectMapper()` 放宽 SDK 单值 `object` 枚举（Files / Tokenization），使官方实际返回的 `"list"` 可正常解析 |
| `AbstractArkApiService` | SDK 类 Service 基类：共享 `ArkApi` 实例、`isAvailable()`、`requireAvailable()`、请求头工具 |
| `SpringAIVolcengineChatConfig#normalizeBaseUrl` | 去掉 `/api/v3` 后缀，便于同时拼接 SDK（`/api/v3/...`）与平台（`/api/v1/...`）路径 |

## 子包一览

| 子包 | 路径前缀 | 能力 | 文档 |
| --- | --- | --- | --- |
| `response/` | `/volcengine/responses` | Responses API：创建 / 文本 / 深度思考 / 工具 / 结构化输出 / 上下文编辑 / SSE 流式（生命周期、工具、转写、错误事件）/ 查询 / **输入项分页** / 删除 | [创建](https://console.volcengine.com/ark/region:cn-beijing/docs/create-model-responses-api) · [查询](https://console.volcengine.com/ark/region:cn-beijing/docs/list-model-responses-api) · [输入项](https://console.volcengine.com/ark/region:cn-beijing/docs/get-response-context-api) · [删除](https://console.volcengine.com/ark/region:cn-beijing/docs/delete-model-responses-api) · [生命周期](https://console.volcengine.com/ark/region:cn-beijing/docs/response-lifecycle) · [Output Item](https://console.volcengine.com/ark/region:cn-beijing/docs/output-and-text) · [工具事件](https://console.volcengine.com/ark/region:cn-beijing/docs/streaming-responses-tools) · [转写与错误](https://console.volcengine.com/ark/region:cn-beijing/docs/audio-and-errors) — 详见 [response/readme.zh.md](response/readme.zh.md) |
| `file/` | `/volcengine/files` | Files API：上传（multipart `file` **或** `url`）、查询详情、分页列表（`limit`/`after`/`purpose`/`order`）、删除、`waitUntilActive` 轮询 | [上传](https://console.volcengine.com/ark/region:cn-beijing/docs/upload-files-api) · [Files API](https://console.volcengine.com/ark/region:cn-beijing/docs/file-api) |
| `tokenization/` | `/volcengine/tokenization` | `POST /api/v3/tokenization`：字符串或字符串数组 → token id + 字符偏移 | [分词](https://console.volcengine.com/ark/region:cn-beijing/docs/tokenization-api) |
| `decision/` | `/volcengine/decision` | **System One API（beta）** `POST /api/v1/systemone`，自动附加 `ark-beta-systemone-api: true`：`noul` 是非概率、`choice` 分类选择、`score` 评分判断；支持多模态 `state`（文本 / 图片 / 视频 / 音频 / file_id） | [System One](https://console.volcengine.com/ark/region:cn-beijing/docs/system-one-api) · [决策评估](https://console.volcengine.com/ark/region:cn-beijing/docs/decision-model) |
| `model/` | `/volcengine/models` | **模型目录**（公开 `https://ark.volcengine.com/models.json`，缓存 1 小时，按 domain / taskType / vendor / 关键字过滤）+ **管控面 OpenAPI**（AK/SK V4 签名：`ListEndpoints`、`GetEndpoint`、`ListApiKey`、`ListBatchInferenceTasks`、通用透传） | [模型列表](https://console.volcengine.com/ark/region:cn-beijing/docs/model-list) · [管理模型单元](https://console.volcengine.com/ark/region:cn-beijing/docs/manage-model-units) |
| `agent/` | `/volcengine/{agents,sessions,vaults,memory-stores,skills,environments}` | **Managed Agents**：Agent 增删改查 / 归档 / 版本；Session 增删改查 / 升级 / 事件 / **事件流 SSE** / 线程 / 资源；Vault + 凭据增删改查 / MCP OAuth 校验；记忆库 + 记忆增删改查；Skill 上传（zip）/ 读取内容；Environment 增删改查 / 归档 / 自托管 Worker 拉取-确认-心跳-停止 | [概述](https://console.volcengine.com/ark/region:cn-beijing/docs/overview) · [Agent](https://console.volcengine.com/ark/region:cn-beijing/docs/define-agent) · [Session 事件流](https://console.volcengine.com/ark/region:cn-beijing/docs/session-event-stream) · [Vaults](https://console.volcengine.com/ark/region:cn-beijing/docs/use-vaults-authentication) · [持久化记忆](https://console.volcengine.com/ark/region:cn-beijing/docs/persistent-memory) · [云环境](https://console.volcengine.com/ark/region:cn-beijing/docs/configure-cloud-environment) |
| `embedding/` | `/volcengine/embeddings` | 文本 + 多模态向量化（已有） | [向量化](https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization) |
| `understanding/` | `/volcengine/understanding` | 图片 / 视频 / 文档 / 音频理解（已有） | [多模态理解](https://console.volcengine.com/ark/region:cn-beijing/docs/multimodal-understanding) |
| `tool/` | `/volcengine/tools` | 内置工具：web_search / knowledge_search / image_process / MCP / doubao_app（已有） | [工具](https://console.volcengine.com/ark/region:cn-beijing/docs/tools-overview) |

## 配置

```properties
# 所有 SDK 类子包必需（responses / file / tokenization / agent / embedding / understanding / tool）
spring.ai.volcengine.api-key=${ARK_API_KEY}
spring.ai.volcengine.base-url=https://ark.cn-beijing.volces.com

# 可选：管控面 OpenAPI（model/openapi/* 接口）。公开模型目录无需配置。
spring.ai.volcengine.openapi.access-key=${VOLC_ACCESSKEY}
spring.ai.volcengine.openapi.secret-key=${VOLC_SECRETKEY}
# spring.ai.volcengine.openapi.host=open.volcengineapi.com

# 所有 Controller 仅调试可用
bytedesk.debug=true
```

> `volcengine-java-sdk-ark` 已在 `modules/ai/pom.xml` 中**排除**（okhttp/gson/swagger 冲突），因此管控面客户端使用纯 JDK 加密实现 V4 HMAC-SHA256 签名。

## 快速参考

```bash
# 文件：上传 → 等待 active → 在 Responses/Chat/Decision 中引用 file_id
curl -F 'purpose=user_data' -F 'file=@/path/a.pdf' http://127.0.0.1:9003/volcengine/files
curl http://127.0.0.1:9003/volcengine/files/file-xxx/wait
curl 'http://127.0.0.1:9003/volcengine/files?limit=20&purpose=user_data'
curl -X DELETE http://127.0.0.1:9003/volcengine/files/file-xxx

# 分词
curl -X POST http://127.0.0.1:9003/volcengine/tokenization -H 'Content-Type: application/json' \
  -d '{"model":"doubao-seed-2-1-pro-260915","text":["天空为什么这么蓝"]}'

# 决策评估（System One）：noul / choice / score
curl -X POST http://127.0.0.1:9003/volcengine/decision -H 'Content-Type: application/json' -d '{
  "model":"doubao-seed-2-1-lite-260915",
  "state":"客户反馈：收到的杯子裂了，请退回货款。",
  "questions":{"refund":{"type":"noul","instructions":"客户是否明确要求退款？",
    "criteria":{"true":"客户明确提出退款","false":"客户未提出退款诉求"}}}}'

# 模型：公开目录（无需鉴权）+ 管控面 OpenAPI（AK/SK）
curl 'http://127.0.0.1:9003/volcengine/models?domain=LLM&taskType=Chat'
curl 'http://127.0.0.1:9003/volcengine/models/openapi/endpoints?PageSize=10'

# Managed Agents：创建 Agent → 创建 Session → 发送事件 → 订阅事件流
curl -X POST http://127.0.0.1:9003/volcengine/agents -H 'Content-Type: application/json' \
  -d '{"name":"support","model":{"model_id":"doubao-seed-2-1-pro-260915"},"system":"你是客服"}'
curl -X POST http://127.0.0.1:9003/volcengine/sessions -H 'Content-Type: application/json' \
  -d '{"agent":{"id":"agent-xxx"}}'
curl -N http://127.0.0.1:9003/volcengine/sessions/sess-xxx/events/stream
```

## 异常处理

| 异常 | 含义 | Controller 映射 |
| --- | --- | --- |
| `IllegalArgumentException` | 参数不满足约束（调用上游前校验） | `code=400` |
| `IllegalStateException` | 未配置 API Key / 轮询超时 / 解析失败 | `code=500` |
| `ArkHttpException` | SDK 调用失败（`statusCode` / `requestId`） | `code=500` |
| `ArkResponseException` | 服务端 `error` 流事件（Responses） | SSE `error` + `status=failed` |
| `RestClientException` | 直接 HTTP 调用失败（decision / openapi） | `code=500` |
