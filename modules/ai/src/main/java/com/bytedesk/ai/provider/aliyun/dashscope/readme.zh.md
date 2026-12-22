# 阿里云百炼 DashScope 原生协议

`com.bytedesk.ai.provider.aliyun.dashscope` —— 百炼 DashScope 原生 HTTP 接口（`https://dashscope.aliyuncs.com/api/v1/...` 或业务空间专属域名）的 REST 代理。

- 官方 API 参考：<https://help.aliyun.com/zh/model-studio/developer-reference/>
- 规划文档：`docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md`

## 子包

| 子包 | 说明 | 入口 |
| --- | --- | --- |
| [`asr/`](asr/readme.md) | 语音识别：Qwen-Audio-ASR（同步 + SSE）、Filetrans 异步转写、Captioner 音频打标 | `/api/v1/aliyun/dashscope/asr`、`/asr/filetrans[/tasks/{id}]`、`/audio/captioner[/tasks/{id}]` |
| [`chat/`](chat/readme.md) | 文本对话：Spring AI `ChatClient` 链路、`DashScopeChatModel` 适配、观测 | `/chat/*`、`/dashscope` |
| [`decision/`](decision/readme.decision.zh.md) | 决策模型（TypeSafe System One 协议，不生成文本） | `/dashscope/decision`、`/noul` |
| [`embedding/`](embedding/readme.md) | 文本向量、批量向量（异步）、多模态向量（文本 / 图像 / 视频） | `/api/v1/aliyun/dashscope/embeddings[...]`、`/multimodal-embeddings` |
| [`file/`](file/readme.md) | 文件上传 / 列表 / 详情 / 删除；临时上传凭证（默认关闭） | `/api/v1/aliyun/dashscope/files[/{fileId}]`、`/files/temp` |
| [`model/`](model/readme.md) | 模型列表、限流（QPM / TPM）、业务空间模型授权 | `/api/v1/aliyun/dashscope/models[/{limits\|permissions}]` |
| [`rerank/`](rerank/readme.md) | 文本重排 | `/api/v1/aliyun/dashscope/reranks` |
| [`realtime/`](realtime/readme.md) | 实时：WS 桥接、WebRTC SDP 转发、AOQ 连接凭证 | `/api/v1/aliyun/dashscope/realtime/{ws-ticket,sdp,aoq-token}`、`WS /ws/aliyun/realtime` |
| [`tool/`](tool/readme.md) | Function Calling 示例服务（天气 / 时间 / 闹钟 / 数学） | — |
| [`translation/`](translation/readme.md) | 文本翻译（Qwen-MT）、图像翻译（同步 / 异步） | `/api/v1/aliyun/dashscope/translations`、`/image-translations[/tasks/{id}]` |
| [`tts/`](tts/readme.md) | 语音合成（Qwen-Audio-TTS / CosyVoice）、音频生成（tts-next） | `/api/v1/aliyun/dashscope/tts`、`/audio/generations` |

## 顶层类

| 类 | 说明 |
| --- | --- |
| `DashScopeBaseUrlSupport` | provider `baseUrl` 规范化（统一到 `/api/v1`，兼容业务空间专属域名与共享域名） |
| `DashscopeRestController` / `DashscopeRestService` | 低层 DashScope HTTP 代理（deployments / 通用 GET） |
| `DashscopeService` | 文本生成（非 Spring AI 链路）的通用调用 |
| `DashscopeTasks` | 异步任务查询 `GET /api/v1/tasks/{task_id}`（向量批量 / 图像翻译共用） |

## OpenAI 兼容接口

百炼同时提供 OpenAI 兼容协议（`/compatible-mode/v1`），对应实现见 [`../openai/`](../openai/readme.md)。同一能力（如重排、翻译、文件）在两个协议下各有实现，**不要混用**请求 / 响应形态。
