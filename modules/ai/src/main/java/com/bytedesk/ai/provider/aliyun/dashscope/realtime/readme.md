# dashscope/realtime — 实时音视频

百炼 Realtime：WebSocket 桥接、WebRTC SDP 转发、AOQ 连接凭证。后端持有长期 API Key，浏览器 / 客户端不接触。

- 官方文档：<https://docs.bailian.console.aliyun.com/zh/model-studio/realtime-api-overview>
- 规划文档：`docs/plans/2026-12-02-aliyun-bailian-intent-audio-video-plan.md`（P3）

## 类

| 类 | 说明 |
| --- | --- |
| `DashscopeRealtimeWebSocketHandler` | 透明桥接：上游注入 Bearer；双向文本 / 二进制透传；仅校验授权相关控制事件（`run-task.payload.model` / `session.update.session.model`）；帧大小上限 |
| `DashscopeRealtimeWebSocketConfig` | `spring.ai.aliyun.realtime.enabled=true` 时注册 `WS /ws/aliyun/realtime` |
| `DashscopeRealtimeHttpService` | 票据签发、SDP 转发、AOQ 凭证（不转发 `clientIp`） |
| `DashscopeRealtimeModels` | `WsTicketRequest/Response`、`AoqTokenRequest/Response` |
| `DashscopeRealtimeController` | REST 入口 |

共享基础类（票据、URL 解析、账本、控制事件校验）在 [`../../realtime/`](../../realtime/readme.md)。

## 端点

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/aliyun/dashscope/realtime/ws-ticket` | 申请短期一次性 WS 握手票据 |
| POST | `/api/v1/aliyun/dashscope/realtime/sdp?model=` | WebRTC SDP 交换（`application/sdp`） |
| POST | `/api/v1/aliyun/dashscope/realtime/aoq-token` | AOQ 连接凭证（`Cache-Control: no-store`） |
| WS | `/ws/aliyun/realtime?kind=realtime\|inference\|live&model=` | 桥接；握手须携带票据 |

## 握手流程（浏览器）

1. `POST /ws-ticket` → 得到 `{protocol: "aliyun-ticket.<t>", path}`；
2. `new WebSocket(url + path, [protocol])`；
3. 票据一次性、TTL 默认 60s；`Origin` 须在 `allowed-origins` 白名单。

## 约束与已知限制

- `allowed-models` / `allowed-origins` 为空即拒绝所有，必须显式配置。
- `live` kind 仅对业务空间专属域名开放。
- **当前未生效**：空闲 / 绝对超时（`isExpired()` 未被 Handler 调用）、有界背压队列、连接期间撤权。详见规划文档 §8.3。
