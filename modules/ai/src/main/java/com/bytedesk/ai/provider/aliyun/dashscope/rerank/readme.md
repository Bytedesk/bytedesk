# dashscope/rerank — 文本重排

百炼 DashScope 原生文本重排。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/text-rerank-api>
- 规划文档：`docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md`（E5）

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeRerankService` | `POST /services/rerank/text-rerank/text-rerank`；`DashscopeRerankResponse` 透传 `output.results[]` 与 `usage` |
| `DashscopeRerankRequest` / `DashscopeRerankResponse` | 请求 / 响应 DTO |
| `DashscopeRerankController` | REST 入口 |

## 端点

| 方法 | 路径 |
| --- | --- |
| POST | `/api/v1/aliyun/dashscope/reranks` |

OpenAI 兼容重排见 [`../../openai/rerank/`](../../openai/rerank/readme.md)。
