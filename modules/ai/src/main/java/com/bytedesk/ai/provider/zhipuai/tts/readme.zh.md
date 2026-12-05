# Zhipuai TTS

智谱 **文本转语音（TTS）** 子包。将文本发送给 [GLM-TTS](https://docs.bigmodel.cn/cn/guide/models/sound-and-video/glm-tts) 模型，合成自然、富有表现力的语音。提供七种系统音色（以及复刻音色 id）、语速 / 音量调节、AI 水印开关，并支持**同步**（一次性返回 `wav` / `pcm` 字节）与 **SSE 流式**（边生成边下发 base64 / hex 编码的 `pcm` 分片）两种调用方式。适用于智能客服语音回复、有声阅读、语音助手、会议纪要播报等场景。

- 接口文档：<https://docs.bigmodel.cn/api-reference/模型-api/文本转语音>
- 模型介绍：<https://docs.bigmodel.cn/cn/guide/models/sound-and-video/glm-tts>
- 接口地址：`POST https://open.bigmodel.cn/api/paas/v4/audio/speech`（`application/json`）
- 鉴权方式：`Authorization: Bearer {api-key}`

> 与 `asr` / `ocr` 不同，本包是普通的 JSON POST。但仍然不走 z-ai-sdk，而是与同级子包一样通过 `RestClient` 直接调用开放平台（无 SDK 中转、不落盘、完整实现文档参数）。同步响应体为**原始音频而非 JSON**；流式响应体为 `text/event-stream`。

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ZhipuaiTtsRequest.java` | 请求 DTO：`model` / `input` / `voice`（必填）+ `stream` / `speed` / `volume` / `response_format` / `encode_format` / `watermark_enabled`；官方限制以常量形式暴露 |
| `ZhipuaiTtsResponse.java` | 流式帧 DTO（chat-completion 风格）：`choices[].delta.content`（base64/hex pcm）+ `return_sample_rate`，以 `finish_reason=stop` 帧结束；同时建模 `{"error":{...}}` 错误帧 |
| `ZhipuaiTtsService.java` | 核心 Service：默认值补齐 + 参数校验 + 同步二进制调用 + SSE 流式透传到 `SseEmitter` |
| `ZhipuaiTtsRestController.java` | REST 接口 `POST /zhipuai/tts`（返回音频字节）与 `POST /zhipuai/tts/stream`（SSE），仅在 `bytedesk.debug=true` 时可用 |
| `package-info.java` | 包说明 |

## 配置

复用 zhipuai 根包配置，无需新增配置项：

```properties
# API Key（必填），为空时 Service 标记为不可用
spring.ai.zhipuai.api-key=xxx
# 开放平台地址（可选），默认 https://open.bigmodel.cn/api/paas/v4/
# 可填写 https://open.bigmodel.cn/api/paas，会由 ZhipuaiUrlUtils 自动规范化为带 /v4/ 的形式
spring.ai.zhipuai.base-url=https://open.bigmodel.cn/api/paas
# 调试接口开关
bytedesk.debug=true
```

## 请求参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `model` | string | 是 | 模型编码，固定 `glm-tts`；为空时由 Service 自动填充 |
| `input` | string | 是 | 要合成语音的文本，≤ **1024** 字符 |
| `voice` | string | 是 | 音色 id。系统音色：`tongtong`（默认）、`chuichui`、`xiaochen`、`jam`、`kazi`、`douji`、`luodo`；也接受复刻音色 id（由音色复刻接口返回） |
| `stream` | boolean | 否 | 同步接口固定 `false`；流式接口固定 `true`（由 Service 填充，调用方传入的值会被忽略） |
| `speed` | number | 否 | 语速，默认 `1.0`，取值范围 `[0.5, 2]` |
| `volume` | number | 否 | 音量，默认 `1.0`，取值范围 `(0, 10]`（**不含** 0） |
| `response_format` | string | 否 | `wav` / `pcm`。同步默认 **`wav`**（浏览器可直接播放）；**流式仅支持 `pcm`**，Service 会强制转换 |
| `encode_format` | string | 否 | 仅流式生效：`base64`（默认）/ `hex`，决定每个 `delta.content` 分片的编码 |
| `watermark_enabled` | boolean | 否 | 是否添加 AI 生成水印，默认 `true`；关闭仅对已完成去水印动作的用户生效 |

以上约束由 `ZhipuaiTtsService#validate` 在调用前校验，不满足时抛出 `IllegalArgumentException`，接口返回 `code=400`。

> 复刻音色 id 由平台生成、无法本地穷举，因此 `voice` 仅校验非空；不存在的 id 由上游返回 `{"error":{"code":"1214","message":"音色id不存在"}}`。

## 响应结构

### 同步（`stream=false`）

响应体即音频本身（`audio/wav` 或 `audio/pcm`），**不是 JSON**。REST 接口原样透传字节，并附加：

- `Content-Disposition: attachment; filename="speech.wav"`（或 `.pcm`）
- `X-Audio-Sample-Rate: 24000` —— `wav` 从 RIFF 文件头解析；`pcm` 取官方推荐值，便于客户端按正确采样率播放

### 流式（`stream=true`，`text/event-stream`）

每帧 `data` 为 chat-completion 风格 JSON。音频分片携带 `delta.content`（编码后的 pcm）与 `delta.return_sample_rate`；最后一帧为 `finish_reason: "stop"` 且**不含** `delta`。上游**不发送** `data: [DONE]` 结束标记，请以 `finish_reason=stop` 判断结束。

```
data: {"id":"202507151937066dbff80cdc994b58","created":1752579443,"model":"glm-tts","choices":[{"index":0,"delta":{"role":"assistant","return_sample_rate":24000,"content":"AgAAAAEAAAAAAAEAAAABAAEAAQABAAEAAQABAAEAAQABAAEAAgABAAEAAQABAAEAAQABAAEAAQABAAAAAQABAAEAAQAAAAAAAAD////////+//7//v/+//7//v/+//7//v/+//3//v/+//7//v////7/AAABAAEAAAAAAAQAAAAAAAAAAAAAAAQABAAEAAQAAAAEA///////////+//7//v/+//////8AAP//AAAAAAAQFjQVUBfEEVAS4AwkDfgI3ArIBEwGvAFgAKQAMAM7/mv97/1j/Q/8p/+7+sv5s/i/+Dv7L/Xz9Rv0e/Qn9Df0g/UX90d/I3+sv+u/jX/fwEXAlb9Bvs="}}]}

data: {"id":"202507151937066dbff80cdc994b58","created":1752579443,"model":"glm-tts","choices":[{"index":1,"delta":{"role":"assistant","return_sample_rate":24000,"content":"AgAAAAEAAAAAAAEAAAABAAEAAQABAAEAAQABAAEAAQABAAEAAQABAAEAAgABAAEAAQABAAEAAQABAAEAAQABAAAAAQABAAEAAQAAAAAAAAD////////+//7//v/+//7//v/+//7//v/+//3//v/+//7//v////7/AAABAAEAAgACAAMABAAEAAQABAAEAAQAAwADAAIAAQABAAAA//8AAP7////9//7//f/9//3//f/+//7//////wAAAQACAAEAAgACAAEAAAAAAP///v/+//3//f/8//7/f/9//7/f/+//7//v/8//7/f/+/wEAAQACAAMABAAFAAQABQAFAAQABAABAAEAAQD//////////wAAAQAAAAIAAwACAAIAAgABAAAA//8AAP7//f/+//3//P/9//3//v////7//v///////v/9//3//v/b9Bvs="}}]}

data: {"choices":[{"finish_reason":"stop","index":2}],"created":1752579445091,"id":"202507151937066dbff80cdc994b58","model":"glm-tts"}
```

错误帧形如 `data: {"error":{"code":"1214","message":"音色id不存在"}}`，随后流结束。

## 接口

### 同步文本转语音

`POST http://127.0.0.1:9003/zhipuai/tts`（`application/json` → `audio/wav` | `audio/pcm`）

```bash
curl --request POST 'http://127.0.0.1:9003/zhipuai/tts' \
  --header 'Content-Type: application/json' \
  --data '{"input":"你好，今天天气怎么样","voice":"tongtong","response_format":"wav"}' \
  --output speech.wav
```

成功时响应体为音频。参数 / 配置 / 上游错误时返回 HTTP 200 + `JsonResult` 错误体（与仓库其他接口一致）：

| 状态 | 说明 |
| --- | --- |
| `code=400` | 参数不满足官方约束（`input` 为空或超过 1024 字符、`model` 非法、`speed` / `volume` 越界、`response_format` 非法） |
| `code=500` | 未开启 `bytedesk.debug`、未配置 API Key，或智谱接口调用失败（含上游返回 `{"error":…}` 错误体） |

### 流式文本转语音（SSE）

`POST http://127.0.0.1:9003/zhipuai/tts/stream`（`application/json` → `text/event-stream`）

```bash
curl --no-buffer --request POST 'http://127.0.0.1:9003/zhipuai/tts/stream' \
  --header 'Content-Type: application/json' \
  --data '{"input":"你好，今天天气怎么样","voice":"tongtong","encode_format":"base64"}'
```

帧格式见上文"流式响应结构"。参数与同步接口一致，但 `response_format` 始终为 `pcm`。参数/配置错误时返回一条 `event: error` 事件后随即结束，而非空响应。

## 在代码中调用

```java
@Autowired
private ZhipuaiTtsService ttsService;

// 同步：默认音色（tongtong）、wav —— 字节即完整的 .wav 文件
ZhipuaiTtsService.AudioResult wav = ttsService.synthesize("您好呀，欢迎来到智谱开放平台");
byte[] audio = wav.getAudio();          // 写入磁盘 / 从 Controller 返回
int sampleRate = wav.getSampleRate();   // 24000

// 同步：指定音色与裸 pcm
ZhipuaiTtsService.AudioResult pcm = ttsService.synthesize("您好", "xiaochen", ZhipuaiTtsRequest.FORMAT_PCM);

// 同步：完整请求对象（speed / volume / watermark ...）
ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
request.setInput("您好");
request.setVoice("kazi");
request.setSpeed(1.2);
request.setVolume(2.0);
request.setWatermarkEnabled(false);
ZhipuaiTtsService.AudioResult custom = ttsService.synthesize(request);

// 流式：返回 SseEmitter，可直接从 Controller 返回给前端
@PostMapping(value = "/my/tts/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
public SseEmitter myStream(@RequestBody ZhipuaiTtsRequest request) {
    return ttsService.synthesizeStreamToEmitter(request, 60_000L);
}

// 流式（非 Spring MVC 场景）：底层回调 API，自行消费每一帧
ZhipuaiTtsService.StreamHandle handle = ttsService.synthesizeStream(
        request,
        data -> { /* 每帧 JSON；最后一帧为 finish_reason=stop（无 [DONE]） */ },
        error -> { /* 上游/网络错误 */ });
handle.await();   // 可选：阻塞直到流结束
handle.close();   // 可选：主动关闭上游连接

// 未配置 API Key 时为 false，可用于降级
boolean available = ttsService.isAvailable();
```

## 实现说明

- **base-url 规范化**：复用根包 `ZhipuaiUrlUtils#normalizeBaseUrl`，自动补齐 `/v4` 与结尾 `/`，兼容管理后台常见的 `https://open.bigmodel.cn/api/paas` 写法。
- **先补齐再校验**：`normalize(request, stream)` 填充默认值（`glm-tts`、`tongtong`、同步 `wav`），并**强制**覆盖 `stream` 标志以及流式专用的 `pcm` / `base64`，无论调用方传了什么，两个接口都不可能因 `stream` 字段过期而误用；随后 `validate` 校验官方取值范围。
- **二进制响应处理**：同步调用使用 `RestClient.exchange` 以 `byte[]` 读取原始 `ClientHttpResponse`，绕开所有 `HttpMessageConverter`，音频字节不会被篡改；`200` 但 `Content-Type` 为 JSON 时视为上游错误体。请求上的 `Accept: */*` 会覆盖客户端默认的 `application/json`，避免服务端返回 `406` 而非音频。
- **wav 采样率**：`parseWavSampleRate` 遍历 RIFF chunk（跳过 `LIST` 等非 `fmt ` chunk），从 `fmt ` 块读取小端采样率；`pcm` 或文件头无法解析时回退为官方推荐的 24000 Hz。
- **流式透传**：`synthesizeStream(…, onData, onError)` 通过 `RestClient.exchange` 拿到原始 `ClientHttpResponse`，在虚拟线程中逐行解析上游 SSE（忽略 `:` 保活帧，空行作为帧分隔）逐帧回调，收到 `finish_reason=stop` 帧后主动关闭上游连接，返回可 `close()` / `await()` 的 `StreamHandle`。由于 GLM-TTS **不发送 `[DONE]`**，若上游在未发送结束帧的情况下关闭，Service 会补发一个合成的结束帧，让下游始终能以统一方式判断结束。`synthesizeStreamToEmitter` 在其上封装为 `SseEmitter`：**先注册** `onCompletion` / `onTimeout` / `onError` 回调**再启动**上游线程，确保 `complete()` 不会在 handler 绑定前触发而丢失；客户端断开 / 超时 / 出错时关闭上游连接，避免泄漏。
- **结束帧识别**：`isFinishOrErrorFrame` 匹配 `"finish_reason"` / `"error"` 键。base64 / hex 的 pcm 内容不可能包含 `"`，因此音频增量帧不会被误判为结束帧。
- **SSE 中文编码**：`SseEmitter` 对 `String` data 走 `writeStringData`，最终由 `StringHttpMessageConverter` 以默认 **ISO-8859-1** 写出，中文会变成 `?`，且传入的 media type 不影响 charset。因此每帧 data 以 **UTF-8 `byte[]`** 发送，走 `ByteArrayHttpMessageConverter` 原样透传（与 `asr` 子包的修复方式一致）。
- **异常传播**：参数错误抛 `IllegalArgumentException`；未配置 Key 抛 `IllegalStateException`；智谱接口失败抛 `RestClientException` / `IllegalStateException`，均由 Controller 统一转为 `JsonResult` 错误响应（流式接口转为 `event: error`）。
