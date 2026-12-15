# DeepSeek Balance

DeepSeek **account balance** (`GET /user/balance`). Reports whether the account can call the API and the per-currency breakdown into granted and topped-up balance.

- API reference: <https://api-docs.deepseek.com/zh-cn/api/get-user-balance/>
- Upstream: `GET https://api.deepseek.com/user/balance`, `Authorization: Bearer {api-key}`

> Amounts are **strings** upstream (`"110.00"`). They are kept as strings — not parsed to numbers — to avoid precision or format loss.

## Files

| File | Description |
| --- | --- |
| `DeepseekBalanceResponse.java` | `is_available` + `balance_infos[]{currency, total_balance, granted_balance, topped_up_balance}` |
| `DeepseekBalanceService.java` | `getBalance()` — GET + parsing |
| `DeepseekBalanceRestController.java` | `GET /deepseek/user/balance`, debug only |
| `DeepseekProviderBalanceRestController.java` | Admin balance lookup for a specific provider |
| `package-info.java` | Package description |

## Configuration

Reuses the DeepSeek root-package configuration (`spring.ai.deepseek.api-key` / `base-url`); optional `providerUid` query parameter.

## Endpoint

| Method | Path | Response |
| --- | --- | --- |
| GET | `/deepseek/user/balance` | `JsonResult<DeepseekBalanceResponse>` |
| GET | `/api/v1/provider/deepseek/balance?providerUid=...` | Admin balance lookup; requires authentication and `LLM_PROVIDER_READ` |

The admin endpoint requires a configured provider API key and does not fall back to the global key. Organization providers are limited to users in that organization or superusers; platform providers are limited to superusers.

| Field | Meaning |
| --- | --- |
| `is_available` | Whether the account has balance to call the API |
| `balance_infos[].currency` | `CNY` or `USD` |
| `balance_infos[].total_balance` | Total available balance (granted + topped-up) |
| `balance_infos[].granted_balance` | Non-expired granted balance |
| `balance_infos[].topped_up_balance` | Topped-up balance |

## Example

```bash
curl 'http://127.0.0.1:9003/deepseek/user/balance'
```

## Errors

HTTP 200 + `JsonResult`: upstream errors pass through their status (`401` auth) with the upstream `error.message`; unexpected failures → `code=500`.
