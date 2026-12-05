# Zhipuai Web Search

智谱 **网络搜索（Web Search API）** 子包。调用专为大模型设计的搜索引擎，在传统网页读取、排序能力基础上增强了意图识别，返回适合 LLM 处理的结构化结果（标题 / URL / 摘要 / 网站名称 / 图标 / 发布时间等）。适用于智能问答、信息检索、Agent 联网工具等场景。

- 接口文档：<https://docs.bigmodel.cn/api-reference/工具-api/网络搜索>
- 使用指南：<https://docs.bigmodel.cn/cn/guide/tools/web-search>
- 接口地址：`POST https://open.bigmodel.cn/api/paas/v4/web_search`
- 鉴权方式：`Authorization: Bearer {api-key}`

> z-ai-sdk（0.3.5）的 `WebSearchRequest` 缺少官方文档中标记为必填的 `search_intent` 字段，因此本包不走 SDK，而是通过 `RestClient` 直接调用开放平台 HTTP 接口，以完整支持文档中的全部参数。

## 文件说明

| 文件 | 说明 |
| --- | --- |
| `ZhipuaiWebSearchRequest.java` | 请求 DTO，覆盖官方全部请求参数，`@JsonProperty` 做下划线映射，内置引擎 / 时间范围 / 内容长度常量 |
| `ZhipuaiWebSearchResponse.java` | 响应 DTO，含 `search_intent[]` 与 `search_result[]`（`title` / `content` / `link` / `media` / `icon` / `refer` / `publish_date`） |
| `ZhipuaiWebSearchService.java` | 核心 Service：参数校验 + HTTP 调用 + 响应反序列化 |
| `ZhipuaiWebSearchRestController.java` | REST 接口 `POST /zhipuai/web-search`，仅在 `bytedesk.debug=true` 时可用 |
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
| `search_query` | string | 是 | 搜索内容，建议不超过 `70` 个字符 |
| `search_engine` | string | 是 | 搜索引擎编码：`search_std`（智谱基础版）、`search_pro`（智谱高阶版）、`search_pro_sogou`（搜狗）、`search_pro_quark`（夸克） |
| `search_intent` | boolean | 是 | 是否进行意图识别：`true` 有搜索意图后才搜索；`false` 跳过识别直接搜索。默认 `false` |
| `count` | integer | 否 | 返回条数，范围 `1-50`，默认 `10`。`search_pro_sogou` 可选 `10/20/30/40/50`；同时指定 `search_domain_filter` 与 `search_recency_filter` 时 `count` 不生效 |
| `search_domain_filter` | string | 否 | 仅返回指定白名单域名的内容，如 `www.example.com` |
| `search_recency_filter` | string | 否 | 时间范围：`oneDay` / `oneWeek` / `oneMonth` / `oneYear` / `noLimit`（默认） |
| `content_size` | string | 否 | 返回网页内容长度：`medium`（摘要，默认）/ `high`（详细） |
| `request_id` | string | 否 | 请求唯一标识，长度 `6~64` 个字符，未提供时平台自动生成 |
| `user_id` | string | 否 | 终端用户唯一 ID，长度 `6~128` 个字符 |

以上约束由 `ZhipuaiWebSearchService#validate` 在调用前校验，不满足时抛出 `IllegalArgumentException`，接口返回 `code=400`。

## 响应结构

```json
{
  "id": "20250526201557dda85ca6801b467b",
  "created": 1748261757,
  "request_id": "20250526201557dda85ca6801b467b",
  "search_intent": [
    {
      "query": "搜索2025年4月的财经新闻",
      "intent": "SEARCH_ALWAYS",
      "keywords": "2025年4月 财经新闻"
    }
  ],
  "search_result": [
    {
      "title": "2025年5月23日财经早资讯",
      "content": "一、1-4月我国对外直接投资575.4亿美元，同比增长7.5%……",
      "link": "https://www.sohu.com/a/897879632_121123890",
      "media": "搜狐",
      "icon": "https://sfile.chatglm.cn/searchImage/sohu_icon_new.jpg",
      "refer": "ref_1",
      "publish_date": "2025-05-23"
    }
  ]
}
```

