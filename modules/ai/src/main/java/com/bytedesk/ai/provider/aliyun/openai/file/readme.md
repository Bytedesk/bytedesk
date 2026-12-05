# openai/file — 文件管理

OpenAI 兼容文件接口（`/compatible-mode/v1/files`）。

- 规划文档：E13

## 类

| 类 | 说明 |
| --- | --- |
| `AliyunOpenaiFileService` | 上传（`purpose` = `file-extract` \| `batch`）、列表（游标分页）、详情、删除 |
| `AliyunOpenaiFileController` | REST 入口 |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/aliyun/openai/files` | 上传（multipart，≤ 500MB，QPS 3） |
| GET | `/api/v1/aliyun/openai/files` | 列表（`after` / `limit` 1–2000 / `purpose` / `createBefore` / `createAfter`） |
| GET | `/api/v1/aliyun/openai/files/{fileId}` | 详情（管理员） |
| DELETE | `/api/v1/aliyun/openai/files/{fileId}` | 删除（管理员） |

DashScope 原生文件接口见 [`../../dashscope/file/`](../../dashscope/file/readme.md)。
