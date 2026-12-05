# billing — 账单（占位）

> **当前为占位实现**：所有接口返回 503 `NOT_CONFIGURED`，不发起任何上游调用。

## 原因

官方 SDK `com.alibabacloud:modelstudio-20260210` 在 2026-12-02 核实时尚未发布到 Maven Central。账单接口（`GetBillingOverview` / `GetBillingTrend`）依赖该 SDK 的签名与参数编码，在无法引入并核验之前不做猜测实现。

- 官方文档：<https://help.aliyun.com/zh/model-studio/api-modelstudio-2026-02-10-getbillingoverview>

## 类

| 类 | 说明 |
| --- | --- |
| `AliyunBillingService` | 统一抛 `NOT_CONFIGURED` |
| `AliyunBillingProperties` | 预留配置 |
| `AliyunBillingController` | REST 入口 |

## 端点

| 方法 | 路径 | 当前行为 |
| --- | --- | --- |
| GET | `/api/v1/aliyun/billing/overview` | 503 |
| GET | `/api/v1/aliyun/billing/trend` | 503 |

## 解除占位的条件

1. 官方 SDK 可从 Maven Central 引入；
2. 核验 endpoint、签名方式、参数编码；
3. 补充 MockWebServer 测试与权限（账单属敏感数据，应限管理员）。
