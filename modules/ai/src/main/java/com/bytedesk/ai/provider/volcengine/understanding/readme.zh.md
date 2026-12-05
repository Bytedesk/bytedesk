# Volcengine Ark 多模态理解

火山引擎方舟 **多模态理解** 子包。将图片 / 视频 / PDF 文档 / 音频（可任意混合）发送给视觉理解模型并返回分析文本，基于方舟 **Responses API**（`POST /api/v3/responses`）。支持以 `file_id` 方式传入文件；上传 / 查询 / 列表 / 删除由同级目录 `../file` 包（**Files API**，`/api/v3/files`）提供。

- 图片理解：<https://console.volcengine.com/ark/region:cn-beijing/docs/image-understanding>
- 视频理解：<https://console.volcengine.com/ark/region:cn-beijing/docs/video-understanding>
- 文档理解：<https://console.volcengine.com/ark/region:cn-beijing/docs/document-understanding>
- 音频理解：<https://console.volcengine.com/ark/region:cn-beijing/docs/audio-understanding>
- 鉴权方式：`Authorization: Bearer {api-key}`

> 基于方舟官方 SDK（`com.volcengine:ark-runtime`）实现，经本仓库 `ArkServiceFactory` 构建（官方 `ArkService` 在本仓库 Jackson 2.21 下无法加载，见该类说明）。

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ArkUnderstandingRequest.java` | 请求 DTO：`model`、`prompt`、`instructions`、`max_output_tokens`、`temperature`、`top_p`，以及 `images` / `videos` / `documents` / `audios` 列表（`MediaInput`：`url` 或 `file_id`，另可带 `detail` / `fps` / `filename`） |
| `ArkUnderstandingResponse.java` | 结果 DTO：`text`（合并 `output_text`）、`reasoning_content`（合并 `reasoning_text`）、`status`、`usage` |
| `ArkUnderstandingService.java` | 核心 Service：按模态构建 SDK `ResponsesRequest`、调用、提炼文本 |
| `ArkUnderstandingRestController.java` | 调试接口 `/volcengine/understanding/*`，仅在 `bytedesk.debug=true` 时可用。Files API 接口（`/volcengine/files*`）由 `../file` 包的 `ArkFileController` 提供 |
| `package-info.java` | 包说明 |

## 配置

复用 volcengine 根包配置，无需新增配置项：

```properties
# API Key（必填），为空时 Service 标记为不可用
spring.ai.volcengine.api-key=xxx
# 方舟地址（可选），默认 https://ark.cn-beijing.volces.com
# 裸域名与带 /api/v3 的写法均可（与 chat 配置走同一套规范化）
spring.ai.volcengine.base-url=https://ark.cn-beijing.volces.com
# 调试接口开关
bytedesk.debug=true
```

## 输入方式与限制

| 输入方式 | 图片 | 视频 | 文档（PDF） | 音频 |
| --- | --- | --- | --- | --- |
| Files API `file_id`（推荐） | ≤ 512 MB | ≤ 512 MB（TOS ≤ 2 GB） | ≤ 512 MB | ≤ 512 MB，上传不限时长 |
| Base64 data URL（`data:{mime};base64,...`） | < 10 MB | < 50 MB | < 50 MB（必填 `filename`） | < 25 MB，≤ 120 分钟 |
| 公网 URL | < 10 MB | < 50 MB | < 50 MB | < 25 MB，≤ 120 分钟 |

Base64 方式请求体不能超过 64 MB；单次请求音频总时长 ≤ 120 分钟。

### content 项结构（Responses API）

| 模态 | 结构 |
| --- | --- |
| 图片 | `{"type":"input_image","image_url"|"file_id","detail"?: auto/low/high/xhigh}` |
| 视频 | `{"type":"input_video","video_url"|"file_id","fps"?: number}` |
| 文档 | `{"type":"input_file","file_data"（data URL） \| "file_url"（公网） \| "file_id","filename"?}` |
| 音频 | `{"type":"input_audio","audio_url"|"file_id"}` |

文档的 `file_data` / `file_url` 由 `ArkUnderstandingService` 根据 URL 是否以 `data:` 开头自动选择。

## 接口

### 多模态理解

| 接口 | 必填输入 |
| --- | --- |
| `POST /volcengine/understanding` | images / videos / documents / audios 任意混合 |
| `POST /volcengine/understanding/image` | `images` |
| `POST /volcengine/understanding/video` | `videos` |
| `POST /volcengine/understanding/document` | `documents` |
| `POST /volcengine/understanding/audio` | `audios` |

均使用同一 `ArkUnderstandingRequest` 请求体。示例（图片，与官方文档一致）：

```bash
curl -X POST http://127.0.0.1:9003/volcengine/understanding/image \
  -H "Content-Type: application/json" \
  -d '{
    "model": "doubao-seed-2-1-pro-260915",
    "prompt": "根据图片，表格中列出了多少颗行星，地球位于哪一行？",
    "images": [{"url": "https://arkdocs.tos-cn-beijing.volces.com/images/advanced-usage/planet_comparison.png"}]
  }'
```

返回 `JsonResult<ArkUnderstandingResponse>`：

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "resp-123",
    "model": "doubao-seed-2-1-pro-260915",
    "status": "completed",
    "text": "表格中列出了 8 颗行星，地球位于第三行。",
    "usage": { "input_tokens": 125, "output_tokens": 30, "total_tokens": 155 }
  }
}
```

### Files API（大文件推荐）

由 `../file` 包的 `ArkFileController` / `ArkFileService` 提供，完整接口与参数见该包文档。典型流程：

```bash
# 1. 上传视频
curl -X POST http://127.0.0.1:9003/volcengine/files \
  -F 'purpose=user_data' \
  -F 'file=@/path/demo.mp4'

# 2. 等待 status=active
curl http://127.0.0.1:9003/volcengine/files/file-xxxx/wait

# 3. 使用 file_id
curl -X POST http://127.0.0.1:9003/volcengine/understanding/video \
  -H "Content-Type: application/json" \
  -d '{"prompt":"描述视频中人物的动作","videos":[{"file_id":"file-xxxx"}]}'
```

| Code | Meaning |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 请求违反约束（无 `prompt`、无媒体输入、`url` / `file_id` 均缺失、`detail` 非法、Base64 文档缺 `filename`） |
| `code=500` | `bytedesk.debug` 未开启、API Key 缺失或方舟调用失败（message 含方舟错误码） |

## 代码中使用

```java
@Autowired
private ArkUnderstandingService understandingService;

// 图片
ArkUnderstandingResponse r = understandingService.understandImage("https://x/a.png", "描述这张图片");

// 视频（指定抽帧频率）
r = understandingService.understandVideo("https://x/demo.mp4", 1.0, "描述视频中人物的动作");

// PDF data URL（必填 filename）
r = understandingService.understandDocument("data:application/pdf;base64,AAA", "demo.pdf", "按段落给出文字内容");

// 音频
r = understandingService.understandAudio("https://x/demo.mp3", "转写这段音频");

// 单次请求混合多模态
ArkUnderstandingRequest req = ArkUnderstandingRequest.builder()
        .prompt("视频和图片里有什么")
        .images(List.of(MediaInput.ofImage("https://x/a.jpg", "high")))
        .videos(List.of(MediaInput.ofVideo("https://x/a.mp4", 1.0)))
        .documents(List.of(MediaInput.ofDocument("https://x/a.pdf", "a.pdf")))
        .audios(List.of(MediaInput.ofUrl("https://x/a.mp3")))
        .instructions("请用中文回答")
        .maxOutputTokens(300L)
        .build();
r = understandingService.understand(req);

// 通过 ArkFileService（../file 包）上传文件、等待 active，再用 file_id
@Autowired
private ArkFileService fileService;

ArkFileObject f = fileService.upload(Files.readAllBytes(Path.of("/path/demo.mp4")), "demo.mp4", "video/mp4");
f = fileService.waitUntilActive(f.getId(), 60000, 2000);
r = understandingService.understand(ArkUnderstandingRequest.builder().prompt("p").videos(List.of(MediaInput.ofFileId(f.getId()))).build());

// 未配置 API Key 时为 false，便于优雅降级
boolean available = understandingService.isAvailable();
```

## 实现说明

- **使用 SDK 类型而非手写 JSON**：请求为 SDK `ResponsesRequest`，序列化由 `ArkServiceFactory.defaultObjectMapper()`（与生产环境 Retrofit 使用同一转换器）完成。已验证结构：`input[0] = {type:"message", role:"user", content:[input_text, input_image, …]}`；`data:` 文档走 `file_data` 并携带 `filename`，公网 URL 走 `file_url`。
- **错误传播**：参数非法抛出 `IllegalArgumentException`；未配置 API Key 抛出 `IllegalStateException`；上游失败抛出 `ArkHttpException`（含 `statusCode` / `requestId`）。Controller 统一转换为 `JsonResult` 错误响应。
