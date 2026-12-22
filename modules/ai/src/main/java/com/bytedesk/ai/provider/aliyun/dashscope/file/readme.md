# dashscope/file — 文件管理

百炼 DashScope 原生文件接口：持久文件的上传 / 列表 / 详情 / 删除，以及临时上传凭证。

- 规划文档：`docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md`（E11 / E13）

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeFileService` | `POST /api/v1/files`（`X-DashScope-OssResourceResolve: enable`）、列表、详情、删除 |
| `DashscopeFileObject` / `DashscopeFileList` / `DashscopeFileUploadResult` / `DashscopeFileDeleted` | 响应 DTO |
| `DashscopeTempFileService` | 临时上传：获取凭证 → 服务端中转到 OSS → 返回 `oss://` URL（48h） |
| `DashscopeFileController` | REST 入口 |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/aliyun/dashscope/files` | 上传（multipart） |
| GET | `/api/v1/aliyun/dashscope/files` | 列表（游标分页） |
| GET | `/api/v1/aliyun/dashscope/files/{fileId}` | 详情（管理员） |
| DELETE | `/api/v1/aliyun/dashscope/files/{fileId}` | 删除（管理员） |
| POST | `/api/v1/aliyun/dashscope/files/temp` | 临时上传凭证（**默认关闭**） |

## 约束

- **临时上传默认关闭**（`spring.ai.aliyun.rest.temp-file.enabled=false`）：官方明确该接口不用于生产 / 高并发，且 policy 含临时凭据。
- 按 ID 读取 / 删除仅组织管理员可用（共享上游账号）。
- OpenAI 兼容文件接口见 [`../../openai/file/`](../../openai/file/readme.md)。
