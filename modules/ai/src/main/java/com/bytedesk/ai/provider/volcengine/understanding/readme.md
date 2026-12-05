# Volcengine Ark Multimodal Understanding

Volcengine Ark **multimodal understanding** sub-package. It sends image / video / PDF document / audio inputs (in any mix) to a vision-capable model and returns the analyzed text, via the Ark **Responses API** (`POST /api/v3/responses`). File-ID based input is supported; upload / retrieve / list / delete live in the sibling `../file` package (**Files API**, `/api/v3/files`).

- Image: <https://console.volcengine.com/ark/region:cn-beijing/docs/image-understanding>
- Video: <https://console.volcengine.com/ark/region:cn-beijing/docs/video-understanding>
- Document: <https://console.volcengine.com/ark/region:cn-beijing/docs/document-understanding>
- Audio: <https://console.volcengine.com/ark/region:cn-beijing/docs/audio-understanding>
- Auth: `Authorization: Bearer {api-key}`

> Built on the official SDK (`com.volcengine:ark-runtime`), routed through the repo's `ArkServiceFactory` (the stock `ArkService` cannot load under this repo's Jackson 2.21 — see that class).

## Files

| File | Description |
| --- | --- |
| `ArkUnderstandingRequest.java` | Request DTO: `model`, `prompt`, `instructions`, `max_output_tokens`, `temperature`, `top_p`, and `images` / `videos` / `documents` / `audios` lists of `MediaInput` (`url` or `file_id`, plus `detail` / `fps` / `filename`) |
| `ArkUnderstandingResponse.java` | Result DTO: `text` (merged `output_text`), `reasoning_content` (merged `reasoning_text`), `status`, `usage` |
| `ArkUnderstandingService.java` | Core service: builds the SDK `ResponsesRequest` per modality, executes, extracts text |
| `ArkUnderstandingRestController.java` | Debug endpoints under `/volcengine/understanding/*`, only available when `bytedesk.debug=true`. Files API endpoints (`/volcengine/files*`) are provided by `ArkFileController` in `../file` |
| `package-info.java` | Package description |

## Configuration

Reuses the volcengine root-package configuration; no new properties are required:

```properties
# API key (required). When blank the service reports itself as unavailable
spring.ai.volcengine.api-key=xxx
# Ark base URL (optional), defaults to https://ark.cn-beijing.volces.com
# Both the bare host and the /api/v3 form work (normalized the same way as the chat config)
spring.ai.volcengine.base-url=https://ark.cn-beijing.volces.com
# Debug-endpoint switch
bytedesk.debug=true
```

## Input sources and limits

| Source | Image | Video | Document (PDF) | Audio |
| --- | --- | --- | --- | --- |
| Files API `file_id` (recommended) | ≤ 512 MB | ≤ 512 MB (TOS: ≤ 2 GB) | ≤ 512 MB | ≤ 512 MB, no duration limit on upload |
| Base64 data URL (`data:{mime};base64,...`) | < 10 MB | < 50 MB | < 50 MB (`filename` required) | < 25 MB, ≤ 120 min |
| Public URL | < 10 MB | < 50 MB | < 50 MB | < 25 MB, ≤ 120 min |

Request body must stay under 64 MB for Base64. A single request's total audio duration is ≤ 120 minutes.

### Content item shapes (Responses API)

| Modality | Shape |
| --- | --- |
| Image | `{"type":"input_image","image_url"|"file_id","detail"?: auto/low/high/xhigh}` |
| Video | `{"type":"input_video","video_url"|"file_id","fps"?: number}` |
| Document | `{"type":"input_file","file_data" (data URL) \| "file_url" (public) \| "file_id","filename"?}` |
| Audio | `{"type":"input_audio","audio_url"|"file_id"}` |

`ArkUnderstandingService` picks `file_data` vs `file_url` automatically for documents based on whether the URL starts with `data:`.

## Endpoints

### Understanding

| Endpoint | Required input |
| --- | --- |
| `POST /volcengine/understanding` | any mix of images / videos / documents / audios |
| `POST /volcengine/understanding/image` | `images` |
| `POST /volcengine/understanding/video` | `videos` |
| `POST /volcengine/understanding/document` | `documents` |
| `POST /volcengine/understanding/audio` | `audios` |

