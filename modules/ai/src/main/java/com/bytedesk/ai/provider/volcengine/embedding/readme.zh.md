# Volcengine Ark 多模态向量化

火山引擎方舟 **多模态向量化（Doubao-embedding-vision）** 子包。将文本、图片、视频及其不限数量的混合输入转换为统一的向量表示，支持稠密向量（默认）、稀疏向量与多向量输出，适用于跨模态检索（文搜图 / 图搜图 / 图文混合搜索）、电商 / 素材检索以及知识库 RAG 的向量化环节。

- 官方文档：<https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization>
- 接口地址：`POST https://ark.cn-beijing.volces.com/api/v3/embeddings/multimodal`
- 鉴权方式：`Authorization: Bearer {api-key}`

> 方舟官方 Java SDK（`com.volcengine:ark-runtime`）尚未封装 `/embeddings/multimodal` 接口，因此本包不走 SDK，而是通过 `RestClient` 直接调用 HTTP 接口。

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ArkMultimodalEmbeddingRequest.java` | 请求 DTO，覆盖官方全部请求参数：`instructions`、`input[]`（`text` / `image_url` / `video_url`）、`dimensions`、`encoding_format`、`sparse_embedding`、`multi_embedding`、视频自定义抽帧 |
| `ArkMultimodalEmbeddingResponse.java` | 响应 DTO：`data` 为**单个对象**（`embedding`、可选 `sparse_embedding` / `multi_embedding`），`usage` 含按模态拆分的 token 明细 |
| `ArkEmbeddingService.java` | 核心 Service：参数校验 + HTTP 调用 + 响应反序列化，另提供 `embedText` / `embedImage` / `embedVideo` 便捷重载 |
| `ArkEmbeddingRestController.java` | 调试接口 `POST /volcengine/embeddings/multimodal` 与 `POST /volcengine/embeddings/text`，仅在 `bytedesk.debug=true` 时可用 |
| `package-info.java` | 包说明 |

## 配置

复用 volcengine 根包配置，无需新增配置项：

```properties
# API Key（必填），为空时 Service 标记为不可用
spring.ai.volcengine.api-key=xxx
# 可选：向量化单独使用一个 Key（缺省回退到上面的 Key）
spring.ai.volcengine.embedding.api-key=xxx
# 方舟地址（可选），默认 https://ark.cn-beijing.volces.com/api/v3/
# https://ark.cn-beijing.volces.com 与带 /api/v3 的写法均可，ArkEmbeddingService 会规范化为 /api/v3/
spring.ai.volcengine.base-url=https://ark.cn-beijing.volces.com
# 调试接口开关
bytedesk.debug=true
```

## 请求参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `model` | string | 否 | 模型编码，默认 `doubao-embedding-vision-251215` |
| `instructions` | string | 否 | 指令字段。**强烈推荐**按业务场景定制；仅 `doubao-embedding-vision-251215` 及后续版本支持 |
| `input` | array | 是 | 输入内容数组，`text` / `image_url` / `video_url` 不限数量混合 |
| `input[].type` | string | 是 | `text` / `image_url` / `video_url` |
| `input[].text` | string | `type=text` 时必填 | 文本内容 |
| `input[].image_url.url` | string | `type=image_url` 时必填 | 可访问的图片 URL 或图片 Base64（JPEG/PNG/GIF/WEBP/BMP/TIFF/ICO/…；单图 < 10 MB，宽高 > 14 px，像素 < 36 M） |
| `input[].video_url.url` | string | `type=video_url` 时必填 | 视频 URL（`mp4` / `avi` / `mov`；单视频 < 50 MB） |
| `input[].video_url.fps` | float | 否 | 抽帧频率，`[0.2, 5]`（251215+） |
| `input[].video_url.max_video_tokens` | int | 否 | 整段视频最多送入模型的 token 数，`[10240, 204800]`（251215+） |
| `input[].video_url.min_frame_tokens` | int | 否 | 单帧最少 token 数，`[16, 128]`（251215+） |
| `input[].video_url.max_frame_tokens` | int | 否 | 单帧最多 token 数，`[128, 640]` 且 `>= min_frame_tokens`（251215+） |
| `input[].video_url.min_frames` | int | 否 | 整段视频最少抽帧数，`[5, 16]`（251215+） |
| `dimensions` | int | 否 | 稠密向量输出维度（250615+）。稀疏向量固定维度不受影响；多向量子向量列数与其保持一致 |
| `encoding_format` | string | 否 | 当前仅支持 `float` |
| `sparse_embedding.type` | string | 否 | `enabled` / `disabled`（默认）。**仅支持纯文本输入**（250615+） |
| `multi_embedding.type` | string | 否 | `enabled` / `disabled`（默认）。不允许传空对象 `{}`（251215+） |
| `multi_embedding.compression` | string | 否 | `blosc2` / `zstd`；不传返回 `float[][]`，传入则返回压缩并 Base64 编码后的字符串 |

以上约束由 `ArkEmbeddingService#validate` 在调用前校验，违反时抛出 `IllegalArgumentException`，接口返回 `code=400`。

