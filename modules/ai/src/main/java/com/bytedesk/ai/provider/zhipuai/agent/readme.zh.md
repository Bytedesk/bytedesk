# Agent（内嵌智能体）

调试接口，需 `bytedesk.debug=true` 且已配置 `spring.ai.zhipuai.api-key`。Agent API 使用 `/api/v1` 基址，
从 `spring.ai.zhipuai.base-url` 推导 scheme + host + port。本包面向**内嵌智能体**
（如 `general_translation`、`slides_glm_agent`），与同级 `managedagent` 包（Managed Agents）不同。

| 方法 | 本地路径 | 上游 | 说明 |
| --- | --- | --- | --- |
| POST | `/zhipuai/agent/chat` | `POST /api/v1/agents` | 智能体对话；`stream=true` 返回 SSE |
| POST | `/zhipuai/agent/conversation` | `POST /api/v1/agents/conversation` | 对话历史（仅 `slides_glm_agent`） |
| POST | `/zhipuai/agent/async-result` | `POST /api/v1/agents/async-result` | 查询异步任务（`success` / `failed` / `pending`） |

`messages[].content` 为 oneOf（string / 内容块 / 内容块数组），以 `Object` 透传。`stream=true` 时
每条 SSE `data:` 为智谱原始分片 JSON。上游 `{"error":{"code","message"}}` 会作为错误抛出，不会伪装成空成功。

```sh
curl -X POST http://localhost:9003/zhipuai/agent/chat \
  -H 'Content-Type: application/json' \
  -d '{"agent_id":"general_translation","messages":[{"role":"user","content":"你好"}],"custom_variables":{"source_lang":"auto","target_lang":"en"}}'
```

真实上游尚未验收。不要切回 z-ai SDK 模型。
