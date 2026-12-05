# DeepSeek 文件

DeepSeek **Files API** 子包：上传 / 列出 / 查询 / 删除文件。返回的 `file_id`（`file-api-...`）可在对话补全请求中引用（图片、纯文本、表格、电子书），或用于文档解析。

- 接口文档：[上传文件](https://api-docs.deepseek.com/zh-cn/api/create-file/)、[列出文件](https://api-docs.deepseek.com/zh-cn/api/list-files/)、[查询文件](https://api-docs.deepseek.com/zh-cn/api/retrieve-file/)、[删除文件](https://api-docs.deepseek.com/zh-cn/api/delete-file/)
- 使用指南：<https://api-docs.deepseek.com/zh-cn/guides/files_api>
- 上游接口：`POST /files`、`GET /files`、`GET /files/{file_id}`、`DELETE /files/{file_id}`，服务地址 `https://api.deepseek.com`
- 鉴权：`Authorization: Bearer {api-key}`

> 本包通过 `RestClient` 直调开放平台。`spring-ai-deepseek` 只覆盖 Chat Completions，Files 与其它工具接口必须直连 HTTP，不要切回 SDK 模型。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekFileObject.java` | 文件对象：`id` / `object` / `bytes` / `created_at` / `filename` / `purpose` / `expires_at`（仅设置了有效期时出现） |
| `DeepseekFileListResponse.java` | 游标分页列表：`object` / `data[]` / `first_id` / `last_id` / `has_more` |
| `DeepseekFileDeletedResponse.java` | 删除结果：`id` / `object` / `deleted` |
| `DeepseekFileService.java` | 核心服务：参数校验 + multipart 调用（字段顺序）+ 响应解析 |
| `DeepseekFileRestController.java` | REST 接口 `/deepseek/files`，仅 `bytedesk.debug=true` 时可用 |
| `package-info.java` | 包说明 |

## 配置

复用 DeepSeek 根包配置，无需新增属性：

```properties
# API Key（必填），为空时接口不可用
spring.ai.deepseek.api-key=sk-xxx
# 服务地址（可选），默认 https://api.deepseek.com
# 误填的 /v1、/beta、/anthropic 尾段会被 DeepseekUrlUtils 剥离，各接口自行拼接路径
spring.ai.deepseek.base-url=https://api.deepseek.com
# 调试接口开关
bytedesk.debug=true
```

每个接口都接受可选 `providerUid` 查询参数，用于指定后台（`bytedesk_ai_provider`）配置的 `deepseek` 类型 provider，替代全局 api-key。

## 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/deepseek/files`（multipart `file` + `purpose` [+ `expires_after_seconds`] [+ `providerUid`]） | 上传 |
| GET | `/deepseek/files?after=&limit=&order=&purpose=` | 列表（游标分页，`limit` 1~1000 默认 1000，`order` asc/desc） |
| GET | `/deepseek/files/{fileId}` | 查询 |
| DELETE | `/deepseek/files/{fileId}` | 删除 |

### 上传参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `file` | binary | 是 | 图片 ≤64 MiB（JPEG/PNG/GIF/WebP）；PDF/Word/PPT ≤100 MiB；纯文本 / XLSX / EPUB / MOBI ≤32 MiB |
| `purpose` | string | 是 | `user_data`（对话中引用）、`text_recognition`（只解析文字）、`rich_layout_recognition`（图文混排） |
| `expires_after_seconds` | integer | 否 | 3600~2592000；不传则永久有效 |
| `providerUid` | string | 否 | 后台配置的 provider uid |

> **字段顺序有要求。** 上传文档时官方要求 multipart 中 `purpose` 必须排在 `file` **之前**，否则返回 `400`。`DeepseekFileService` 按 `purpose` → `expires_after[anchor]`/`[seconds]` → `file` 的顺序添加，并有单测守护。

## 示例

```bash
# 上传图片用于对话
curl --request POST 'http://127.0.0.1:9003/deepseek/files' \
  --form 'purpose=user_data' \
  --form 'file=@image.jpg'

# 上传 1 小时后过期的 PDF
curl --request POST 'http://127.0.0.1:9003/deepseek/files' \
  --form 'purpose=text_recognition' \
  --form 'expires_after_seconds=3600' \
  --form 'file=@contract.pdf'

# 列出最新 20 个图片文件
curl 'http://127.0.0.1:9003/deepseek/files?limit=20&order=desc&purpose=user_data'

# 查询 / 删除
curl 'http://127.0.0.1:9003/deepseek/files/file-api-abc'
curl --request DELETE 'http://127.0.0.1:9003/deepseek/files/file-api-abc'
```

## 错误

响应始终为 HTTP 200 + `JsonResult`：参数错误 → `code=400`；上游 DeepSeek 错误 → 透传其 HTTP 状态码（`401` 鉴权、`402` 余额、`413` 过大、`429` 限速等）及上游 `error.message`；其它异常 → `code=500`。
