# Zrag（问答 Agent 流式）

调试接口，需 `bytedesk.debug=true` 且已配置 `spring.ai.zhipuai.api-key`。zrag API 使用 `/api/zrag` 基址，
从 `spring.ai.zhipuai.base-url` 推导 scheme + host + port。

| 方法 | 本地路径 | 上游 | 说明 |
| --- | --- | --- | --- |
| POST | `/zhipuai/zrag/chat` | `POST /api/zrag/agent/chat` | 基于知识库的 ReAct 问答 Agent；固定 SSE |

`messages`（role 为 `user`）与 `retrieval.know_ids` 必填。每条 SSE `data:` 为智谱原始事件，`type` ∈
`session_created / reasoning / thought / tool_call / tool_result / answer / done / error`；
流在 `done` 或 `error` 时结束。

续聊时通过请求头 `X-Session-Id` 传入会话 ID；若上游返回会话 ID，则通过同名响应头透传给客户端。
上游握手失败（非 2xx）会在开流前直接报错。

```sh
curl -N -X POST http://localhost:9003/zhipuai/zrag/chat \
  -H 'Content-Type: application/json' \
  -d '{"messages":[{"role":"user","content":"公司的年假制度是什么？"}],"retrieval":{"know_ids":["kb-id"]}}'
```

真实上游尚未验收。不要切回 z-ai SDK 模型。
