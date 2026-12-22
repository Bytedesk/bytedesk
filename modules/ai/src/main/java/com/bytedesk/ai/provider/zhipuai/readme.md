# readme

All Zhipuai integrations call the REST API directly (`RestClient` / JDK WebSocket)
rather than z-ai SDK models. No production Java source imports `ai.z.openapi` any
more; the `zai-sdk` dependency itself is still declared and is removed in P4 after
the build is re-verified.

Controller endpoints require `bytedesk.debug=true`:

| Package | Base path | Notes |
| --- | --- | --- |
| chat / embedding | — | Spring AI adapters; bean names unchanged (`bytedeskZhipuaiChatModel`, `zhiPuAiEmbeddingModel`) |
| reader, moderation | `/zhipuai/web-reader`, `/zhipuai/moderation` | P1 |
| file, batch | `/zhipuai/file`, `/zhipuai/batch` | P1; file listing requires `purpose`; content download is for batch files |
| fileparser | `/zhipuai/file-parser` | P2; synchronous parsing uses `prime-sync` |
| knowledge | `/zhipuai/knowledge` | P2; 15 endpoints on `/api/llm-application/open`, multimodal retrieval on `/api/zrag` |
| agent | `/zhipuai/agent` | P3; embedded agents on `/api/v1` (distinct from `managedagent`) |
| zrag | `/zhipuai/zrag` | P3; ReAct Q&A streaming on `/api/zrag`; `X-Session-Id` for follow-ups |
| realtime | `/ws/zhipuai/realtime` | P3; WebSocket bridge, disabled by default |

Implementation and acceptance status are tracked in the
[Zhipuai REST plan](../../../../../../../../../docs/plans/done/2026-12-02-zhipuai-rest-api-expansion-plan.md).
Real upstream behavior has not yet been verified.
