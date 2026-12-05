# Volcengine Ark Multimodal Embedding

Volcengine Ark **multimodal vectorization** sub-package. It turns text, images, videos (and any mix of them) into a unified vector representation using the `doubao-embedding-vision` family, supporting dense (default), sparse, and multi-vector outputs. Typical use cases are cross-modal retrieval (text→image, image→image, mixed), e-commerce / media search, and the embedding step of knowledge-base RAG.

- Official docs: <https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization>
- Endpoint: `POST https://ark.cn-beijing.volces.com/api/v3/embeddings/multimodal`
- Auth: `Authorization: Bearer {api-key}`

> The official Java SDK (`com.volcengine:ark-runtime`) does not wrap `/embeddings/multimodal`, so this package calls the HTTP API directly via `RestClient`.

## Files

| File | Description |
| --- | --- |
| `ArkMultimodalEmbeddingRequest.java` | Request DTO covering every official parameter: `instructions`, `input[]` (`text` / `image_url` / `video_url`), `dimensions`, `encoding_format`, `sparse_embedding`, `multi_embedding`, custom video frame sampling |
| `ArkMultimodalEmbeddingResponse.java` | Response DTO: `data` is a **single object** (`embedding`, optional `sparse_embedding` / `multi_embedding`), plus `usage` with per-modality token details |
| `ArkEmbeddingService.java` | Core service: validation + HTTP call + response deserialization, plus `embedText` / `embedImage` / `embedVideo` convenience overloads |
| `ArkEmbeddingRestController.java` | Debug endpoints `POST /volcengine/embeddings/multimodal` and `POST /volcengine/embeddings/text`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

Reuses the volcengine root-package configuration; no new properties are required:

```properties
# API key (required). When blank the service reports itself as unavailable
spring.ai.volcengine.api-key=xxx
# Optional: separate key for embeddings (falls back to the key above)
spring.ai.volcengine.embedding.api-key=xxx
# Ark base URL (optional), defaults to https://ark.cn-beijing.volces.com/api/v3/
# Both https://ark.cn-beijing.volces.com and the /api/v3 form work; ArkEmbeddingService normalizes to /api/v3/
spring.ai.volcengine.base-url=https://ark.cn-beijing.volces.com
# Debug-endpoint switch
bytedesk.debug=true
```

## Request parameters

| Parameter | Type | Required | Description |
| --- | --- | --- | --- |
| `model` | string | no | Model code, defaults to `doubao-embedding-vision-251215` |
| `instructions` | string | no | Task instruction. **Strongly recommended** to customize per business scenario; only `doubao-embedding-vision-251215`+ supports it |
| `input` | array | yes | Input items, any number of `text` / `image_url` / `video_url` mixed together |
| `input[].type` | string | yes | `text` / `image_url` / `video_url` |
| `input[].text` | string | when `type=text` | Text content |
| `input[].image_url.url` | string | when `type=image_url` | Accessible image URL or image Base64 (JPEG/PNG/GIF/WEBP/BMP/TIFF/ICO/…; < 10 MB per image, > 14 px per side, < 36 M pixels) |
| `input[].video_url.url` | string | when `type=video_url` | Video URL (`mp4` / `avi` / `mov`; < 50 MB per video) |
| `input[].video_url.fps` | float | no | Frame sampling rate, `[0.2, 5]` (251215+) |
| `input[].video_url.max_video_tokens` | int | no | Max tokens for the whole video, `[10240, 204800]` (251215+) |
| `input[].video_url.min_frame_tokens` | int | no | Min tokens per frame, `[16, 128]` (251215+) |
| `input[].video_url.max_frame_tokens` | int | no | Max tokens per frame, `[128, 640]` and `>= min_frame_tokens` (251215+) |
| `input[].video_url.min_frames` | int | no | Min sampled frames, `[5, 16]` (251215+) |
| `dimensions` | int | no | Dense vector dimension (250615+). Sparse vectors are fixed-dimension; multi-vector sub-vector columns follow this value |
| `encoding_format` | string | no | Currently only `float` |
| `sparse_embedding.type` | string | no | `enabled` / `disabled` (default). **Text-only input** (250615+) |
| `multi_embedding.type` | string | no | `enabled` / `disabled` (default). Must not be an empty object `{}` (251215+) |
| `multi_embedding.compression` | string | no | `blosc2` / `zstd`; omit to get `float[][]`, otherwise a compressed + Base64 string |

These constraints are enforced by `ArkEmbeddingService#validate` before the call. Violations raise `IllegalArgumentException` and the endpoint responds with `code=400`.

### Setting `instructions` (recommended)

The `instructions` field directly determines embedding quality. **Do not rely on the default value.** Templates (only fill in `{}`; the rest must not be modified):

| Task type | Query side | Corpus side |
| --- | --- | --- |
| Retrieval / ranking (asymmetric) | `Target_modality: {}.\nInstruction:{}\nQuery:` | `Instruction:Compress the {} into one word.\nQuery:` |
| Clustering / classification / STS (symmetric) | `Target_modality: {}.\nInstruction:{}\nQuery:` | same as query |

