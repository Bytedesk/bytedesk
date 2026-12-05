# Volcengine Ark Provider — Sub-packages

`com.bytedesk.ai.provider.volcengine` integrates Volcengine Ark (火山方舟) APIs into Bytedesk. Every sub-package is a thin, well-typed wrapper over the official SDK (`com.volcengine:ark-runtime`) or, where the SDK has no coverage, a direct `RestClient` call. All controllers are **debug endpoints** and only respond when `bytedesk.debug=true`.

## Shared infrastructure

| Class | Description |
| --- | --- |
| `ArkServiceFactory` | Builds `ArkApi` (Retrofit + Jackson + apiKey auth). `defaultObjectMapper()` for model APIs; `responsesObjectMapper()` fixes context-management wire shape; `platformObjectMapper()` relaxes the SDK's single-value `object` enums (Files / Tokenization) so the real `"list"` value parses |
| `AbstractArkApiService` | Base class for SDK-backed services: shared `ArkApi` instance, `isAvailable()`, `requireAvailable()`, header helpers |
| `SpringAIVolcengineChatConfig#normalizeBaseUrl` | Strips `/api/v3` suffix so both SDK (`/api/v3/...`) and platform (`/api/v1/...`) paths can be appended |

## Sub-packages

| Package | Base path | Capabilities | Docs |
| --- | --- | --- | --- |
| `response/` | `/volcengine/responses` | Responses API: create / text / thinking / tools / structured output / context editing / SSE stream (lifecycle, tool, transcription, error events) / retrieve / **input items (paged)** / delete | [create](https://console.volcengine.com/ark/region:cn-beijing/docs/create-model-responses-api) · [retrieve](https://console.volcengine.com/ark/region:cn-beijing/docs/list-model-responses-api) · [input items](https://console.volcengine.com/ark/region:cn-beijing/docs/get-response-context-api) · [delete](https://console.volcengine.com/ark/region:cn-beijing/docs/delete-model-responses-api) · [lifecycle](https://console.volcengine.com/ark/region:cn-beijing/docs/response-lifecycle) · [output-and-text](https://console.volcengine.com/ark/region:cn-beijing/docs/output-and-text) · [tool events](https://console.volcengine.com/ark/region:cn-beijing/docs/streaming-responses-tools) · [audio & errors](https://console.volcengine.com/ark/region:cn-beijing/docs/audio-and-errors) — see [response/readme.md](response/readme.md) |
| `file/` | `/volcengine/files` | Files API: upload (multipart `file` **or** `url`), retrieve, paged list (`limit`/`after`/`purpose`/`order`), delete, `waitUntilActive` polling | [upload](https://console.volcengine.com/ark/region:cn-beijing/docs/upload-files-api) · [Files API](https://console.volcengine.com/ark/region:cn-beijing/docs/file-api) |
| `tokenization/` | `/volcengine/tokenization` | `POST /api/v3/tokenization`: string or string[] → token ids + char offsets | [tokenization](https://console.volcengine.com/ark/region:cn-beijing/docs/tokenization-api) |
| `decision/` | `/volcengine/decision` | **System One API (beta)** `POST /api/v1/systemone` with `ark-beta-systemone-api: true`: `noul` (yes/no probability), `choice` (classification), `score` (rating); multimodal `state` (text / image / video / audio / file_id) | [System One](https://console.volcengine.com/ark/region:cn-beijing/docs/system-one-api) · [decision model](https://console.volcengine.com/ark/region:cn-beijing/docs/decision-model) |
| `model/` | `/volcengine/models` | **Model catalog** (public `https://ark.volcengine.com/models.json`, cached 1h, filter by domain / taskType / vendor / keyword) + **control-plane OpenAPI** (AK/SK V4-signed: `ListEndpoints`, `GetEndpoint`, `ListApiKey`, `ListBatchInferenceTasks`, generic pass-through) | [model list](https://console.volcengine.com/ark/region:cn-beijing/docs/model-list) · [manage model units](https://console.volcengine.com/ark/region:cn-beijing/docs/manage-model-units) |
| `agent/` | `/volcengine/{agents,sessions,vaults,memory-stores,skills,environments}` | **Managed Agents**: Agent CRUD / archive / versions; Session CRUD / upgrade / events / **event stream SSE** / threads / resources; Vault + Credential CRUD / MCP OAuth validate; Memory Store + Memory CRUD; Skill upload (zip) / content; Environment CRUD / archive / self-hosted worker poll-ack-heartbeat-stop | [overview](https://console.volcengine.com/ark/region:cn-beijing/docs/overview) · [Agent](https://console.volcengine.com/ark/region:cn-beijing/docs/define-agent) · [session events](https://console.volcengine.com/ark/region:cn-beijing/docs/session-event-stream) · [Vaults](https://console.volcengine.com/ark/region:cn-beijing/docs/use-vaults-authentication) · [memory](https://console.volcengine.com/ark/region:cn-beijing/docs/persistent-memory) · [environment](https://console.volcengine.com/ark/region:cn-beijing/docs/configure-cloud-environment) |
| `embedding/` | `/volcengine/embeddings` | Text + multimodal embeddings (existing) | [vectorization](https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization) |
| `understanding/` | `/volcengine/understanding` | Image / video / document / audio understanding (existing) | [multimodal](https://console.volcengine.com/ark/region:cn-beijing/docs/multimodal-understanding) |
| `tool/` | `/volcengine/tools` | Built-in tools: web_search / knowledge_search / image_process / MCP / doubao_app (existing) | [tools](https://console.volcengine.com/ark/region:cn-beijing/docs/tools-overview) |

## Configuration

```properties
# Required by every SDK-backed sub-package (responses / file / tokenization / agent / embedding / understanding / tool)
spring.ai.volcengine.api-key=${ARK_API_KEY}
spring.ai.volcengine.base-url=https://ark.cn-beijing.volces.com

# Optional: control-plane OpenAPI (model/openapi/* endpoints). Not needed for the public catalog.
spring.ai.volcengine.openapi.access-key=${VOLC_ACCESSKEY}
spring.ai.volcengine.openapi.secret-key=${VOLC_SECRETKEY}
# spring.ai.volcengine.openapi.host=open.volcengineapi.com

# All controllers are debug-only
bytedesk.debug=true
```

> `volcengine-java-sdk-ark` is **excluded** in `modules/ai/pom.xml` (okhttp/gson/swagger conflicts). The control-plane client therefore implements the V4 HMAC-SHA256 signature with JDK-only crypto.

## Quick reference

```bash
# Files: upload → wait → use file_id in Responses/Chat/Decision requests
curl -F 'purpose=user_data' -F 'file=@/path/a.pdf' http://127.0.0.1:9003/volcengine/files
curl http://127.0.0.1:9003/volcengine/files/file-xxx/wait
curl 'http://127.0.0.1:9003/volcengine/files?limit=20&purpose=user_data'
curl -X DELETE http://127.0.0.1:9003/volcengine/files/file-xxx

# Tokenization
curl -X POST http://127.0.0.1:9003/volcengine/tokenization -H 'Content-Type: application/json' \
  -d '{"model":"doubao-seed-2-1-pro-260915","text":["天空为什么这么蓝"]}'

# Decision (System One): noul / choice / score
curl -X POST http://127.0.0.1:9003/volcengine/decision -H 'Content-Type: application/json' -d '{
  "model":"doubao-seed-2-1-lite-260915",
  "state":"客户反馈：收到的杯子裂了，请退回货款。",
  "questions":{"refund":{"type":"noul","instructions":"客户是否明确要求退款？",
    "criteria":{"true":"客户明确提出退款","false":"客户未提出退款诉求"}}}}'

# Models: public catalog (no auth) + control-plane OpenAPI (AK/SK)
curl 'http://127.0.0.1:9003/volcengine/models?domain=LLM&taskType=Chat'
curl 'http://127.0.0.1:9003/volcengine/models/openapi/endpoints?PageSize=10'

# Managed Agents: create agent → create session → send event → subscribe stream
curl -X POST http://127.0.0.1:9003/volcengine/agents -H 'Content-Type: application/json' \
  -d '{"name":"support","model":{"model_id":"doubao-seed-2-1-pro-260915"},"system":"你是客服"}'
curl -X POST http://127.0.0.1:9003/volcengine/sessions -H 'Content-Type: application/json' \
  -d '{"agent":{"id":"agent-xxx"}}'
curl -N http://127.0.0.1:9003/volcengine/sessions/sess-xxx/events/stream
```

## Error handling

| Exception | Meaning | Controller mapping |
| --- | --- | --- |
| `IllegalArgumentException` | Constraint violation (validated before calling upstream) | `code=400` |
| `IllegalStateException` | API key missing / polling timeout / parse failure | `code=500` |
| `ArkHttpException` | SDK call failed (`statusCode` / `requestId`) | `code=500` |
| `ArkResponseException` | Server-side `error` stream event (Responses) | SSE `error` + `status=failed` |
| `RestClientException` | Direct HTTP call failed (decision / openapi) | `code=500` |
