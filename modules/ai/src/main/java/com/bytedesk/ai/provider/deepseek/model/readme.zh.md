# DeepSeek 模型列表

DeepSeek **模型列表**（`GET /models`）。返回当前可用模型及其机器可读元数据——展示名称、上下文窗口、输出上限、输入 / 输出模态、支持的推理强度档位、按协议声明的能力。

- 接口文档：<https://api-docs.deepseek.com/zh-cn/api/list-models/>
- 当前模型与价格：<https://api-docs.deepseek.com/zh-cn/quick_start/pricing>
- 上游：`GET https://api.deepseek.com/models`，`Authorization: Bearer {api-key}`

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekModel.java` | `id` / `object` / `owned_by`（必填）+ 可选 `name` / `context_window` / `max_output_tokens` / `input_modalities` / `output_modalities` / `effort{supported_levels, default_level}` / `api_capabilities{<protocol>:{…}}` |
| `DeepseekModelListResponse.java` | `object: list` + `data[]` |
| `DeepseekModelService.java` | `list()` —— GET + 解析 |
| `DeepseekModelRestController.java` | `GET /deepseek/models`，仅 debug 可用 |
| `package-info.java` | 包说明 |

`api_capabilities` 下的字段因协议而异（`anthropic_messages` → `system_prompt_update`、`tool_update`；其它协议可能出现别的字段），因此保留为通用 Map 而非强类型。

## 配置

复用 DeepSeek 根包配置（`spring.ai.deepseek.api-key` / `base-url`），支持可选 `providerUid` 查询参数。

## 接口

| 方法 | 路径 | 响应 |
| --- | --- | --- |
| GET | `/deepseek/models` | `JsonResult<DeepseekModelListResponse>` |

### 关键字段

| 字段 | 含义 |
| --- | --- |
| `context_window` | token 总容量（输入 + 输出） |
| `max_output_tokens` | 服务端允许单次响应 `max_tokens` 的上限 |
| `input_modalities` | `text`、`image`（哪些模型接受图片） |
| `effort.supported_levels` | 开启思考时 `reasoning_effort` 可接受的取值（不含 `none`） |
| `effort.default_level` | 请求未指定 `reasoning_effort` 时的服务端默认值；仅服务端定义了才返回 |
| `api_capabilities.anthropic_messages.system_prompt_update` | `leading-only` —— 只有开头 system 生效；`in-history` —— 后续 `system` 消息可更新提示词 |
| `api_capabilities.anthropic_messages.tool_update` | `leading-only` —— 工具变化需重发完整 `tools`；`addition-only` —— 延迟加载的工具经 `tool_addition` / `tool_reference` 加载 |

## 示例

```bash
curl 'http://127.0.0.1:9003/deepseek/models'
```

## 错误

HTTP 200 + `JsonResult`：上游错误透传状态码（`401` 鉴权、`429` 限速）及上游 `error.message`；其它异常 → `code=500`。
