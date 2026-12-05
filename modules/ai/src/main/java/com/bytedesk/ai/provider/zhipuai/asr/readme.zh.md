# Zhipuai ASR

智谱 **语音转文本（ASR）** 子包。上传音频文件并调用 [GLM-ASR-2512](https://docs.bigmodel.cn/cn/guide/models/sound-and-video/glm-asr-2512) 模型转录为文本，支持中文普通话与多种方言（四川话、粤语、闽南语、吴语等）、多国语言口音，并提供热词表与上下文 prompt 提升专业领域识别率。提供**同步**与 **SSE 流式**两种调用方式，适用于会议纪要、客服质检、实时字幕、语音输入等场景。

- 接口文档：<https://docs.bigmodel.cn/api-reference/模型-api/语音转文本>
- 模型介绍：<https://docs.bigmodel.cn/cn/guide/models/sound-and-video/glm-asr-2512>
- 接口地址：`POST https://open.bigmodel.cn/api/paas/v4/audio/transcriptions`（`multipart/form-data`）
- 鉴权方式：`Authorization: Bearer {api-key}`

> z-ai-sdk（0.3.5）的 `AudioTranscriptionRequest` 只接受**本地 `java.io.File`**（内部校验 `File.exists()`），且未实现文档中的 `hotwords` / `prompt` / `file_base64` 参数，因此本包不走 SDK，而是通过 `RestClient` 以 multipart 直接转发字节流给开放平台，避免落盘。

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ZhipuaiAsrResponse.java` | 响应 DTO：同步返回 `id` / `created` / `request_id` / `model` / `text`；流式每帧另含 `type` / `delta` |
| `ZhipuaiAsrService.java` | 核心 Service：参数校验 + 同步 multipart 调用 + SSE 流式透传到 `SseEmitter` |
| `ZhipuaiAsrRestController.java` | REST 接口 `POST /zhipuai/asr`（JSON）与 `POST /zhipuai/asr/stream`（SSE），仅在 `bytedesk.debug=true` 时可用 |
| `package-info.java` | 包说明 |

> 请求为 multipart 表单而非 JSON，因此没有独立的请求 DTO；表单字段由 Controller 直接接收并透传。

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
| `file` | file | 是 | 音频文件，支持 `.wav` / `.mp3`，文件大小 ≤ **25 MB**、音频时长 ≤ **30 秒** |
| `model` | string | 否 | 模型编码，固定 `glm-asr-2512`（由 Service 自动填充） |
| `stream` | boolean | 否 | 同步接口固定 `false`；流式接口固定 `true`（由 Service 自动填充） |
| `prompt` | string | 否 | 长文本场景中提供之前的转录结果作为上下文，建议 < 8000 字 |
| `hotwords` | string[] | 否 | 热词表，如 `["人名","地名"]`，建议 ≤ 100 个；REST 层以逗号分隔传入，Service 序列化为 JSON 数组 |
| `request_id` | string | 否 | 请求唯一标识，长度 `6~64` 个字符，未提供时平台自动生成 |
| `user_id` | string | 否 | 终端用户唯一 ID，长度 `6~128` 个字符 |

以上约束由 `ZhipuaiAsrService#validate` 在调用前校验，不满足时抛出 `IllegalArgumentException`，接口返回 `code=400`。

> 音频时长 ≤ 30 秒的限制由智谱服务端校验，本地不做时长探测。

## 响应结构

### 同步（`stream=false`）

```json
{
  "id": "20251225123456789abcdef",
  "created": 1766653200,
  "request_id": "20251225123456789abcdef",
  "model": "glm-asr-2512",
  "text": "我想去趟潘家园，去潘家园那块儿的停车场。"
}
```

### 流式（`stream=true`，`text/event-stream`）

每帧 `data` 为 JSON，`type` 为 `transcript.text.delta`（正在转录）或 `transcript.text.done`（转录完成）；结束时上游发送 `data: [DONE]`，本服务原样转发后结束。

```
data: {"id":"...","created":1766653200,"model":"glm-asr-2512","type":"transcript.text.delta","delta":"我想"}

data: {"id":"...","created":1766653200,"model":"glm-asr-2512","type":"transcript.text.delta","delta":"去趟"}

data: {"id":"...","created":1766653200,"model":"glm-asr-2512","type":"transcript.text.done","delta":"潘家园"}

data: [DONE]
```

## 接口

### 同步语音转文本

`POST http://127.0.0.1:9003/zhipuai/asr`（`multipart/form-data`）

```bash
curl --request POST 'http://127.0.0.1:9003/zhipuai/asr' \
  --form 'file=@example.wav' \
  --form 'prompt=之前一段的转录结果' \
  --form 'hotwords=潘家园,停车场'
```

返回 `JsonResult<ZhipuaiAsrResponse>`：

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "20251225123456789abcdef",
    "created": 1766653200,
    "model": "glm-asr-2512",
    "text": "我想去趟潘家园，去潘家园那块儿的停车场。"
  }
}
```

| 状态 | 说明 |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 参数不满足官方约束（如文件为空 / 超过 25MB、扩展名非 wav/mp3、`hotwords` 超过 100 个、`prompt` 超长） |
| `code=500` | 未开启 `bytedesk.debug`、未配置 API Key，或智谱接口调用失败 |

### 流式语音转文本（SSE）

`POST http://127.0.0.1:9003/zhipuai/asr/stream`（`multipart/form-data` → `text/event-stream`）

