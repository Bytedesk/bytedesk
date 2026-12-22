# openai — OpenAI 兼容协议

`com.bytedesk.ai.provider.aliyun.openai` —— 百炼 OpenAI 兼容接口（`/compatible-mode/v1`）的 provider 层实现，按功能拆分为子包。**2026-12-03 由单包拆分**，所有 URL 路径（`/api/v1/aliyun/openai/**`）保持不变。

- 官方文档：<https://help.aliyun.com/zh/model-studio/compatibility-of-openai-with-dashscope>
- 规划文档：`docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md`（E2 / E6 / E8 / E10 / E13）、`2026-12-02-aliyun-bailian-intent-audio-video-plan.md`（P1）

## 子包

| 子包 | 说明 | 入口 |
| --- | --- | --- |
| [`common/`](common/readme.md) | 跨功能共享：baseUrl 规范化、provider 连接、异常 | — |
| [`embedding/`](embedding/readme.md) | 向量 | `/embeddings` |
| [`rerank/`](rerank/readme.md) | 重排 | `/reranks` |
| [`translation/`](translation/readme.md) | 文本翻译（Qwen-MT）、音视频翻译（LiveTranslate） | `/translations`、`/live-translations` |
| [`file/`](file/readme.md) | 文件管理 | `/files/**` |
| [`intent/`](intent/readme.md) | 意图理解（tongyi-intent-detect-v3） | `/intent` |
| [`response/`](response/readme.md) | Responses API | `/aliyun/openai/response/**`（历史路径） |
| [`springai/`](springai/readme.md) | Spring AI 集成：ChatClient 配置、结构化输出、机器人迁移 | — |

以上入口均相对 `/api/v1/aliyun/openai`，`response/` 除外。

## 与 dashscope 的关系

同一能力（向量、重排、翻译、文件）在两个协议下各有实现。请求 / 响应形态不同（例如重排路径 `/compatible-api/v1/reranks` vs `/services/rerank/...`），**不要混用**。DashScope 原生实现见 [`../dashscope/`](../dashscope/readme.zh.md)。

## 安全

所有 Controller `@PreAuthorize(LLM_PROVIDER_READ)` + `spring.ai.aliyun.rest.enabled` 门禁 + Service 层 provider 租户校验（`AliyunRestClientSupport.require`，失败关闭）。
