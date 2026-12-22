# dashscope/translation — 翻译

百炼 DashScope 原生翻译：文本翻译（Qwen-MT）与图像翻译。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-mt-api>、<https://docs.bailian.console.aliyun.com/zh/model-studio/image-translation-api>
- 规划文档：`docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md`（E7 / E9）

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeTranslationService` | `POST /services/aigc/text-generation/generation`（`translation_options` 顶层参数） |
| `DashscopeTranslationRequest` / `Response` / `Options` | 文本翻译 DTO |
| `DashscopeImageTranslationService` / `Request` | `POST /services/aigc/image2image/image-synthesis`；同步返回 `output.image_url`（24h），异步走 `GET /tasks/{id}` |
| `DashscopeTranslationController` | REST 入口 |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/aliyun/dashscope/translations` | 文本翻译 |
| POST | `/api/v1/aliyun/dashscope/image-translations` | 图像翻译 |
| POST | `/api/v1/aliyun/dashscope/image-translations/tasks` | 图像翻译（异步） |
| GET | `/api/v1/aliyun/dashscope/image-translations/tasks/{taskId}` | 任务查询（管理员） |

OpenAI 兼容文本翻译 / 音视频翻译见 [`../../openai/translation/`](../../openai/translation/readme.md)。