- `Target_modality` depends on the **Corpus modality**, not the query's own modality. Use `and` when every sample combines modalities (`text and image`), and `/` when the corpus mixes independent modalities (`text/image/video`).
- Text retrieval example: `Target_modality: text.\nInstruction:为这个句子生成表示以用于检索相关文章\nQuery:`
- Text-to-image example: `Target_modality: image.\nInstruction:根据水果名称检索匹配的图片\nQuery:`

## Response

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

> Unlike the OpenAI-style `/embeddings`, `data` is a **single object**, not an array: all input items in one request are compressed into one unified vector. `sparse_embedding` / `multi_embedding` are only present when enabled.

## Endpoints

### Multimodal (full parameters)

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

Returns `JsonResult<ArkMultimodalEmbeddingResponse>`.

### Text (convenience, one vector per text)

`POST http://127.0.0.1:9003/volcengine/embeddings/text`

```bash
curl -X POST http://127.0.0.1:9003/volcengine/embeddings/text \
  -H "Content-Type: application/json" \
  -d '{"texts":["天很蓝","海很宽"],"instructions":"Target_modality: text.\nInstruction:为这个句子生成表示以用于检索相关文章\nQuery:"}'
```

Returns `JsonResult<TextEmbeddingResponse>`:

```json
{
  "code": 200,
  "message": "success",
  "data": { "embeddings": [[-0.046875, -0.048828125]], "dimensions": 2048 }
}
```

Because the upstream API compresses a whole request into one vector, this endpoint issues one request per text and returns vectors in input order.

| Code | Meaning |
| --- | --- |
| `code=200` | Success |
| `code=400` | Request violates an official constraint (e.g. empty `input`, `sparse_embedding` with non-text input, `fps` out of range) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Ark call failed |

## Usage in code

```java
@Autowired
private ArkEmbeddingService embeddingService;

// Dense vector for a single text
List<Double> textVector = embeddingService.embedText("天很蓝",
        "Target_modality: text.\nInstruction:为这个句子生成表示以用于检索相关文章\nQuery:");

// Dense vector for an image URL / video URL
List<Double> imageVector = embeddingService.embedImage("https://example.com/a.jpg");
List<Double> videoVector = embeddingService.embedVideo("https://example.com/a.mp4");

// Full request: mixed input + sparse + multi-vector
ArkMultimodalEmbeddingRequest request = new ArkMultimodalEmbeddingRequest();
request.setInstructions("Target_modality: text and image and video.\nInstruction:Represent the mixed content for multimodal semantic retrieval\nQuery:");
request.setInput(List.of(
        ArkMultimodalEmbeddingRequest.InputItem.ofVideoUrl("https://example.com/a.mp4"),
        ArkMultimodalEmbeddingRequest.InputItem.ofImageUrl("https://example.com/a.jpg"),
        ArkMultimodalEmbeddingRequest.InputItem.ofText("视频和图片里有什么")));
request.setSparseEmbedding(ArkMultimodalEmbeddingRequest.SparseEmbedding.enabled());
request.setMultiEmbedding(ArkMultimodalEmbeddingRequest.MultiEmbedding.enabled("blosc2"));
ArkMultimodalEmbeddingResponse response = embeddingService.embed(request);

// Custom video frame sampling
ArkMultimodalEmbeddingRequest.VideoUrl videoUrl = new ArkMultimodalEmbeddingRequest.VideoUrl();
videoUrl.setFps(1.0);
videoUrl.setMaxVideoTokens(120000);
videoUrl.setMinFrameTokens(32);
videoUrl.setMaxFrameTokens(640);
videoUrl.setMinFrames(10);
List<Double> sampled = embeddingService.embedVideo("https://example.com/a.mp4", null, videoUrl);

// false when no API key is configured; useful for graceful degradation
boolean available = embeddingService.isAvailable();
```

## Implementation notes

- **Base URL normalization**: `ArkEmbeddingService#normalizeBaseUrl` appends `/api/v3` and a trailing `/`, so `https://ark.cn-beijing.volces.com` works out of the box. This is the *opposite* direction of `SpringAIVolcengineChatConfig#normalizeBaseUrl` (which strips `/api/v3` for the SDK); both accept the same user input.
- **Request serialization**: the request is serialized with the Jackson 2 `ObjectMapper` before being sent, so `@JsonInclude(NON_NULL)` is honored and `sparse_embedding` / `multi_embedding` are omitted when null (the API rejects an empty `multi_embedding: {}`).
- **Response parsing**: the raw JSON is fetched as a `String` and then deserialized with the Jackson 2 `ObjectMapper`, sidestepping the incompatibility between Spring 7's Jackson 3 `HttpMessageConverter` and this repository's Jackson 2 types (same approach as the `zhipuai/rerank` sub-package).
- **Error propagation**: invalid parameters raise `IllegalArgumentException`; a missing API key raises `IllegalStateException`; upstream failures raise `RestClientException`. The controller converts all of them into `JsonResult` error responses.
