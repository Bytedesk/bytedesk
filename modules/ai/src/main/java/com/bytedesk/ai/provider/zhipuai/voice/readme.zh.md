# Zhipuai 音色复刻

智谱 **音色复刻**（Voice Clone）子包。基于一段简短的示例音频复刻出自定义音色，查询当前账号可用的音色列表（官方音色 + 自定义音色），以及删除自定义音色。典型场景包括客服语音导航、外呼 TTS、数字人播报等需要品牌专属音色的业务。

- 官方文档：
  - 音色复刻：<https://docs.bigmodel.cn/api-reference/模型-api/音色复刻>
  - 音色列表：<https://docs.bigmodel.cn/api-reference/模型-api/音色列表>
  - 删除音色：<https://docs.bigmodel.cn/api-reference/模型-api/删除音色>
- 接口地址：
  - `POST https://open.bigmodel.cn/api/paas/v4/voice/clone`
  - `GET  https://open.bigmodel.cn/api/paas/v4/voice/list`
  - `POST https://open.bigmodel.cn/api/paas/v4/voice/delete`
- 鉴权：`Authorization: Bearer {api-key}`

> z-ai-sdk（0.3.5）尚未封装音色相关接口，因此本包绕过 SDK，直接通过 `RestClient` 调用开放平台 HTTP API。

## 文件

| 文件 | 说明 |
| --- | --- |
| `ZhipuaiVoiceCloneRequest.java` | 复刻请求 DTO，通过 `@JsonProperty` 映射 snake_case |
| `ZhipuaiVoiceCloneResponse.java` | 复刻响应 DTO（`voice` / `file_id` / `file_purpose` / `request_id`） |
| `ZhipuaiVoiceListResponse.java` | 列表响应 DTO（`voice_list[]`，含 `voice` / `voice_name` / `voice_type` / `download_url` / `create_time`） |
| `ZhipuaiVoiceDeleteRequest.java` | 删除请求 DTO（`voice` / `request_id`） |
| `ZhipuaiVoiceDeleteResponse.java` | 删除响应 DTO（`voice` / `update_time`） |
| `ZhipuaiVoiceService.java` | 核心服务：三个接口的参数校验 + HTTP 调用 + 响应反序列化 |
| `ZhipuaiVoiceRestController.java` | REST 接口，挂载在 `/zhipuai/voice` 下，仅在 `bytedesk.debug=true` 时可用 |
| `package-info.java` | 包说明 |

## 配置

复用 zhipuai 根包配置，无需新增属性：

```properties
# API Key（必填）。为空时服务报告自身不可用
spring.ai.zhipuai.api-key=xxx
# 开放平台地址（可选），默认 https://open.bigmodel.cn/api/paas/v4/
# 也可填写 https://open.bigmodel.cn/api/paas；ZhipuaiUrlUtils 会自动规范化为 /v4/ 形式
spring.ai.zhipuai.base-url=https://open.bigmodel.cn/api/paas
# 调试接口开关
bytedesk.debug=true
```

## 音色复刻

`POST /paas/v4/voice/clone`

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `model` | string | 是 | 固定为 `glm-tts-clone`（已设默认值） |
| `voice_name` | string | 是 | 全局唯一的音色名称 |
| `text` | string | 否 | 示例音频的文本内容 |
| `input` | string | 是 | 生成试听音频的目标文本 |
| `file_id` | string | 是 | 示例音频的 `file_id`（通过文件接口上传获取）。大小不超过 `10 MB`，建议时长 `3~30 秒` |
| `request_id` | string | 否 | 请求唯一标识符，长度 `6~64` 个字符；未提供时平台自动生成 |

`voice_name` / `input` / `file_id` 必填以及 `request_id` 长度约束由 `ZhipuaiVoiceService#validateClone` 在调用前校验。示例音频的大小/时长限制由平台在上传阶段把关，本包以常量形式暴露在请求 DTO 上供调用方参考。

响应：

```json
{
  "voice": "voice_clone_20240315_143052_001",
  "file_id": "file_xyz789abc456def123",
  "file_purpose": "voice-clone-output",
  "request_id": "voice_clone_req_20240315_143052_001"
}
```

`voice` 为后续 TTS 传入的音色 ID；`file_id` 为试听音频文件。

## 音色列表

`GET /paas/v4/voice/list`

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `voiceName` | string | 否 | 按音色名称模糊搜索（中文需 URL 编码） |
| `voiceType` | string | 否 | `OFFICIAL` 或 `PRIVATE` |

