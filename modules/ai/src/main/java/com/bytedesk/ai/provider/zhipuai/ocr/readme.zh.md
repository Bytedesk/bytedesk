# Zhipuai OCR

智谱 **OCR 服务** 子包。上传图片并调用 OCR 接口进行文字识别，当前支持**手写体识别**（`tool_type=hand_write`），返回每行文本、坐标与可选置信度，支持中 / 英 / 日 / 韩 / 法等 20+ 种语言。适用于手写稿件解析、文档数字化、图片文字抽取等场景。

- 接口文档：<https://docs.bigmodel.cn/api-reference/工具-api/ocr-服务>
- 使用指南：<https://docs.bigmodel.cn/cn/guide/tools/zhipu-ocr>
- 接口地址：`POST https://open.bigmodel.cn/api/paas/v4/files/ocr`（`multipart/form-data`）
- 鉴权方式：`Authorization: Bearer {api-key}`

> z-ai-sdk（0.3.5）的 `HandwritingOcrUploadReq` 只接受**本地文件路径**（内部按 `new File(path)` 读取并校验存在性），无法直接接收内存中的上传字节流，因此本包不走 SDK，而是通过 `RestClient` 以 multipart 直接转发字节流给开放平台，避免落盘。

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ZhipuaiOcrResponse.java` | 响应 DTO，含 `task_id` / `status` / `words_result_num` / `words_result[]`（`location` / `words` / `probability`），并提供 `getPlainText()` 便捷拼接 |
| `ZhipuaiOcrService.java` | 核心 Service：参数校验 + multipart HTTP 调用 + 响应反序列化，内置语言 / 扩展名 / 大小常量 |
| `ZhipuaiOcrRestController.java` | REST 接口 `POST /zhipuai/ocr`，仅在 `bytedesk.debug=true` 时可用 |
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
| `file` | file | 是 | 图片文件，支持 PNG / JPG / JPEG / BMP，最大 **8M** |
| `tool_type` | string | 是 | 识别工具类型，固定为 `hand_write`（手写体识别） |
| `language_type` | string | 否 | 语言 / 识别模型类型，默认 `CHN_ENG`（中英文混合）；`AUTO` 自动检测；可选 `ENG, JAP, KOR, FRE, SPA, POR, GER, ITA, RUS, DAN, DUT, MAL, SWE, IND, POL, ROM, TUR, GRE, HUN, THA, VIE, ARA, HIN` |
| `probability` | boolean | 否 | 是否返回每行置信度，默认 `false` |

以上约束由 `ZhipuaiOcrService#validate` 在调用前校验，不满足时抛出 `IllegalArgumentException`，接口返回 `code=400`。

## 响应结构

```json
{
  "task_id": "ce2641ced3e34e67b47f3b0feeb25aee",
  "message": "成功",
  "status": "succeeded",
  "words_result_num": 1,
  "words_result": [
    {
      "location": { "left": 79, "top": 122, "width": 1483, "height": 182 },
      "words": "你好,世界!",
      "probability": { "average": 0.7320847511, "variance": 0.08768635988, "min": 0.3193874359 }
    }
  ]
}
```

- `status`：`succeeded` / `failed`，可用 `response.isSucceeded()` 判断
- `location`：矩形左上顶点坐标 + 宽高（像素）
- `probability`：仅 `probability=true` 时返回，含行置信度平均值 / 方差 / 最小值

## 接口

### OCR 识别

`POST http://127.0.0.1:9003/zhipuai/ocr`（`multipart/form-data`）

```bash
curl --location --request POST 'http://127.0.0.1:9003/zhipuai/ocr' \
  --form 'file=@example.png' \
  --form 'tool_type=hand_write' \
  --form 'language_type=CHN_ENG' \
  --form 'probability=true'
```

返回 `JsonResult<ZhipuaiOcrResponse>`：

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "task_id": "ce2641ced3e34e67b47f3b0feeb25aee",
    "status": "succeeded",
    "message": "成功",
    "words_result_num": 1,
    "words_result": [
      { "location": { "left": 79, "top": 122, "width": 1483, "height": 182 }, "words": "你好,世界!" }
    ]
  }
}
```

| 状态 | 说明 |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 参数不满足官方约束（如文件为空 / 超过 8M、扩展名不支持、`tool_type` 非 `hand_write`、`language_type` 不在白名单） |
| `code=500` | 未开启 `bytedesk.debug`、未配置 API Key，或智谱接口调用失败 |

## 在代码中调用

```java
@Autowired
private ZhipuaiOcrService ocrService;

// MultipartFile 场景：包装为 ByteArrayResource（不落盘）
MultipartFile file = ...;
ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
    @Override
    public String getFilename() {
        return file.getOriginalFilename();
    }
};

// 完整参数
ZhipuaiOcrResponse response = ocrService.recognize(
        resource, file.getOriginalFilename(),
        ZhipuaiOcrService.TOOL_TYPE_HAND_WRITE,   // 固定 hand_write
        ZhipuaiOcrService.LANGUAGE_CHN_ENG,       // 可选，默认 CHN_ENG
        true);                                     // 可选，返回置信度

// 便捷重载：手写体识别，中英文混合，不返回置信度
ZhipuaiOcrResponse simple = ocrService.recognize(resource, file.getOriginalFilename());

// 直接拿到拼接后的纯文本（各行以 \n 分隔）
String text = simple.getPlainText();

// 本地文件场景：FileSystemResource 同样可用
ZhipuaiOcrResponse fromDisk = ocrService.recognize(
        new FileSystemResource("/tmp/handwritten.png"), "handwritten.png");

// 未配置 API Key 时为 false，可用于降级
boolean available = ocrService.isAvailable();
```

## 实现说明

- **base-url 规范化**：复用根包 `ZhipuaiUrlUtils#normalizeBaseUrl`，自动补齐 `/v4` 与结尾 `/`，兼容管理后台常见的 `https://open.bigmodel.cn/api/paas` 写法。
- **multipart 转发**：使用 `MultipartBodyBuilder` 构建 `multipart/form-data`，`file` part 以 `Resource` 形式透传，上传字节无需先写入临时文件。
- **响应解析**：先以 `String` 取回原始 JSON，再用 Jackson 2 `ObjectMapper` 反序列化为强类型，绕开 Spring 7 Jackson 3 `HttpMessageConverter` 与本仓库 Jackson 2 类型不兼容的问题（与 `managedagent` / `rerank` / `websearch` 子包处理方式一致）。
- **异常传播**：参数错误抛 `IllegalArgumentException`；未配置 Key 抛 `IllegalStateException`；智谱接口失败抛 `RestClientException`，均由 Controller 统一转为 `JsonResult` 错误响应。
- **计费**：按识别页数收费，当前支持单次单页识别（0.01 元 / 次）。
