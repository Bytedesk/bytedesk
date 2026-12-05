# openai/rerank — 重排

OpenAI 兼容文本重排。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/text-rerank-api>
- 规划文档：E6

## 类

| 类 | 说明 |
| --- | --- |
| `AliyunOpenaiRerankService` | `POST /compatible-api/v1/reranks`（注意是 `compatible-api`，非 `compatible-mode`） |
| `AliyunOpenaiRerankRequest` | 请求 DTO |
| `AliyunOpenaiRerankController` | REST 入口 |

## 端点

| 方法 | 路径 |
| --- | --- |
| POST | `/api/v1/aliyun/openai/reranks` |

DashScope 原生重排见 [`../../dashscope/rerank/`](../../dashscope/rerank/readme.md)。