```bash
curl --no-buffer --request POST 'http://127.0.0.1:9003/zhipuai/asr/stream' \
  --form 'file=@example.wav'
```

帧格式见上文"流式响应结构"。参数与同步接口完全一致。参数/配置错误时返回一条 `event: error` 事件后随即结束，而非空响应。

## 在代码中调用

```java
@Autowired
private ZhipuaiAsrService asrService;

// MultipartFile 场景：包装为 ByteArrayResource（不落盘）
MultipartFile file = ...;
ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
    @Override
    public String getFilename() {
        return file.getOriginalFilename();
    }
};

// 同步：完整参数
ZhipuaiAsrResponse response = asrService.transcribe(
        resource, file.getOriginalFilename(),
        "之前一段的转录结果",          // prompt，可选
        List.of("潘家园", "停车场"),   // hotwords，可选
        null, null);                  // request_id / user_id，可选

// 同步：仅上传文件
ZhipuaiAsrResponse simple = asrService.transcribe(resource, file.getOriginalFilename());
String text = simple.getText();

// 流式：返回 SseEmitter，可直接从 Controller 返回给前端
@GetMapping(value = "/my/asr/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
public SseEmitter myStream(@RequestPart MultipartFile file) throws IOException {
    return asrService.transcribeStreamToEmitter(toResource(file), file.getOriginalFilename());
}

// 流式：自定义参数与超时（毫秒）
SseEmitter custom = asrService.transcribeStreamToEmitter(
        resource, file.getOriginalFilename(), null, List.of("热词"), null, null, 60_000L);

// 流式（非 Spring MVC 场景）：底层回调 API，自行消费每一帧
ZhipuaiAsrService.StreamHandle handle = asrService.transcribeStream(
        resource, file.getOriginalFilename(), null, null, null, null,
        data -> { /* 每帧 JSON，含结束标记 [DONE] */ },
        error -> { /* 上游/网络错误 */ });
handle.await();   // 可选：阻塞直到流结束
handle.close();   // 可选：主动关闭上游连接

// 未配置 API Key 时为 false，可用于降级
boolean available = asrService.isAvailable();
```

## 实现说明

- **base-url 规范化**：复用根包 `ZhipuaiUrlUtils#normalizeBaseUrl`，自动补齐 `/v4` 与结尾 `/`，兼容管理后台常见的 `https://open.bigmodel.cn/api/paas` 写法。
- **multipart 转发**：使用 `MultipartBodyBuilder` 构建 `multipart/form-data`，`file` part 以 `Resource` 形式透传，上传字节无需先写入临时文件；`hotwords` 以 JSON 数组字符串作为单个表单字段发送（与文档格式示例一致）。
- **流式透传**：`transcribeStream(…, onData, onError)` 通过 `RestClient.exchange` 拿到原始 `ClientHttpResponse`，在虚拟线程中逐行解析上游 SSE（忽略 `:` 保活帧，空行作为帧分隔）逐帧回调，收到 `[DONE]` 后主动关闭上游连接，返回可 `close()` / `await()` 的 `StreamHandle`。`transcribeStreamToEmitter` 在其上封装为 `SseEmitter`：**先注册** `onCompletion` / `onTimeout` / `onError` 回调**再启动**上游线程，确保 `complete()` 不会在 handler 绑定前触发而丢失；客户端断开 / 超时 / 出错时关闭上游连接，避免泄漏。
- **SSE 中文编码**：`SseEmitter` 对 `String` data 走 `writeStringData`，最终由 `StringHttpMessageConverter` 以默认 **ISO-8859-1** 写出，中文会变成 `?`，且传入的 media type 不影响 charset（Jackson 2 的 `JsonNode` 又会被 Spring 7 的 Jackson 3 converter 误解为 POJO）。因此每帧 data 以 **UTF-8 `byte[]`** 发送，走 `ByteArrayHttpMessageConverter` 原样透传。该问题仅在真实 Spring Boot + Jetty 端到端测试中可见，纯 Service 层 mock 无法发现。
- **响应解析**：同步响应先以 `String` 取回原始 JSON，再用 Jackson 2 `ObjectMapper` 反序列化为强类型，绕开 Spring 7 Jackson 3 `HttpMessageConverter` 与本仓库 Jackson 2 类型不兼容的问题（与 `managedagent` / `rerank` / `websearch` / `ocr` 子包处理方式一致）。
- **异常传播**：参数错误抛 `IllegalArgumentException`；未配置 Key 抛 `IllegalStateException`；智谱接口失败抛 `RestClientException`，均由 Controller 统一转为 `JsonResult` 错误响应（流式接口转为 `event: error`）。
- **与 SDK 的差异**：SDK 0.3.5 的 `createTranscription` 字节码中仅处理 `file` / `model` / `stream` / `request_id` / `user_id`，未实现 `hotwords` / `prompt` / `file_base64`。本包以官方文档为准，实现了 `hotwords` 与 `prompt`；`file_base64` 因 REST 层始终有文件上传，暂未暴露。
