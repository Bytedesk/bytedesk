# Zhipuai Rerank

智谱 **文本重排序（Rerank）** 子包。接收用户查询文本与候选文本列表，由模型计算候选文本与查询的相关性得分并按分数降序返回，适用于智能问答、信息检索、知识库 `chunk_rerank` 等 RAG 场景。

- 官方文档：<https://docs.bigmodel.cn/api-reference/模型-api/文本重排序>
- 接口地址：`POST https://open.bigmodel.cn/api/paas/v4/rerank`
- 鉴权方式：`Authorization: Bearer {api-key}`

> z-ai-sdk（0.3.5）尚未封装 rerank 接口，因此本包不走 SDK，而是通过 `RestClient` 直接调用开放平台 HTTP 接口。

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ZhipuaiRerankRequest.java` | 请求 DTO，覆盖官方全部请求参数，`@JsonProperty` 做下划线映射 |
| `ZhipuaiRerankResponse.java` | 响应 DTO，含 `results[]`（`document` / `index` / `relevance_score` / `raw_score`）与 `usage` |
| `ZhipuaiRerankService.java` | 核心 Service：参数校验 + HTTP 调用 + 响应反序列化 |
| `ZhipuaiRerankRestController.java` | REST 接口 `POST /zhipuai/rerank`，仅在 `bytedesk.debug=true` 时可用 |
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
| `model` | string | 否 | 模型编码，默认 `rerank` |
| `query` | string | 是 | 查询文本，最大长度 `4096` 字符 |
| `top_n` | integer | 否 | 返回得分最高的前 n 条，默认 `0` 返回所有 |
| `documents` | string[] | 是 | 候选文本数组，最多 `128` 条，单条最大 `4096` 字符 |
| `return_documents` | boolean | 否 | 是否返回原始文本，默认 `false` |
| `return_raw_scores` | boolean | 否 | 是否返回原始分数，默认 `false` |
| `request_id` | string | 否 | 请求唯一标识，长度 `6~64` 个字符，未提供时平台自动生成 |
| `user_id` | string | 否 | 终端用户唯一 ID |

以上约束由 `ZhipuaiRerankService#validate` 在调用前校验，不满足时抛出 `IllegalArgumentException`，接口返回 `code=400`。

## 响应结构

```json
{
  "id": "20241120141244890ab4ee4af84acf",
  "request_id": "1111111111",
  "created": 1732083164,
  "results": [
    {
      "document": "Washington, D.C. is the capital of the United States.",
      "index": 1,
      "relevance_score": 0.99866986,
      "raw_score": null
    }
  ],
  "usage": {
    "prompt_tokens": 72,
    "total_tokens": 72
  }
}
```

`results` 已按 `relevance_score` 降序排列；`index` 为该条文本在请求 `documents` 中的下标。

## 接口

### 文本重排序

`POST http://127.0.0.1:9003/zhipuai/rerank`

```bash
curl -X POST http://127.0.0.1:9003/zhipuai/rerank \
  -H "Content-Type: application/json" \
  -d '{
    "query": "查询候选文本A",
    "top_n": 4,
    "return_documents": true,
    "documents": ["需要打分的候选文本A", "需要打分的候选文本B"]
  }'
```

返回 `JsonResult<ZhipuaiRerankResponse>`：

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "20241120141244890ab4ee4af84acf",
    "results": [
      { "document": "需要打分的候选文本A", "index": 0, "relevance_score": 0.98 }
    ],
    "usage": { "prompt_tokens": 20, "total_tokens": 20 }
  }
}
```

| 状态 | 说明 |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 参数不满足官方约束（如 `documents` 为空、`query` 超长） |
| `code=500` | 未开启 `bytedesk.debug`、未配置 API Key，或智谱接口调用失败（如余额不足 `1113`） |

## 在代码中调用

```java
@Autowired
private ZhipuaiRerankService rerankService;

// 完整参数
ZhipuaiRerankRequest request = new ZhipuaiRerankRequest();
request.setQuery(query);
request.setDocuments(documents);
request.setTopN(5);
request.setReturnDocuments(true);
ZhipuaiRerankResponse response = rerankService.rerank(request);

// 便捷重载：默认模型，返回全部
ZhipuaiRerankResponse all = rerankService.rerank(query, documents);

// 便捷重载：只取前 topN 条
ZhipuaiRerankResponse top = rerankService.rerank(query, documents, 5);

// 未配置 API Key 时为 false，可用于降级
boolean available = rerankService.isAvailable();
```

## 实现说明

- **base-url 规范化**：复用根包 `ZhipuaiUrlUtils#normalizeBaseUrl`，自动补齐 `/v4` 与结尾 `/`，兼容管理后台常见的 `https://open.bigmodel.cn/api/paas` 写法。
- **响应解析**：先以 `String` 取回原始 JSON，再用 Jackson 2 `ObjectMapper` 反序列化为强类型，绕开 Spring 7 Jackson 3 `HttpMessageConverter` 与本仓库 Jackson 2 类型不兼容的问题（与 `managedagent` 子包处理方式一致）。
- **异常传播**：参数错误抛 `IllegalArgumentException`；未配置 Key 抛 `IllegalStateException`；智谱接口失败抛 `RestClientException`，均由 Controller 统一转为 `JsonResult` 错误响应。
