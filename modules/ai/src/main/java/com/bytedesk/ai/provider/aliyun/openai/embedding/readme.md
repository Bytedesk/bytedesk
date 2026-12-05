# openai/embedding — 向量

OpenAI 兼容向量接口。

- 官方文档：<https://help.aliyun.com/zh/model-studio/compatibility-of-openai-with-dashscope>
- 规划文档：E2

## 类

| 类 | 说明 |
| --- | --- |
| `AliyunOpenaiEmbeddingService` | `POST /compatible-mode/v1/embeddings`，响应透传 |
| `AliyunOpenaiEmbeddingRequest` | 请求 DTO（`model` / `input` / `dimensions` / `encoding_format` / `providerUid`） |
| `AliyunOpenaiEmbeddingController` | REST 入口 |

## 端点

| 方法 | 路径 |
| --- | --- |
| POST | `/api/v1/aliyun/openai/embeddings` |

DashScope 原生向量见 [`../../dashscope/embedding/`](../../dashscope/embedding/readme.md)。