`voiceType` 由 `ZhipuaiVoiceService#validateVoiceType` 校验，传入枚举以外的值将抛出 `IllegalArgumentException`。

响应：

```json
{
  "voice_list": [
    {
      "voice": "voice_clone_20240315_143052_001",
      "voice_name": "my_custom_voice_001",
      "voice_type": "PRIVATE",
      "download_url": "https://example.com/voice_clone_20240315_143052_001.mp3",
      "create_time": "2024-03-15 14:30:52"
    }
  ]
}
```

## 删除音色

`POST /paas/v4/voice/delete`

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `voice` | string | 是 | 要删除的音色 ID |
| `request_id` | string | 否 | 请求 ID |

响应：

```json
{
  "voice": "voice_clone_20240315_143052_001",
  "update_time": "2024-03-15 14:30:52"
}
```

## 接口

三个接口均返回 `JsonResult<...>`，且仅在 `bytedesk.debug=true` 时开放。

### 音色复刻

`POST http://127.0.0.1:9003/zhipuai/voice/clone`

```bash
curl -X POST http://127.0.0.1:9003/zhipuai/voice/clone \
  -H "Content-Type: application/json" \
  -d '{
    "voice_name": "my_custom_voice_001",
    "input": "欢迎使用我们的音色复刻服务，这将生成与示例音频相同音色的语音。",
    "file_id": "file_abc123def456ghi789"
  }'
```

### 音色列表

`GET http://127.0.0.1:9003/zhipuai/voice/list`

```bash
# 查询全部音色
curl http://127.0.0.1:9003/zhipuai/voice/list

# 仅查询名称匹配的自定义音色
curl "http://127.0.0.1:9003/zhipuai/voice/list?voiceName=my_custom_voice_001&voiceType=PRIVATE"
```

### 删除音色

`POST http://127.0.0.1:9003/zhipuai/voice/delete`

```bash
curl -X POST http://127.0.0.1:9003/zhipuai/voice/delete \
  -H "Content-Type: application/json" \
  -d '{"voice":"voice_clone_20240315_143052_001"}'
```

| Code | 含义 |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 请求违反官方约束（如缺少 `voice_name`、`voiceType` 非法、`request_id` 长度不符） |
| `code=500` | `bytedesk.debug` 未开启、API Key 未配置，或智谱接口调用失败 |

## 代码中使用

```java
@Autowired
private ZhipuaiVoiceService voiceService;

// 复刻：完整请求
ZhipuaiVoiceCloneRequest cloneRequest = new ZhipuaiVoiceCloneRequest();
cloneRequest.setVoiceName("my_custom_voice_001");
cloneRequest.setText("你好，这是一段示例音频的文本内容。");
cloneRequest.setInput("欢迎使用我们的音色复刻服务。");
cloneRequest.setFileId(sampleFileId);
ZhipuaiVoiceCloneResponse cloned = voiceService.cloneVoice(cloneRequest);

// 复刻：便捷重载（默认模型）
ZhipuaiVoiceCloneResponse cloned2 = voiceService.cloneVoice("my_custom_voice_002", "试听文本", sampleFileId);

// 列表：全部 / 过滤
ZhipuaiVoiceListResponse all = voiceService.listVoices();
ZhipuaiVoiceListResponse mine = voiceService.listVoices("my_custom_voice", ZhipuaiVoiceService.VOICE_TYPE_PRIVATE);

// 删除
ZhipuaiVoiceDeleteResponse deleted = voiceService.deleteVoice(cloned.getVoice());

// 未配置 API Key 时返回 false，便于优雅降级
boolean available = voiceService.isAvailable();
```

## 实现说明

- **Base URL 规范化**：复用根包的 `ZhipuaiUrlUtils#normalizeBaseUrl`，自动补齐 `/v4` 与结尾 `/`，因此常填的 `https://open.bigmodel.cn/api/paas` 可直接使用。
- **查询参数编码**：列表接口的 `voiceName` / `voiceType` 通过 `UriBuilder#queryParam` 传递，中文音色名会按官方要求自动进行百分号编码。
- **响应解析**：以 `String` 形式获取原始 JSON，再用 Jackson 2 的 `ObjectMapper` 反序列化，规避 Spring 7 的 Jackson 3 `HttpMessageConverter` 与本仓库 Jackson 2 类型之间的不兼容（与 `managedagent` / `rerank` 子包做法一致）。
- **错误传播**：参数非法抛出 `IllegalArgumentException`；未配置 API Key 抛出 `IllegalStateException`；上游调用失败抛出 `RestClientException`。控制器统一将其转换为 `JsonResult` 错误响应。
