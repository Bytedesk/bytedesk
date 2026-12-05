# openai/translation — 翻译

OpenAI 兼容翻译：文本翻译（Qwen-MT）与音视频翻译（LiveTranslate），均走 `/chat/completions`。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-mt-api>、<https://docs.bailian.console.aliyun.com/zh/model-studio/qwen3-livetranslate-flash-api>
- 规划文档：E8 / E10

## 类

| 类 | 说明 |
| --- | --- |
| `AliyunOpenaiTranslationService` / `Request` | Qwen-MT；`translation_options` 为顶层非标准参数；同步 + SSE（`[DONE]` 结束） |
| `AliyunOpenaiLiveTranslateService` / `Request` | `qwen3-livetranslate-flash`；`messages[0].content[]` 为 `input_audio` 或 `video_url`；`stream=true` 必填，仅 SSE |
| `AliyunOpenaiTranslationController` | REST 入口 |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/aliyun/openai/translations` | 文本翻译；`stream=true` 返回 SSE |
| POST | `/api/v1/aliyun/openai/live-translations` | 音视频翻译（SSE only） |

## 约束

- 音频 / 视频 chunk 原样透传，不聚合。
- `outputAudio.format` 仅支持 `wav`。
- 已知问题：`AliyunOpenaiLiveTranslateService.translate(request)` 存在未使用变量与重复校验，不在近期范围。

DashScope 原生文本 / 图像翻译见 [`../../dashscope/translation/`](../../dashscope/translation/readme.md)。
