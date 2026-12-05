# DeepSeek OCR

DeepSeek **OCR** (`POST /v1/tools/ocr`). Recognizes text in PDF, Word, PowerPoint documents and images, returning results **page by page**. The file is *not* stored in the Files API and is *not* handed to the chat model — for document Q&A use the [Files API](../file/readme.md) (`purpose=text_recognition` + `file_id`) instead.

- API reference: <https://api-docs.deepseek.com/zh-cn/api/ocr/>
- User guide: <https://api-docs.deepseek.com/zh-cn/guides/ocr>
- Upstream: `POST https://api.deepseek.com/v1/tools/ocr` (`multipart/form-data`), `Authorization: Bearer {api-key}`
- Limits: ≤100 MiB (else `413`), ≤1000 pages, upload must finish within 120 s with no pause >30 s (else `408`), 180 s end-to-end
- Billing: per successfully recognized page; a client disconnect does **not** cancel recognition

> **Field order matters.** `purpose` must precede `file` in the multipart body; `DeepseekOcrService` enforces it and a unit test guards it. Calls go straight to HTTP via `RestClient`; do not switch to an SDK model.

## Files

| File | Description |
| --- | --- |
| `DeepseekOcrResponse.java` | `id` / `object` (`ocr.result`) / `created` / `purpose` / `page_count` / `pages[]{index, text, finish_reason}` / `usage{input_tokens, output_tokens, total_tokens}` + `getPlainText()` |
| `DeepseekOcrService.java` | Validation + multipart HTTP (field order) + parsing |
| `DeepseekOcrRestController.java` | `POST /deepseek/tools/ocr`, debug only |
| `package-info.java` | Package description |

## Configuration

Reuses the DeepSeek root-package configuration. The shared `spring.ai.deepseek.read-timeout` (default `180s`) is sized for this endpoint; optional `providerUid` query parameter.

## Endpoint

| Method | Path | Request | Response |
| --- | --- | --- | --- |
| POST | `/deepseek/tools/ocr` | multipart: `file` (required, with filename), `purpose` (required), `providerUid` (optional) | `JsonResult<DeepseekOcrResponse>` |

### `purpose`

| Value | Behavior |
| --- | --- |
| `text_recognition` | Word / PowerPoint without images → direct text extraction; everything else → page-by-page recognition |
| `rich_layout_recognition` | All files → page-by-page recognition (text **and** images in the document) |

### Reading the result

- `pages[].text` is the model's raw output, **not cleaned**. Page-recognized text may contain layout markers such as `<｜ref｜>标题<｜/ref｜><｜box｜>[[52, 40, 948, 96]]<｜/box｜>`; coordinates are `[x1, y1, x2, y2]` normalized to 0–1000 of the page width/height, origin top-left. Use them to locate text or crop images.
- `pages[].finish_reason`: `stop` = complete page; `length` = output limit reached, the page text is **incomplete** (`isTruncated()`).
- `usage` is informational only and not used for billing.

## Example

```bash
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/ocr' \
  --form 'purpose=text_recognition' \
  --form 'file=@document.pdf'
```

## Errors

HTTP 200 + `JsonResult`: local validation → `code=400`; upstream → `400` (unparseable / unsupported format / >1000 pages), `408` (upload too slow), `413` (>100 MiB) with the upstream `error.message`; unexpected → `code=500`.