All take the same `ArkUnderstandingRequest` body. Example (image, matches the official doc):

```bash
curl -X POST http://127.0.0.1:9003/volcengine/understanding/image \
  -H "Content-Type: application/json" \
  -d '{
    "model": "doubao-seed-2-1-pro-260915",
    "prompt": "根据图片，表格中列出了多少颗行星，地球位于哪一行？",
    "images": [{"url": "https://arkdocs.tos-cn-beijing.volces.com/images/advanced-usage/planet_comparison.png"}]
  }'
```

Returns `JsonResult<ArkUnderstandingResponse>`:

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "resp-123",
    "model": "doubao-seed-2-1-pro-260915",
    "status": "completed",
    "text": "表格中列出了 8 颗行星，地球位于第三行。",
    "usage": { "input_tokens": 125, "output_tokens": 30, "total_tokens": 155 }
  }
}
```

### Files API (recommended for large files)

Provided by `ArkFileController` / `ArkFileService` in `../file` — see that package for the full endpoint table and parameters. Typical flow:

```bash
# 1. upload a video (with frame-sampling preprocessing)
curl -X POST http://127.0.0.1:9003/volcengine/files \
  -F 'purpose=user_data' \
  -F 'file=@/path/demo.mp4'

# 2. wait for status=active
curl http://127.0.0.1:9003/volcengine/files/file-xxxx/wait

# 3. use the file_id
curl -X POST http://127.0.0.1:9003/volcengine/understanding/video \
  -H "Content-Type: application/json" \
  -d '{"prompt":"描述视频中人物的动作","videos":[{"file_id":"file-xxxx"}]}'
```

| Code | Meaning |
| --- | --- |
| `code=200` | Success |
| `code=400` | Request violates a constraint (no `prompt`, no media, `url`/`file_id` both missing, bad `detail`, Base64 document without `filename`) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Ark call failed (message includes the Ark error code) |

## Usage in code

```java
@Autowired
private ArkUnderstandingService understandingService;

// Image
ArkUnderstandingResponse r = understandingService.understandImage("https://x/a.png", "描述这张图片");

// Video with frame sampling
r = understandingService.understandVideo("https://x/demo.mp4", 1.0, "描述视频中人物的动作");

// PDF via data URL (filename required)
r = understandingService.understandDocument("data:application/pdf;base64,AAA", "demo.pdf", "按段落给出文字内容");

// Audio
r = understandingService.understandAudio("https://x/demo.mp3", "转写这段音频");

// Mixed input in one request
ArkUnderstandingRequest req = ArkUnderstandingRequest.builder()
        .prompt("视频和图片里有什么")
        .images(List.of(MediaInput.ofImage("https://x/a.jpg", "high")))
        .videos(List.of(MediaInput.ofVideo("https://x/a.mp4", 1.0)))
        .documents(List.of(MediaInput.ofDocument("https://x/a.pdf", "a.pdf")))
        .audios(List.of(MediaInput.ofUrl("https://x/a.mp3")))
        .instructions("请用中文回答")
        .maxOutputTokens(300L)
        .build();
r = understandingService.understand(req);

// Upload a file via ArkFileService (../file package), wait for active, then use file_id
@Autowired
private ArkFileService fileService;

ArkFileObject f = fileService.upload(Files.readAllBytes(Path.of("/path/demo.mp4")), "demo.mp4", "video/mp4");
f = fileService.waitUntilActive(f.getId(), 60000, 2000);
r = understandingService.understand(ArkUnderstandingRequest.builder().prompt("p").videos(List.of(MediaInput.ofFileId(f.getId()))).build());

// false when no API key is configured; useful for graceful degradation
boolean available = understandingService.isAvailable();
```

## Implementation notes

- **SDK types, not hand-rolled JSON**: the request is a SDK `ResponsesRequest` so serialization is handled by `ArkServiceFactory.defaultObjectMapper()` (same converter Retrofit uses in production). Verified shapes: `input[0] = {type:"message", role:"user", content:[input_text, input_image, …]}`; `data:` documents go to `file_data` with `filename`, public URLs to `file_url`.
- **Error propagation**: invalid parameters raise `IllegalArgumentException`; a missing API key raises `IllegalStateException`; upstream failures raise `ArkHttpException` (with `statusCode` / `requestId`). The controller converts all of them into `JsonResult` error responses.
