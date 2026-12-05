# Agent (embedded agents)

These debugging endpoints require `bytedesk.debug=true` and a configured
`spring.ai.zhipuai.api-key`. The Agent API uses the `/api/v1` base URL, derived
from `spring.ai.zhipuai.base-url` (scheme + host + port). This package targets
the **embedded agents** such as `general_translation` and `slides_glm_agent`;
it is distinct from the sibling `managedagent` package (Managed Agents).

| Method | Local path | Upstream | Purpose |
| --- | --- | --- | --- |
| POST | `/zhipuai/agent/chat` | `POST /api/v1/agents` | Chat with an agent; `stream=true` returns SSE |
| POST | `/zhipuai/agent/conversation` | `POST /api/v1/agents/conversation` | Conversation history (`slides_glm_agent` only) |
| POST | `/zhipuai/agent/async-result` | `POST /api/v1/agents/async-result` | Poll an async task (`success` / `failed` / `pending`) |

`messages[].content` is a oneOf (string / content part / array of parts) and is
passed through as `Object`. With `stream=true` each SSE `data:` is the raw upstream
chunk JSON. Upstream `{"error":{"code","message"}}` bodies are surfaced as errors,
not as empty successes.

```sh
curl -X POST http://localhost:9003/zhipuai/agent/chat \
  -H 'Content-Type: application/json' \
  -d '{"agent_id":"general_translation","messages":[{"role":"user","content":"你好"}],"custom_variables":{"source_lang":"auto","target_lang":"en"}}'
```

Real upstream behavior has not yet been verified. Do not switch back to z-ai SDK models.
