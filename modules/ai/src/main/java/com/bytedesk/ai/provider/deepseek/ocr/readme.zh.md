# DeepSeek OCR

DeepSeek **OCR**（`POST /v1/tools/ocr`）。识别 PDF、Word、PowerPoint 文档或图片中的文字，**按页**返回结果。文件*不会*存入 Files API，也*不会*交给对话模型——如需让模型基于文档问答，请使用 [Files API](../file/readme.zh.md)（`purpose=text_recognition` 上传后引用 `file_id`）。

- 接口文档：<https://api-docs.deepseek.com/zh-cn/api/ocr/>
- 使用指南：<https://api-docs.deepseek.com/zh-cn/guides/ocr>
- 上游：`POST https://api.deepseek.com/v1/tools/ocr`（`multipart/form-data`），`Authorization: Bearer {api-key}`
- 限制：≤100 MiB（否则 `413`）、≤1000 页、上传须在 120 s 内完成且中途停顿 ≤30 s（否则 `408`）、端到端 180 s
- 计费：按识别成功的页数；客户端断开**不会**取消识别，完成的照常计费

> **字段顺序有要求。** multipart 中 `purpose` 必须排在 `file` 之前；`DeepseekOcrService` 已强制并有单测守护。通过 `RestClient` 直连 HTTP，不要切回 SDK 模型。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekOcrResponse.java` | `id` / `object`（`ocr.result`）/ `created` / `purpose` / `page_count` / `pages[]{index, text, finish_reason}` / `usage{input_tokens, output_tokens, total_tokens}` + `getPlainText()` |
| `DeepseekOcrService.java` | 校验 + multipart 调用（字段顺序）+ 解析 |
| `DeepseekOcrRestController.java` | `POST /deepseek/tools/ocr`，仅 debug 可用 |
| `package-info.java` | 包说明 |

## 配置

复用 DeepSeek 根包配置。共享的 `spring.ai.deepseek.read-timeout`（默认 `180s`）即为本接口设定；支持可选 `providerUid` 查询参数。

## 接口

| 方法 | 路径 | 请求 | 响应 |
| --- | --- | --- | --- |
| POST | `/deepseek/tools/ocr` | multipart：`file`（必填，需带文件名）、`purpose`（必填）、`providerUid`（可选） | `JsonResult<DeepseekOcrResponse>` |

### `purpose`

| 取值 | 行为 |
| --- | --- |
| `text_recognition` | 不含图片的 Word / PowerPoint 直接提取文字；其它文件逐页识别 |
| `rich_layout_recognition` | 所有文件都逐页识别（文字**和**文档里的图一起交给模型） |

### 解读结果

- `pages[].text` 是模型原始输出，**不做清理**。逐页识别的文本可能保留布局标记，如 `<｜ref｜>标题<｜/ref｜><｜box｜>[[52, 40, 948, 96]]<｜/box｜>`；坐标为 `[x1, y1, x2, y2]`，按页面宽高归一化到 0–1000，原点左上。可据此定位文字或裁切图片。
- `pages[].finish_reason`：`stop` = 该页完整；`length` = 输出达到上限，该页文本**不完整**（`isTruncated()`）。
- `usage` 仅供参考，不用于计费。

## 示例

```bash
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/ocr' \
  --form 'purpose=text_recognition' \
  --form 'file=@document.pdf'
```

## 错误

HTTP 200 + `JsonResult`：本地校验 → `code=400`；上游 → `400`（无法解析 / 格式不支持 / >1000 页）、`408`（上传过慢）、`413`（>100 MiB），带上游 `error.message`；其它异常 → `code=500`。
