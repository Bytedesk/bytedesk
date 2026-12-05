# DeepSeek 工具（搜索 / 抓取）

DeepSeek **独立网页工具**：网页搜索（`POST /v1/tools/search`）与网页抓取（`POST /v1/tools/fetch`），分别返回结构化结果和 Markdown 正文。

- 接口文档：[网页搜索](https://api-docs.deepseek.com/zh-cn/api/search/)、[网页抓取](https://api-docs.deepseek.com/zh-cn/api/fetch/)
- 使用指南：<https://api-docs.deepseek.com/zh-cn/guides/search>
- 上游基址：`https://api.deepseek.com/v1/tools/*`
- 鉴权：`Authorization: Bearer {api-key}`

> 这两个是**独立 HTTP 接口**，按成功请求次数计费。与对话补全请求内声明的托管工具 `deepseek_web_search` / `deepseek_read_url` 是两条不同链路（后者由 `DeepSeekChatModel` 处理）。通过 `RestClient` 直连，不要切回 SDK 模型。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekSearchRequest.java` | `query`（必填，1~128 字符）、`count`（1~50，默认 10）、`ori_question`、`localization`、`need_content` |
| `DeepseekSearchResponse.java` | `results[]`：`rerank_score` / `title` / `url` / `snippet` / `summary` / `content` / `site_name` / `site_icon` / `date` / `authority` |
| `DeepseekSearchService.java` | 搜索服务：校验 + JSON 调用 + 解析 |
| `DeepseekSearchRestController.java` | `POST /deepseek/tools/search`，仅 debug 可用 |
| `DeepseekFetchRequest.java` | `url`（必填） |
| `DeepseekFetchResponse.java` | `title` / `content`（Markdown） |
| `DeepseekFetchService.java` | 抓取服务：URL 校验 + JSON 调用 + 解析 |
| `DeepseekFetchRestController.java` | `POST /deepseek/tools/fetch`，仅 debug 可用 |
| `package-info.java` | 包说明 |

## 配置

复用 DeepSeek 根包配置（`spring.ai.deepseek.api-key` / `base-url`），见 [../file/readme.zh.md](../file/readme.zh.md)。两个接口都接受可选 `providerUid` 查询参数。

## 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/deepseek/tools/search` | 网页搜索 |
| POST | `/deepseek/tools/fetch` | 抓取网页为 Markdown |

### 搜索参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `query` | string | 是 | 1~128 个 Unicode 字符；支持 `site:`、`-site:`、`lang:`、`after:`、`before:`、引号 |
| `count` | integer | 否 | 1~50，默认 10 |
| `ori_question` | string | 否 | 触发搜索的原始问题，1~128 字符，有助于理解意图 |
| `localization` | string | 否 | 用于本地化结果的 IP |
| `need_content` | boolean | 否 | 是否在 `content` 中返回正文；默认 `false`（此时 `content=""`） |

### 抓取参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `url` | string | 是 | ≤8192 字符，含 host 的 http/https，不含用户名密码 |

## 示例

```bash
# 搜索 5 条，不返回正文
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/search' \
  --header 'Content-Type: application/json' \
  --data '{"query":"DeepSeek API documentation","count":5,"need_content":false}'

# 限定站点并返回正文
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/search' \
  --header 'Content-Type: application/json' \
  --data '{"query":"DeepSeek site:github.com","count":10,"need_content":true}'

# 抓取网页为 Markdown
curl --request POST 'http://127.0.0.1:9003/deepseek/tools/fetch' \
  --header 'Content-Type: application/json' \
  --data '{"url":"https://api-docs.deepseek.com/zh-cn/"}'
```

## 错误

HTTP 200 + `JsonResult`：参数错误 → `code=400`；上游错误透传状态码（`402` 余额不足、`404` 抓不到正文、`413` 体过大、`429` QPS 限制）及上游 `error.message`；其它异常 → `code=500`。按官方指南，仅对 `408` / `429` / `5xx` 重试。
