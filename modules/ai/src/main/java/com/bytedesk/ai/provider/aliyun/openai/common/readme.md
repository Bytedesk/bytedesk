# openai/common — 共享基础设施

被 `openai/` 多个功能子包共用的类，不属于任何单一功能。

| 类 | 说明 |
| --- | --- |
| `AliyunOpenaiResponseUrlUtils` | OpenAI 兼容 `baseUrl` 规范化（统一到 `/compatible-mode/v1`；兼容业务空间专属域名、共享域名、自定义代理前缀） |
| `AliyunOpenaiRerankUrlUtils` | 重排专用 `baseUrl` 规范化（`/compatible-api/v1/reranks` 路径） |
| `AliyunOpenaiProviderConnection` | 从 `RobotLlm` / `providerUid` 解析 provider，校验类型并解析 Key / baseUrl；供 Spring AI 集成层使用 |
| `AliyunOpenaiProviderException` | provider 解析失败异常 |

不要把某个功能特有的工具类放进本包；只有被 ≥ 2 个不相关子包共用的才归这里。
