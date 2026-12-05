# Moonshot Files

Moonshot **Files API** sub-package. Implements the OpenAI `/v1/files`-compatible endpoints of the Kimi open platform: upload, list, retrieve metadata, download the extracted Markdown content of a `file-extract` file, and delete.

- Upload: <https://platform.kimi.com/docs/api/files-upload>
- List: <https://platform.kimi.com/docs/api/files-list>
- Retrieve: <https://platform.kimi.com/docs/api/files-retrieve>
- Content: <https://platform.kimi.com/docs/api/files-content>
- Delete: <https://platform.kimi.com/docs/api/files-delete>
- Base URL: `https://api.moonshot.cn/v1`
- Auth: `Authorization: Bearer {api-key}`

> Limits: 100 MiB per file; the file count is bounded by the organization's total storage (10 GiB by default). Image files are no longer accepted for content extraction — use `purpose="image"` for vision. The file-parsing service is free for now but may be rate-limited at peak.

## Files

| File | Description |
| --- | --- |
| `MoonshotFileObject.java` | File DTO (`id` / `bytes` / `filename` / `purpose` / `status` / `status_details`) with purpose constants |
| `MoonshotFileListResponse.java` | List DTO (`object=list`, `data[]`) |
| `MoonshotFileDeleted.java` | Delete confirmation DTO (`id` / `object` / `deleted`) |
| `MoonshotFileService.java` | Core service: validation + multipart upload + HTTP calls + binary content download |
| `MoonshotFileRestController.java` | REST endpoints under `/moonshot/file`, only available when `bytedesk.debug=true` |
| `package-info.java` | Package description |

## Configuration

```properties
# API key (required, shared with other moonshot features). When blank the service reports itself as unavailable
spring.ai.moonshot.api-key=xxx
# Base URL (optional), defaults to https://api.moonshot.cn/v1/
# spring.ai.moonshot.base-url=https://api.moonshot.cn
# Debug endpoints switch
bytedesk.debug=true
```

## Purposes

| Purpose | Description |
| --- | --- |
| `file-extract` | Extract content from text-like files (pdf / doc / docx / txt / md / …); images are **not** supported |
| `image` | Upload an image for native vision understanding |
| `video` | Upload a video for native video understanding |
| `batch` | Upload a JSONL file for Batch API; must have a `.jsonl` extension |

## Endpoints

| Local endpoint | Upstream | Description |
| --- | --- | --- |
| `POST /moonshot/file` (multipart) | `POST /v1/files` | Upload; parts `file` and `purpose` |
| `GET /moonshot/file` | `GET /v1/files` | List files |
| `GET /moonshot/file/{fileId}` | `GET /v1/files/{file_id}` | Retrieve metadata |
| `GET /moonshot/file/{fileId}/content` | `GET /v1/files/{file_id}/content` | Download extracted Markdown (`file-extract` only), content type passed through |
| `DELETE /moonshot/file/{fileId}` | `DELETE /v1/files/{file_id}` | Delete (irreversible) |

### Upload

```bash
curl -X POST http://127.0.0.1:9003/moonshot/file \
  -F purpose="file-extract" \
  -F file="@xlnet.pdf"
```

Returns `JsonResult<MoonshotFileObject>`:

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "file_clg681objj8g9m7n4je0",
    "object": "file",
    "bytes": 761790,
    "created_at": 1700815879,
    "filename": "xlnet.pdf",
    "purpose": "file-extract",
    "status": "ready",
    "status_details": ""
  }
}
```

### Content

```bash
curl http://127.0.0.1:9003/moonshot/file/file_clg681objj8g9m7n4je0/content
```

Returns the extracted content as Markdown (`text/plain`). Bold / heading / list / table formatting is rendered as Markdown syntax; `{=html}` blocks wrapping `<!-- -->` comments may appear at list boundaries and can be stripped safely.

| Status | Description |
| --- | --- |
| `code=200` | Success |
| `code=400` | Parameter violates the official constraints (blank `file_id`, unsupported `purpose`, batch file without `.jsonl`, empty file, file over 100 MiB …) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Kimi call failed |
| `403` | `content` endpoint when debug is disabled or API key is missing (binary endpoint, no `JsonResult` wrapper) |

## Using in code

```java
@Autowired
private MoonshotFileService fileService;

// Upload a document and read its extracted Markdown
MoonshotFileObject file = fileService.upload(new FileSystemResource("xlnet.pdf"), "xlnet.pdf", "file-extract");
String markdown = fileService.contentAsString(file.getId());

// List / retrieve / delete
MoonshotFileListResponse all = fileService.list();
MoonshotFileObject meta = fileService.retrieve(file.getId());
MoonshotFileDeleted deleted = fileService.delete(file.getId());

// Unavailable (no API key) → false
boolean available = fileService.isAvailable();
```

## Implementation notes

- **Base URL**: uses `spring.ai.moonshot.base-url` normalized by `MoonshotUrlUtils` to `https://api.moonshot.cn/v1/`.
- **Version header**: this package intentionally does **not** send `kimi-api-version`, so `/v1/files` behaves as the OpenAI-compatible format (upload returns `200`, records use `status` / `status_details`, lists the whole organization). The hosted-agents package sends the version header and gets the project-scoped format instead.
- **Error propagation**: parameter errors throw `IllegalArgumentException`; missing key throws `IllegalStateException`; Kimi failures throw `RestClientException`. The controller maps all of them to `JsonResult` error responses (except the binary `content` endpoint, which uses HTTP status codes).
