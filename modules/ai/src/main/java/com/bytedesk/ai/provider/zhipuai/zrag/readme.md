# Zrag (Q&A agent streaming)

This debugging endpoint requires `bytedesk.debug=true` and a configured
`spring.ai.zhipuai.api-key`. The zrag API uses the `/api/zrag` base URL, derived
from `spring.ai.zhipuai.base-url` (scheme + host + port).

| Method | Local path | Upstream | Purpose |
| --- | --- | --- | --- |
| POST | `/zhipuai/zrag/chat` | `POST /api/zrag/agent/chat` | ReAct Q&A agent over knowledge bases; always SSE |

`messages` (role `user`) and `retrieval.know_ids` are required. Each SSE `data:` is a
raw upstream event whose `type` is one of `session_created / reasoning / thought /
tool_call / tool_result / answer / done / error`; the stream ends on `done` or `error`.

To continue a conversation, send the `X-Session-Id` request header. If the upstream
returns a session id it is passed back to the client in the `X-Session-Id` response
header. A failed upstream handshake (non-2xx) is reported as an error before any
stream is opened.

```sh
curl -N -X POST http://localhost:9003/zhipuai/zrag/chat \
  -H 'Content-Type: application/json' \
  -d '{"messages":[{"role":"user","content":"公司的年假制度是什么？"}],"retrieval":{"know_ids":["kb-id"]}}'
```

Real upstream behavior has not yet been verified. Do not switch back to z-ai SDK models.
