# DeepSeek FIM 补全

DeepSeek **FIM（Fill In the Middle）补全**（`POST /beta/completions`，Beta）。给定 `prompt`（及可选 `suffix`），模型补全中间部分。与 Chat Completions 不同，它在 `/beta` 路径下，且返回 `text_completion` 对象（`choices[].text`）。

- 接口文档：<https://api-docs.deepseek.com/zh-cn/api/create-completion/>
- 上游：`POST https://api.deepseek.com/beta/completions`，`Authorization: Bearer {api-key}`
- 模型：`deepseek-flash`、`deepseek-v4-pro`

> 这里的流式以 `data: [DONE]` 结尾——官方行为，**与** Responses / Messages **不同**（后者从不发送）。`[DONE]` 帧原样透传，随后关闭上游。通过 `RestClient` 直连 HTTP，不要切回 SDK 模型。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekCompletionRequest.java` | `model` + `prompt`（必填）；可选 `suffix`、`echo`、`logprobs`（0–20）、`max_tokens`、`stop`（string 或 ≤16 个 string）、`stream`、`stream_options`、`temperature`（0–2）、`top_p`（0–1]、`frequency_penalty`、`presence_penalty` |
| `DeepseekCompletionResponse.java` | `id` / `choices[]{text, index, logprobs, finish_reason}` / `created` / `model` / `system_fingerprint` / `object`（`text_completion`）/ `usage` + `getText()` |
| `DeepseekCompletionService.java` | `complete()`（同步）与 `completeStreamToEmitter()`（强制 `stream=true`） |
| `DeepseekCompletionRestController.java` | `POST /deepseek/completions`，按 `stream` 分流，仅 debug 可用 |
| `package-info.java` | 包说明 |

## 配置

复用 DeepSeek 根包配置，支持可选 `providerUid` 查询参数。

## 接口

| 方法 | 路径 | `stream` | 响应 |
| --- | --- | --- | --- |
| POST | `/deepseek/completions` | `false` / 缺省 | `JsonResult<DeepseekCompletionResponse>` |
| POST | `/deepseek/completions` | `true` | `text/event-stream` —— 每条上游 `data:` 帧原样写出，以 `data: [DONE]` 结束 |

### 本地校验规则（违反 → `code=400`）

| 规则 | 依据 |
| --- | --- |
| `echo` 不能与 `suffix` 或 `logprobs` 同用 | 官方约束 |
| `logprobs` 0–20 | 官方范围 |
| `stop`：最多 16 项，不能为 null / 空——**纯空白合法**（如 `"\n\n"`，FIM 常用的空行停止符） | 官方："每个 string 不能为空" |
| `stream_options` 要求 `stream=true` | 否则上游 400 |
| `temperature` 0–2、`top_p` (0–1]、`max_tokens` ≥ 0 | 官方范围 |

## 示例

```bash
# FIM：补全函数体
curl --request POST 'http://127.0.0.1:9003/deepseek/completions' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","prompt":"def add(a, b):\n    ","suffix":"\n    return a + b"}'

# 流式
curl --no-buffer --request POST 'http://127.0.0.1:9003/deepseek/completions' \
  -H 'Content-Type: application/json' \
  -d '{"model":"deepseek-flash","prompt":"def fib(n):\n    ","stream":true}'
```

## 错误

同步：HTTP 200 + `JsonResult`，违反上述规则 → `code=400`，否则透传上游状态码。流式：上游非 2xx 在任何帧之前以错误结束 emitter；在 `[DONE]` 前关闭视为不完整。
