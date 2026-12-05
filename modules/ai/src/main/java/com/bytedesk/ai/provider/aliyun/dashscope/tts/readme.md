# dashscope/tts — 语音合成与音频生成

百炼 DashScope 原生语音合成（Qwen-Audio-TTS / CosyVoice）与音频生成（tts-next）。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/speech-synthesis-api-reference>、<https://docs.bailian.console.aliyun.com/zh/model-studio/audio-generation-api>
- 规划文档：`docs/plans/2026-12-02-aliyun-bailian-intent-audio-video-plan.md`（N3 / N4 / N6）

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeTtsService` / `DashscopeTtsRequest` | Qwen-Audio-TTS 与 CosyVoice 共用 `POST /services/audio/tts/SpeechSynthesizer`，按 `model` 区分；**所有参数在 `input` 内**；同步 + SSE |
| `DashscopeAudioGenerationService` / `DashscopeAudioGenerationRequest` | `qwen-audio-3.1-tts-next`：`text_prompt` + `references[]`（≤ 3 条），不支持 opus |
| `DashscopeTtsResponse` | 透传 `output.audio.{url,id,expires_at,duration}` 与 `usage` |
| `DashscopeTtsController` | REST 入口 |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/aliyun/dashscope/tts` | 合成；`stream=true` 返回 SSE |
| POST | `/api/v1/aliyun/dashscope/audio/generations` | 音频生成 |

## 约束

- TTS：`format` ∈ mp3/pcm/wav/opus；`bit_rate` 仅 opus；`languageHints` ≤ 1。
- SSE 事件 `sentence-begin` / `sentence-synthesis`（base64 音频块，原样透传不聚合）/ `sentence-end`，`finish_reason=stop` 结束；usage 取最后一个事件，不相加。
- 音频 URL 有效期 24h，后端不下载文件。
- 音色复刻 / 设计、热词管理**尚未实现**（规划 §8.4）。
