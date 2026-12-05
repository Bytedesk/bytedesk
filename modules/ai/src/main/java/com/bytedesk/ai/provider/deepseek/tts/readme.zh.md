# DeepSeek 语音合成（TTS）

DeepSeek **文本转语音**（`POST /v1/tools/tts`）。音频边合成边流式返回，本包直接透传给客户端，<b>不在内存中聚合</b>（单次最长 30 分钟音频）。

- 接口文档：<https://api-docs.deepseek.com/zh-cn/api/tts/>
- 使用指南：<https://api-docs.deepseek.com/zh-cn/guides/tts>
- 上游：`POST https://api.deepseek.com/v1/tools/tts`，`Authorization: Bearer {api-key}`
- 输出：`audio/wav`（默认）或 `audio/pcm`（24 kHz / 16 bit 有符号 / 单声道裸 PCM）

> 分段发送文本的 WebSocket 链路（`wss://api.deepseek.com/v1/tools/tts`）**不在**本包范围（第 3 期）。本包通过 `RestClient` 直连 HTTP，不要切回 SDK 模型。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekTtsRequest.java` | `text`（必填）、`voice_id`（`stella`/`tide`，默认 `stella`）、`format`（`wav`/`pcm`，默认 `wav`）、`filter_markdown`（默认 `true`） |
| `DeepseekTtsService.java` | 打开上游流并返回 `AudioStream`（响应体 + Content-Type + 采样率），调用方负责关闭 |
| `DeepseekTtsRestController.java` | `POST /deepseek/tools/tts`，通过 `StreamingResponseBody` 透传，仅 debug 可用 |
| `package-info.java` | 包说明 |

## 配置

复用 DeepSeek 根包配置（`spring.ai.deepseek.api-key` / `base-url`），支持可选 `providerUid`。共享的 `spring.ai.deepseek.read-timeout`（默认 `180s`）作用于流式数据块之间的间隔，而非整个响应时长。

## 接口

| 方法 | 路径 | 成功响应 | 错误响应 |
| --- | --- | --- | --- |
| POST | `/deepseek/tools/tts` | 音频字节，透传上游 `Content-Type`，带 `Content-Disposition: attachment; filename=speech.{wav\|pcm}` 与 `X-Audio-Sample-Rate`（pcm 为 `24000`） | `JsonResult`（HTTP 200，`code=400/500` 或上游状态码） |

### 请求参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `text` | string | 是 | 非空；整个请求体 ≤64 KiB |
| `voice_id` | string | 否 | `stella`（女声，默认）/ `tide`（男声） |
| `format` | string | 否 | `wav`（默认）/ `pcm` |
| `filter_markdown` | boolean | 否 | 朗读前去掉 Markdown；默认 `true` |

## 示例

```bash
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/tts' \
  --header 'Content-Type: application/json' \
  --data '{"text":"Hello from DeepSeek.","voice_id":"stella"}' \
  --output speech.wav

# 裸 PCM（24 kHz / 16 bit / 单声道）
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/tts' \
  --header 'Content-Type: application/json' \
  --data '{"text":"你好，我是 DeepSeek。","voice_id":"tide","format":"pcm"}' \
  --output speech.pcm
```

## 错误

上游返回非 2xx，或 2xx 但响应体为 JSON 而非音频时，服务抛出 `DeepseekApiException`，Controller 以 `JsonResult` 返回，`code` 为上游状态码（`400`、`402` 余额不足、`429` 限速等），`message` 为上游 `error.message`。
