# DeepSeek 语音识别（ASR）

DeepSeek **语音转文字**（`POST /v1/tools/asr`）。整段音频一次上传并返回完整转写，不支持流式识别。

- 接口文档：<https://api-docs.deepseek.com/zh-cn/api/asr/>
- 使用指南：<https://api-docs.deepseek.com/zh-cn/guides/asr>
- 上游：`POST https://api.deepseek.com/v1/tools/asr`（`multipart/form-data`，仅 `file` 字段），`Authorization: Bearer {api-key}`
- 输入：16 位 PCM WAV（8 000 / 16 000 / 22 050 / 24 000 / 32 000 / 44 100 / 48 000 Hz）或 Ogg Opus；单 / 双声道（双声道只识别左声道）；≤8 MiB；≤120 秒
- 语种自动识别（20+ 种），没有语种参数

> 通过 `RestClient` 直连 HTTP，不要切回 SDK 模型。WAV 在本地按 RIFF 头预校验（PCM、16 bit、受支持采样率、时长 ≤120 秒）；Opus 交给上游判断。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekAsrResponse.java` | `request_id` / `text` / `duration_ms` |
| `DeepseekAsrService.java` | 校验（大小 / 扩展名 / WAV 头）+ multipart 调用 + 解析 |
| `DeepseekAsrRestController.java` | `POST /deepseek/tools/asr`，仅 debug 可用 |
| `package-info.java` | 包说明 |

## 配置

复用 DeepSeek 根包配置（`spring.ai.deepseek.api-key` / `base-url`），支持可选 `providerUid` 查询参数。

## 接口

| 方法 | 路径 | 请求 | 响应 |
| --- | --- | --- | --- |
| POST | `/deepseek/tools/asr` | `multipart/form-data`：`file`（必填）、`providerUid`（可选） | `JsonResult<DeepseekAsrResponse>` |

## 示例

```bash
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/asr' \
  --form 'file=@speech.wav'
```

## 错误

HTTP 200 + `JsonResult`：本地校验失败 → `code=400` 并带说明；上游错误透传状态码 —— `400`（非 16 位 PCM WAV / Ogg Opus，或缺 `file`）、`408`（上传未在 10 分钟内完成）、`413`（文件 > 8 MiB）—— 及上游 `error.message`。
