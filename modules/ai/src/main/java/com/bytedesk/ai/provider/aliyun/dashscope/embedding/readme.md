# dashscope/embedding — 向量

百炼 DashScope 原生向量接口：文本向量、批量向量（异步）、多模态向量（文本 / 图像 / 视频）。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/text-embedding-synchronous-api>、<https://docs.bailian.console.aliyun.com/zh/model-studio/text-embedding-batch-api>、<https://docs.bailian.console.aliyun.com/zh/model-studio/multimodal-embedding-api-reference>
- 规划文档：`docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md`（E1 / E3 / E4）

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeTextEmbeddingService` / `Request` / `Response` | `POST /services/embeddings/text-embedding/text-embedding`，支持 `output_type=sparse / dense&sparse` |
| `DashscopeTextEmbeddingBatchService` / `BatchRequest` | 批量向量（`X-DashScope-Async`），结果 URL 24h 有效 |
| `DashscopeMultimodalEmbeddingService` / `Request` / `Response` | `POST /services/embeddings/multimodal-embedding/multimodal-embedding` |
| `DashscopeTaskResponse` | 异步任务响应（批量向量 / 图像翻译共用） |
| `DashScopeEmbeddingModel` / `DashScopeEmbeddingOptions` / `DashscopeEmbeddingConfig` | Spring AI `EmbeddingModel` 适配 |
| `DashscopeEmbeddingRestController` | REST 入口 |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/aliyun/dashscope/embeddings` | 文本向量 |
| POST | `/api/v1/aliyun/dashscope/embeddings/tasks` | 批量向量（异步） |
| GET | `/api/v1/aliyun/dashscope/embeddings/tasks/{taskId}` | 批量任务查询（管理员） |
| POST | `/api/v1/aliyun/dashscope/multimodal-embeddings` | 多模态向量 |

## 约束

- 多模态向量中的图片 / 视频 URL 由上游拉取，服务端不主动请求（无 SSRF）。
- OpenAI 兼容向量接口见 [`../../openai/embedding/`](../../openai/embedding/readme.md)。
