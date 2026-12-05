# Moonshot Batch

Moonshot **Batch API** sub-package. Implements the OpenAI `/v1/batches`-compatible endpoints of the Kimi open platform for asynchronous, lower-priced bulk inference: create a batch from a `purpose="batch"` JSONL file, list batches, retrieve status / progress, and cancel.

- Create: <https://platform.kimi.com/docs/api/batch-create>
- List: <https://platform.kimi.com/docs/api/batch-list>
- Retrieve: <https://platform.kimi.com/docs/api/batch-retrieve>
- Cancel: <https://platform.kimi.com/docs/api/batch-cancel>
- Guide: <https://platform.kimi.com/docs/guide/use-batch-api>
- Base URL: `https://api.moonshot.cn/v1`
- Auth: `Authorization: Bearer {api-key}`

> Differences from OpenAI Batch: `completion_window` is **required** and takes a semantic form such as `24h` / `1d` / `3d` (min `12h`, max `7d`). The list response has `has_more` but no `first_id` / `last_id`; paginate with the last `batch.id` as `after`.

## Files

| File | Description |
| --- | --- |
| `MoonshotBatchCreateRequest.java` | Create request DTO (`input_file_id` / `endpoint` / `completion_window` / `metadata`) |
| `MoonshotBatch.java` | Batch DTO with status constants (`validating` → `in_progress` → `finalizing` → `completed` …), `request_counts`, timestamps, `isTerminal()` |
| `MoonshotBatchListResponse.java` | List DTO (`object=list`, `data[]`, `has_more`) |
| `MoonshotBatchService.java` | Core service: validation + HTTP calls |
| `MoonshotBatchRestController.java` | REST endpoints under `/moonshot/batch`, only available when `bytedesk.debug=true` |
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

## Limits

| Item | Rule |
| --- | --- |
| Input file format | Must be `.jsonl`, uploaded with `purpose="batch"` (enforced by the files package) |
| File size | Non-empty, max 100 MB |
| Org file quota | At most 1000 batch-type files per organization |
| Model consistency | All requests in one batch must use the same model |
| `custom_id` | Must be unique within the file |
| Model access | The model must exist and be accessible to the user |

## Endpoints

| Local endpoint | Upstream | Description |
| --- | --- | --- |
| `POST /moonshot/batch` | `POST /v1/batches` | Create |
| `GET /moonshot/batch?after=&limit=` | `GET /v1/batches` | List (default `limit=20`) |
| `GET /moonshot/batch/{batchId}` | `GET /v1/batches/{batch_id}` | Retrieve |
| `POST /moonshot/batch/{batchId}/cancel` | `POST /v1/batches/{batch_id}/cancel` | Cancel |

### Create

```bash
curl -X POST http://127.0.0.1:9003/moonshot/batch \
  -H "Content-Type: application/json" \
  -d '{"input_file_id":"file_xxx","endpoint":"/v1/chat/completions","completion_window":"24h"}'
```

Returns `JsonResult<MoonshotBatch>`:

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "batch_xxx",
    "object": "batch",
    "endpoint": "/v1/chat/completions",
    "input_file_id": "file_xxx",
    "completion_window": "24h",
    "status": "validating",
    "output_file_id": null,
    "error_file_id": null,
    "created_at": 1711475054,
    "request_counts": { "completed": 0, "failed": 0, "total": 100 },
    "metadata": null
  }
}
```

### Status flow

`validating` (validating) → `failed` (validation failed) | `in_progress` → `finalizing` → `completed`; or `cancelling` → `cancelled`; or `expired`.

| Status | Description |
| --- | --- |
| `code=200` | Success |
| `code=400` | Parameter violates the official constraints (blank `input_file_id`, unsupported `endpoint`, missing / malformed `completion_window`, window outside `12h–7d`, too many / oversized `metadata` entries, non-positive `limit` …) |
| `code=500` | `bytedesk.debug` disabled, API key missing, or the Kimi call failed |

## Using in code

```java
@Autowired
private MoonshotBatchService batchService;
@Autowired
private MoonshotFileService fileService;

// Upload the JSONL and create a batch with the default 24h window
MoonshotFileObject input = fileService.upload(new ByteArrayResource(lines.getBytes()), "requests.jsonl", "batch");
MoonshotBatch batch = batchService.create(input.getId());

// Poll until terminal
while (!batch.isTerminal()) {
    Thread.sleep(30_000);
    batch = batchService.retrieve(batch.getId());
}
if (batch.isCompleted() && batch.getOutputFileId() != null) {
    String resultJsonl = fileService.contentAsString(batch.getOutputFileId());
}

// List / cancel
MoonshotBatchListResponse page = batchService.list(null, 20);
MoonshotBatch cancelling = batchService.cancel(batch.getId());

// Unavailable (no API key) → false
boolean available = batchService.isAvailable();
```

## Implementation notes

- **Base URL**: uses `spring.ai.moonshot.base-url` normalized by `MoonshotUrlUtils` to `https://api.moonshot.cn/v1/`.
- **Validation**: `completion_window` is checked locally against the `^[0-9]+[hd]$` pattern and converted to hours so `6h` / `8d` are rejected before hitting the API. `endpoint` defaults to `/v1/chat/completions` when omitted; any other value is rejected.
- **Error propagation**: parameter errors throw `IllegalArgumentException`; missing key throws `IllegalStateException`; Kimi failures throw `RestClientException`. The controller maps all of them to `JsonResult` error responses.
