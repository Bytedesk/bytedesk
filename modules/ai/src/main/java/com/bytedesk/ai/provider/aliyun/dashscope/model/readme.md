# dashscope/model — 模型管理

百炼模型列表、限流（QPM / TPM）与业务空间模型授权。

- 官方文档：<https://help.aliyun.com/zh/model-studio/getting-started/models>
- 规划文档：`docs/plans/done/2026-12-02-aliyun-bailian-rest-api-expansion-plan.md`（E14–E18）

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeModelService` | `GET /api/v1/models`（数组型参数以<b>重复参数名</b>传递）、限流查询 / 更新、授权查询 / 更新 |
| `DashscopeModelRequests` | 请求 DTO |
| `DashscopeModelController` | REST 入口 |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/v1/aliyun/dashscope/models` | 模型列表 |
| GET / POST | `/api/v1/aliyun/dashscope/models/limits` | 限流查询 / 更新（更新仅管理员） |
| GET / POST | `/api/v1/aliyun/dashscope/models/permissions` | 授权查询 / 更新（更新仅管理员） |

## 约束

- 数组型参数如 `capabilities=TG&capabilities=Reasoning`。
- **`finetune` 字段名（`finetune` vs `fine_tune`）官方文档存在冲突，尚在核验**；更新授权前请先以实际响应确认。