### 设置 `instructions`（推荐）

`instructions` 字段直接决定向量效果，**请勿直接使用系统默认值**。模板仅需填充 `{}` 部分，其余固定内容禁止修改：

| 任务类型 | Query 侧 | Corpus 侧 |
| --- | --- | --- |
| 召回 / 排序类（非对称） | `Target_modality: {}.\nInstruction:{}\nQuery:` | `Instruction:Compress the {} into one word.\nQuery:` |
| 聚类 / 分类 / STS 类（对称） | `Target_modality: {}.\nInstruction:{}\nQuery:` | 与 Query 相同 |

- `Target_modality` 取决于 **Corpus 底库的模态**，与 Query 自身模态无关。每条样本均组合多模态时用 `and`（`text and image`），底库混有独立模态时用 `/`（`text/image/video`）。
- 文本检索示例：`Target_modality: text.\nInstruction:为这个句子生成表示以用于检索相关文章\nQuery:`
- 文搜图示例：`Target_modality: image.\nInstruction:根据水果名称检索匹配的图片\nQuery:`

## 响应

```json
{
  "id": "021752133359863906427fb4b36437c414d645f52206dfc398f85",
  "model": "doubao-embedding-vision-251215",
  "object": "list",
  "created": 1752133360,
  "data": {
    "embedding": [-0.046875, -0.048828125, 0.02001953125],
    "sparse_embedding": [{ "index": 1, "value": 0.0887451171875 }],
    "object": "embedding"
  },
  "usage": {
    "prompt_tokens": 25,
    "total_tokens": 25,
    "prompt_tokens_details": { "image_tokens": 0, "text_tokens": 25 }
  }
}
```

> 与 OpenAI 风格的 `/embeddings` 不同，`data` 为**单个对象**而非数组：一次请求内的所有输入会被压缩为一个统一向量。`sparse_embedding` / `multi_embedding` 仅在开启时返回。

## 接口

### 多模态向量化（完整参数）

`POST http://127.0.0.1:9003/volcengine/embeddings/multimodal`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/embeddings/multimodal \
  -H "Content-Type: application/json" \
  -d '{
    "model": "doubao-embedding-vision-251215",
    "instructions": "Target_modality: text.\nInstruction:为这个句子生成表示以用于检索相关文章\nQuery:",
    "input": [{ "type": "text", "text": "天很蓝" }],
    "dimensions": 1024,
    "sparse_embedding": { "type": "enabled" }
  }'
```

返回 `JsonResult<ArkMultimodalEmbeddingResponse>`。

### 文本向量化（便捷接口，逐条返回向量）

`POST http://127.0.0.1:9003/volcengine/embeddings/text`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/embeddings/text \
  -H "Content-Type: application/json" \
  -d '{"texts":["天很蓝","海很宽"],"instructions":"Target_modality: text.\nInstruction:为这个句子生成表示以用于检索相关文章\nQuery:"}'
