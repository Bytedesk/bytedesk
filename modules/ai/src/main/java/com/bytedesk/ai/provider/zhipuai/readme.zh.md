# readme.zh.md

所有智谱集成都直接调用 REST API（`RestClient` / JDK WebSocket），不再使用 z-ai SDK 模型。
生产 Java 源码中已无 `ai.z.openapi` 导入；`zai-sdk` 依赖本身仍保留在 pom 中，待 P4 重新验证构建后删除。

Controller 接口仅在 `bytedesk.debug=true` 时开放：

| 包 | 基路径 | 说明 |
| --- | --- | --- |
| chat / embedding | — | Spring AI 适配；Bean 名不变（`bytedeskZhipuaiChatModel`、`zhiPuAiEmbeddingModel`） |
| reader、moderation | `/zhipuai/web-reader`、`/zhipuai/moderation` | P1 |
| file、batch | `/zhipuai/file`、`/zhipuai/batch` | P1；文件列表须指定 `purpose`；内容下载仅支持 batch 文件 |
| fileparser | `/zhipuai/file-parser` | P2；同步解析使用 `prime-sync` |
| knowledge | `/zhipuai/knowledge` | P2；15 个接口，基址 `/api/llm-application/open`，全模态检索走 `/api/zrag` |
| agent | `/zhipuai/agent` | P3；内嵌智能体，基址 `/api/v1`（与 `managedagent` 不同） |
| zrag | `/zhipuai/zrag` | P3；基于 `/api/zrag` 的 ReAct 问答流；`X-Session-Id` 用于续聊 |
| realtime | `/ws/zhipuai/realtime` | P3；WebSocket 桥接，默认关闭 |

实施与验收状态见 [智谱 REST 规划](../../../../../../../../../docs/plans/done/2026-12-02-zhipuai-rest-api-expansion-plan.md)。
真实上游尚未验收。
