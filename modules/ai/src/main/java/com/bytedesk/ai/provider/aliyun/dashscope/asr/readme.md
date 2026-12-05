# dashscope/asr — 语音识别

百炼 DashScope 原生语音识别：Qwen-Audio-ASR（同步 / SSE）、录音文件异步转写（Filetrans）、音频打标（Captioner）。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/speech-recognition-api-reference>
- 规划文档：`docs/plans/2026-12-02-aliyun-bailian-intent-audio-video-plan.md`（N1 / N2 / N5）

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeAsrService` / `DashscopeAsrRequest` / `DashscopeAsrResponse` | `POST /services/aigc/multimodal-generation/generation`；音频在最后一条 `user` 消息（公网 URL 或 data URI），可选上下文 `input_text` / `text`；`parameters.format` 必填；`stream=true` 走 SSE |
| `DashscopeAsrFiletransService` / `DashscopeAsrFiletransRequest` | `POST /services/audio/asr/transcription`（`X-DashScope-Async: enable`）+ `GET /tasks/{id}`；`parameters` 必传（可为空对象） |
| `DashscopeCaptionerService` / `DashscopeCaptionerRequest` | 与 Filetrans 同端点，但 `input.file_url` 单数；查询为扁平响应（`file_url` / `subtask_status` / `transcription_url`） |
| `DashscopeAudioTaskResponse` | N2 / N5 共用任务响应；`results[]`（Filetrans）与扁平字段（Captioner）均覆盖；`allSubtasksSucceeded` 派生字段判定部分失败 |
| `DashscopeAudioTaskOwnership` | 异步任务归属账本：`taskId → (providerUid, orgUid, userUid)`，跨组织 FORBIDDEN；未命中回退管理员门禁 |
| `DashscopeAsrController` | REST 入口 |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/aliyun/dashscope/asr` | N1 同步；`stream=true` 返回 SSE |
| POST | `/api/v1/aliyun/dashscope/asr/filetrans` | N2 提交（`fileUrls` 恰好 1 个） |
| GET | `/api/v1/aliyun/dashscope/asr/filetrans/tasks/{taskId}` | N2 查询（任务归属校验） |
| POST | `/api/v1/aliyun/dashscope/audio/captioner` | N5 提交 |
| GET | `/api/v1/aliyun/dashscope/audio/captioner/tasks/{taskId}` | N5 查询 |

## 约束

- `languageHints` ≤ 4；上下文 `input_text` / `text` 各 ≤ 5 条；`speakerCount` ∈ [2, 100]。
- SSE 中 `sentence_end=false` 表示该句未结束，后续事件会更新文本，消费端以最后一次为准。
- 任务归属账本为**内存态**：进程重启后丢失，查询回退到组织管理员门禁。
- 音频 URL 由上游拉取，服务端不主动请求（无 SSRF）。