```

返回 `JsonResult<TextEmbeddingResponse>`：

```json
{
  "code": 200,
  "message": "success",
  "data": { "embeddings": [[-0.046875, -0.048828125]], "dimensions": 2048 }
}
```

由于上游会把一次请求压缩为一个向量，本接口对每条文本分别请求，返回顺序与入参一致。

| Code | Meaning |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 请求违反官方约束（如 `input` 为空、`sparse_embedding` 携带非文本输入、`fps` 超出范围） |
| `code=500` | `bytedesk.debug` 未开启、API Key 缺失或方舟调用失败 |

## 代码中使用

```java
@Autowired
private ArkEmbeddingService embeddingService;

// 单段文本的稠密向量
List<Double> textVector = embeddingService.embedText("天很蓝",
        "Target_modality: text.\nInstruction:为这个句子生成表示以用于检索相关文章\nQuery:");

// 图片 URL / 视频 URL 的稠密向量
List<Double> imageVector = embeddingService.embedImage("https://example.com/a.jpg");
List<Double> videoVector = embeddingService.embedVideo("https://example.com/a.mp4");

// 完整请求：混合输入 + 稀疏 + 多向量
ArkMultimodalEmbeddingRequest request = new ArkMultimodalEmbeddingRequest();
request.setInstructions("Target_modality: text and image and video.\nInstruction:Represent the mixed content for multimodal semantic retrieval\nQuery:");
request.setInput(List.of(
        ArkMultimodalEmbeddingRequest.InputItem.ofVideoUrl("https://example.com/a.mp4"),
        ArkMultimodalEmbeddingRequest.InputItem.ofImageUrl("https://example.com/a.jpg"),
        ArkMultimodalEmbeddingRequest.InputItem.ofText("视频和图片里有什么")));
request.setSparseEmbedding(ArkMultimodalEmbeddingRequest.SparseEmbedding.enabled());
request.setMultiEmbedding(ArkMultimodalEmbeddingRequest.MultiEmbedding.enabled("blosc2"));
ArkMultimodalEmbeddingResponse response = embeddingService.embed(request);

// 自定义视频抽帧
ArkMultimodalEmbeddingRequest.VideoUrl videoUrl = new ArkMultimodalEmbeddingRequest.VideoUrl();
videoUrl.setFps(1.0);
videoUrl.setMaxVideoTokens(120000);
videoUrl.setMinFrameTokens(32);
videoUrl.setMaxFrameTokens(640);
videoUrl.setMinFrames(10);
List<Double> sampled = embeddingService.embedVideo("https://example.com/a.mp4", null, videoUrl);

// 未配置 API Key 时为 false，便于优雅降级
boolean available = embeddingService.isAvailable();
```

## 实现说明

- **baseUrl 规范化**：`ArkEmbeddingService#normalizeBaseUrl` 自动补齐 `/api/v3` 与结尾 `/`，`https://ark.cn-beijing.volces.com` 可直接使用。与 `SpringAIVolcengineChatConfig#normalizeBaseUrl` 方向相反（那边为交给 SDK 而去掉 `/api/v3`），两者对用户输入的写法均兼容。
- **请求序列化**：发送前用 Jackson 2 `ObjectMapper` 自行序列化，确保 `@JsonInclude(NON_NULL)` 生效，`sparse_embedding` / `multi_embedding` 为 null 时被省略（官方明确 `multi_embedding: {}` 会报错）。
- **响应解析**：原始 JSON 以 `String` 获取后交由 Jackson 2 `ObjectMapper` 反序列化，绕开 Spring 7 的 Jackson 3 `HttpMessageConverter` 与本仓库 Jackson 2 类型的不兼容（与 `zhipuai/rerank` 子包做法一致）。
- **错误传播**：参数非法抛出 `IllegalArgumentException`；未配置 API Key 抛出 `IllegalStateException`；上游失败抛出 `RestClientException`。Controller 统一转换为 `JsonResult` 错误响应。
