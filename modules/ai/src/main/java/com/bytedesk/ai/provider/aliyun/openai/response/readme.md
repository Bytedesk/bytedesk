# openai/response — Responses API

OpenAI 兼容 Responses API（`/compatible-mode/v1/responses`）。Spring AI 的 `OpenAiResponsesChatModel` 只封装 call / stream，retrieve / delete / input_items 无对应封装，故直接走 `RestClient`。

## 类

| 类 | 说明 |
| --- | --- |
| `AliyunOpenaiResponseService` | 创建（同步 / SSE）、查询、删除、input items 列表 |
| `AliyunOpenaiResponse` / `CreateRequest` / `Deleted` / `InputItemList` / `StreamEvent` | DTO |
| `AliyunOpenaiResponseRestController` | REST 入口，**历史路径** |

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/aliyun/openai/response` | 创建；`stream=true` 返回 SSE |
| GET | `/aliyun/openai/response/{responseId}` | 查询 |
| GET | `/aliyun/openai/response/{responseId}/input-items` | input items |
| DELETE | `/aliyun/openai/response/{responseId}` | 删除 |
| GET | `/aliyun/openai/response/config` | 排障：当前生效端点 |

## 注意

- 路径是 `/aliyun/openai/response`（**不在** `/api/v1/aliyun/openai` 下），为历史遗留，**不改**。
- 本包与同级的其他 `openai/*` 子包路径前缀不同，前端对接时勿混淆。
