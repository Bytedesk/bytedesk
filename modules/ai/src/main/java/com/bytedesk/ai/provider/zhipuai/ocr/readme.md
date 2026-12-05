# Zhipuai OCR

Zhipuai **OCR service** sub-package. Uploads an image and calls the OCR endpoint for text recognition. Currently supports **handwriting recognition** (`tool_type=hand_write`) and returns per-line text, bounding boxes, and optional confidence for 20+ languages (Chinese, English, Japanese, Korean, French, ...). Typical use cases include handwritten-manuscript parsing, document digitization, and text extraction from images.

- API reference: <https://docs.bigmodel.cn/api-reference/工具-api/ocr-服务>
- User guide: <https://docs.bigmodel.cn/cn/guide/tools/zhipu-ocr>
- Endpoint: `POST https://open.bigmodel.cn/api/paas/v4/files/ocr` (`multipart/form-data`)
- Auth: `Authorization: Bearer {api-key}`

> The `HandwritingOcrUploadReq` in z-ai-sdk (0.3.5) only accepts a **local file path** (it does `new File(path)` and checks existence), so it cannot take an in-memory upload stream. This package therefore bypasses the SDK and forwards the bytes straight to the open platform via `RestClient` multipart, without touching disk.

## Files

| File | Description |
| --- | --- |
| `ZhipuaiOcrResponse.java` | Response DTO with `task_id` / `status` / `words_result_num` / `words_result[]` (`location` / `words` / `probability`), plus a `getPlainText()` helper |
| `ZhipuaiOcrService.java` | Core service: validation + multipart HTTP call + response deserialization, with language / extension / size constants |
| `ZhipuaiOcrRestController.java` | REST endpoint `POST /zhipuai/ocr`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

> The request is a multipart form rather than JSON, so there is no separate request DTO; the controller receives the form fields directly and forwards them.

## Configuration

Reuses the zhipuai root-package configuration; no new properties are required:

```properties
# API key (required). When blank the service reports itself as unavailable
spring.ai.zhipuai.api-key=xxx
# Open-platform base URL (optional), defaults to https://open.bigmodel.cn/api/paas/v4/
# You may also use https://open.bigmodel.cn/api/paas; ZhipuaiUrlUtils normalizes it to the /v4/ form
spring.ai.zhipuai.base-url=https://open.bigmodel.cn/api/paas
# Debug-endpoint switch
bytedesk.debug=true
```

## Request parameters

| Parameter | Type | Required | Description |
| --- | --- | --- | --- |
| `file` | file | yes | Image file, PNG / JPG / JPEG / BMP, max **8M** |
| `tool_type` | string | yes | Tool type, fixed to `hand_write` (handwriting recognition) |
| `language_type` | string | no | Language / recognition model, default `CHN_ENG` (Chinese + English); `AUTO` for auto-detect; also `ENG, JAP, KOR, FRE, SPA, POR, GER, ITA, RUS, DAN, DUT, MAL, SWE, IND, POL, ROM, TUR, GRE, HUN, THA, VIE, ARA, HIN` |
| `probability` | boolean | no | Return per-line confidence, default `false` |

These constraints are enforced by `ZhipuaiOcrService#validate` before the call. Violations raise `IllegalArgumentException` and the endpoint responds with `code=400`.

## Response

```json
{
  "task_id": "ce2641ced3e34e67b47f3b0feeb25aee",
  "message": "成功",
  "status": "succeeded",
  "words_result_num": 1,
  "words_result": [
    {
      "location": { "left": 79, "top": 122, "width": 1483, "height": 182 },
      "words": "你好,世界!",
      "probability": { "average": 0.7320847511, "variance": 0.08768635988, "min": 0.3193874359 }
    }
  ]
}
```

- `status`: `succeeded` / `failed`; use `response.isSucceeded()`
- `location`: top-left corner of the bounding box plus width/height (pixels)
- `probability`: only returned when `probability=true`; per-line average / variance / min confidence

## Endpoint

### OCR

`POST http://127.0.0.1:9003/zhipuai/ocr` (`multipart/form-data`)

```bash
curl --location --request POST 'http://127.0.0.1:9003/zhipuai/ocr' \
  --form 'file=@example.png' \
  --form 'tool_type=hand_write' \
  --form 'language_type=CHN_ENG' \
  --form 'probability=true'
```

Returns `JsonResult<ZhipuaiOcrResponse>`:

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "task_id": "ce2641ced3e34e67b47f3b0feeb25aee",
    "status": "succeeded",
    "message": "成功",
    "words_result_num": 1,
    "words_result": [
      { "location": { "left": 79, "top": 122, "width": 1483, "height": 182 }, "words": "你好,世界!" }
    ]
  }
}
```

| Code | Meaning |
| --- | --- |
| `code=200` | Success |
| `code=400` | Request violates an official constraint (e.g. empty file / over 8M, unsupported extension, `tool_type` not `hand_write`, `language_type` not in the whitelist) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Zhipuai call failed |

## Usage in code

```java
@Autowired
private ZhipuaiOcrService ocrService;

// MultipartFile: wrap as ByteArrayResource (no temp file)
MultipartFile file = ...;
ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
    @Override
    public String getFilename() {
        return file.getOriginalFilename();
    }
};

// Full request
ZhipuaiOcrResponse response = ocrService.recognize(
        resource, file.getOriginalFilename(),
        ZhipuaiOcrService.TOOL_TYPE_HAND_WRITE,   // fixed
        ZhipuaiOcrService.LANGUAGE_CHN_ENG,       // optional, default CHN_ENG
        true);                                     // optional, return confidence

// Convenience overload: handwriting, Chinese + English, no confidence
ZhipuaiOcrResponse simple = ocrService.recognize(resource, file.getOriginalFilename());

// Joined plain text (lines separated by \n)
String text = simple.getPlainText();

// Local file: FileSystemResource works as well
ZhipuaiOcrResponse fromDisk = ocrService.recognize(
        new FileSystemResource("/tmp/handwritten.png"), "handwritten.png");

// false when no API key is configured; useful for graceful degradation
boolean available = ocrService.isAvailable();
```

## Implementation notes

- **Base URL normalization**: reuses the root-package `ZhipuaiUrlUtils#normalizeBaseUrl`, which appends `/v4` and a trailing `/`, so the commonly used `https://open.bigmodel.cn/api/paas` works out of the box.
- **Multipart forwarding**: builds `multipart/form-data` with `MultipartBodyBuilder`; the `file` part is passed as a `Resource`, so uploaded bytes never hit a temp file.
- **Response parsing**: the raw JSON is fetched as a `String` and then deserialized with the Jackson 2 `ObjectMapper`, sidestepping the incompatibility between Spring 7's Jackson 3 `HttpMessageConverter` and this repository's Jackson 2 types (same approach as the `managedagent`, `rerank`, and `websearch` sub-packages).
- **Error propagation**: invalid parameters raise `IllegalArgumentException`; a missing API key raises `IllegalStateException`; upstream failures raise `RestClientException`. The controller converts all of them into `JsonResult` error responses.
- **Billing**: charged per recognized page; currently single page per request (¥0.01 / call).
