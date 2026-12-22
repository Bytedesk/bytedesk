# 阿里云百炼 Provider 层

`com.bytedesk.ai.provider.aliyun` —— 阿里云百炼（DashScope）的通用 REST / WebSocket 代理层。按**协议**分包：DashScope 原生接口放 `dashscope/`，OpenAI 兼容接口（`/compatible-mode/v1`）放 `openai/`。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/>
- 规划文档：[`docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md`](../../../../../../../../../../docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md)（向量 / 重排 / 翻译 / 文件 / 模型 / 账单）、[`2026-12-02-aliyun-bailian-intent-audio-video-plan.md`](../../../../../../../../../../docs/plans/2026-12-02-aliyun-bailian-intent-audio-video-plan.md)（意图 / 音视频）

## 目录

| 包 | 说明 |
| --- | --- |
| [`dashscope/`](dashscope/readme.zh.md) | DashScope 原生协议（`/api/v1/...`） |
| [`dashscope/asr/`](dashscope/asr/readme.md) | 语音识别：Qwen-Audio-ASR、Filetrans、Captioner |
| [`dashscope/chat/`](dashscope/chat/readme.md) | 文本对话（Spring AI `ChatClient` 链路） |
| [`dashscope/decision/`](dashscope/decision/readme.decision.zh.md) | 决策模型（TypeSafe System One 协议） |
| [`dashscope/embedding/`](dashscope/embedding/readme.md) | 文本 / 多模态向量、批量向量 |
| [`dashscope/file/`](dashscope/file/readme.md) | 文件管理、临时上传 |
| [`dashscope/model/`](dashscope/model/readme.md) | 模型列表、限流、授权 |
| [`dashscope/rerank/`](dashscope/rerank/readme.md) | 文本重排 |
| [`dashscope/realtime/`](dashscope/realtime/readme.md) | 实时：WS 桥接 / WebRTC SDP / AOQ 凭证 |
| [`dashscope/tool/`](dashscope/tool/readme.md) | 工具调用（Function Calling） |
| [`dashscope/translation/`](dashscope/translation/readme.md) | 文本翻译、图像翻译 |
| [`dashscope/tts/`](dashscope/tts/readme.md) | 语音合成（TTS / CosyVoice）、音频生成 |
| [`openai/`](openai/readme.md) | OpenAI 兼容协议（`/compatible-mode/v1`） |
| [`openai/common/`](openai/common/readme.md) | 共享：baseUrl 规范化、provider 连接、异常 |
| [`openai/embedding/`](openai/embedding/readme.md) | 向量 |
| [`openai/file/`](openai/file/readme.md) | 文件管理 |
| [`openai/intent/`](openai/intent/readme.md) | 意图理解 |
| [`openai/rerank/`](openai/rerank/readme.md) | 重排 |
| [`openai/response/`](openai/response/readme.md) | Responses API |
| [`openai/springai/`](openai/springai/readme.md) | Spring AI 集成：ChatClient 配置、机器人迁移 |
| [`openai/translation/`](openai/translation/readme.md) | 文本翻译、音视频翻译 |
| [`realtime/`](realtime/readme.md) | Realtime 共享基础设施（票据、URL、账本、控制事件校验） |
| [`billing/`](billing/readme.md) | 账单（占位） |

## 顶层共享类

| 类 | 说明 |
| --- | --- |
| `AliyunRestClientSupport` | provider 失败关闭 + 租户校验 + RestClient（禁自动重试） |
| `AliyunProviderException` / `AliyunHttpErrors` | 统一错误类型与上游错误映射 |
| `AliyunSseSupport` | SSE 转发（DASHSCOPE / OPENAI 两种变体） |
| `AliyunAdminAccess` | 共享上游账号下按 ID 操作资源的管理员门禁 |
| `AliyunControllerSupport` | Controller 共用的开关与错误映射 |

## 安全边界

- 所有扩展接口**默认关闭**（`spring.ai.aliyun.rest.enabled=false`），位于受认证保护的 `/api/v1/aliyun/**`，要求 `LLM_PROVIDER_READ` 权限。
- 指定 `providerUid` 时 provider 必须存在、启用、类型匹配且属于当前租户，否则**失败关闭**（不回退）；未指定时仅在 `spring.ai.aliyun.rest.allow-global=true` 才允许全局配置。
- 异步任务 / 文件按 ID 查询：组织管理员门禁；音视频异步任务另有内存态归属账本。
- Realtime WS 握手仅接受一次性票据（见 `realtime/`），不接受长期 JWT 或查询参数令牌。