`search_intent[].intent` 取值：`SEARCH_ALL`（搜索全网）、`SEARCH_NONE`（无搜索意图）、`SEARCH_ALWAYS`（强制搜索模式，`search_intent=false` 时返回此值）。

## 接口

### 网络搜索

`POST http://127.0.0.1:9003/zhipuai/web-search`

```bash
curl -X POST http://127.0.0.1:9003/zhipuai/web-search \
  -H "Content-Type: application/json" \
  -d '{
    "search_engine": "search_pro",
    "search_query": "搜索2025年4月的财经新闻",
    "count": 15,
    "search_domain_filter": "www.sohu.com",
    "search_recency_filter": "noLimit",
    "content_size": "high"
  }'
```

返回 `JsonResult<ZhipuaiWebSearchResponse>`：

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": "20250526201557dda85ca6801b467b",
    "search_intent": [{ "query": "…", "intent": "SEARCH_ALWAYS", "keywords": "…" }],
    "search_result": [{ "title": "…", "content": "…", "link": "https://…", "media": "搜狐", "refer": "ref_1" }]
  }
}
```

| 状态 | 说明 |
| --- | --- |
| `code=200` | 成功 |
| `code=400` | 参数不满足官方约束（如 `search_query` 为空、`search_engine` 不在白名单、`count` 超出范围） |
| `code=500` | 未开启 `bytedesk.debug`、未配置 API Key，或智谱接口调用失败 |

智谱侧可能的业务错误码：`1701` 并发已达上限、`1702` 无可用搜索引擎、`1703` 搜索引擎未返回有效数据；余额不足为 `1113`。这些错误以 `RestClientException` 抛出，由 Controller 转为 `code=500` 并携带智谱返回的错误信息。

## 在代码中调用

```java
@Autowired
private ZhipuaiWebSearchService webSearchService;

// 完整参数
ZhipuaiWebSearchRequest request = new ZhipuaiWebSearchRequest();
request.setSearchQuery("搜索2025年4月的财经新闻");
request.setSearchEngine(ZhipuaiWebSearchRequest.ENGINE_PRO);
request.setSearchIntent(false);
request.setCount(15);
request.setSearchDomainFilter("www.sohu.com");
request.setSearchRecencyFilter(ZhipuaiWebSearchRequest.RECENCY_NO_LIMIT);
request.setContentSize(ZhipuaiWebSearchRequest.CONTENT_SIZE_HIGH);
ZhipuaiWebSearchResponse response = webSearchService.search(request);

// 便捷重载：search_std、默认条数、不做意图识别
ZhipuaiWebSearchResponse simple = webSearchService.search("今天的科技新闻");

// 便捷重载：指定引擎与条数
ZhipuaiWebSearchResponse top = webSearchService.search("今天的科技新闻", ZhipuaiWebSearchRequest.ENGINE_PRO, 20);

// 未配置 API Key 时为 false，可用于降级
boolean available = webSearchService.isAvailable();
```

## 实现说明

- **base-url 规范化**：复用根包 `ZhipuaiUrlUtils#normalizeBaseUrl`，自动补齐 `/v4` 与结尾 `/`，兼容管理后台常见的 `https://open.bigmodel.cn/api/paas` 写法。
- **响应解析**：先以 `String` 取回原始 JSON，再用 Jackson 2 `ObjectMapper` 反序列化为强类型，绕开 Spring 7 Jackson 3 `HttpMessageConverter` 与本仓库 Jackson 2 类型不兼容的问题（与 `managedagent` / `rerank` 子包处理方式一致）。
- **异常传播**：参数错误抛 `IllegalArgumentException`；未配置 Key 抛 `IllegalStateException`；智谱接口失败抛 `RestClientException`，均由 Controller 统一转为 `JsonResult` 错误响应。
- **与 SDK 的差异**：SDK 0.3.5 的 `WebSearchRequest` 额外提供 `includeImage` 字段但缺少 `search_intent`；本包以官方文档为准，未实现 `includeImage`。
