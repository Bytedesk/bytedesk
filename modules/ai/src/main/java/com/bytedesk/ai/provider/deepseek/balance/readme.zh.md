# DeepSeek 余额查询

DeepSeek **账户余额**（`GET /user/balance`）。返回账户是否有余额可供 API 调用，以及各币种的赠金 / 充值余额明细。

- 接口文档：<https://api-docs.deepseek.com/zh-cn/api/get-user-balance/>
- 上游：`GET https://api.deepseek.com/user/balance`，`Authorization: Bearer {api-key}`

> 上游金额字段为<b>字符串</b>（如 `"110.00"`）。这里保持字符串、不做数值解析，避免精度或格式损失。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekBalanceResponse.java` | `is_available` + `balance_infos[]{currency, total_balance, granted_balance, topped_up_balance}` |
| `DeepseekBalanceService.java` | `getBalance()` —— GET + 解析 |
| `DeepseekBalanceRestController.java` | `GET /deepseek/user/balance`，仅 debug 可用 |
| `DeepseekProviderBalanceRestController.java` | 管理端查询指定提供商余额 |
| `package-info.java` | 包说明 |

## 配置

复用 DeepSeek 根包配置（`spring.ai.deepseek.api-key` / `base-url`），支持可选 `providerUid` 查询参数。

## 接口

| 方法 | 路径 | 响应 |
| --- | --- | --- |
| GET | `/deepseek/user/balance` | `JsonResult<DeepseekBalanceResponse>` |
| GET | `/api/v1/provider/deepseek/balance?providerUid=...` | 管理端余额查询，需登录并拥有 `LLM_PROVIDER_READ` 权限 |

管理端接口要求提供商已配置 API Key；组织级提供商仅允许本组织用户或超级管理员查询，平台级提供商仅允许超级管理员查询。不使用全局 API Key 回退。

| 字段 | 含义 |
| --- | --- |
| `is_available` | 账户是否有余额可供 API 调用 |
| `balance_infos[].currency` | `CNY` 或 `USD` |
| `balance_infos[].total_balance` | 总的可用余额（赠金 + 充值） |
| `balance_infos[].granted_balance` | 未过期的赠金余额 |
| `balance_infos[].topped_up_balance` | 充值余额 |

## 示例

```bash
curl 'http://127.0.0.1:9003/deepseek/user/balance'
```

## 错误

HTTP 200 + `JsonResult`：上游错误透传状态码（`401` 鉴权）及上游 `error.message`；其它异常 → `code=500`。
