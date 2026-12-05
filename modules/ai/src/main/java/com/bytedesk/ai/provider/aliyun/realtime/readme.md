# realtime — Realtime 共享基础设施

被 `dashscope/realtime` 使用的共享类，不含任何 Controller / Handler。

- 规划文档：`docs/plans/2026-12-02-aliyun-bailian-intent-audio-video-plan.md`（P3 / §4.4）

## 类

| 类 | 说明 |
| --- | --- |
| `AliyunRealtimeProperties` | `spring.ai.aliyun.realtime.*`，默认全关 |
| `AliyunRealtimeUrlSupport` | workspace / 共享域名 → 上游 URL；自定义 host 拒绝；非回环强制 https |
| `AliyunRealtimeTicketStore` | 一次性握手票据：签发 / `ConcurrentHashMap.remove` 原子消费 / TTL / 每用户速率 |
| `AliyunRealtimeHandshakeInterceptor` | 票据认证 + Origin 精确白名单 + 模型白名单 → 握手属性 |
| `AliyunRealtimeControlEventGuard` | 校验会改变模型的控制事件 |
| `AliyunRealtimeConnectionLedger` | 每用户 / 实例并发账本、空闲与绝对时长 |

## 配置

```properties
spring.ai.aliyun.realtime.enabled=false
spring.ai.aliyun.realtime.path=/ws/aliyun/realtime
spring.ai.aliyun.realtime.allowed-origins=            # 空=拒绝所有浏览器 Origin
spring.ai.aliyun.realtime.allowed-models=             # 空=拒绝所有模型（必须显式配置）
spring.ai.aliyun.realtime.ws-url=                     # 可选，支持 {workspaceId}
spring.ai.aliyun.realtime.webrtc-url=                 # 可选，支持 {workspaceId}
spring.ai.aliyun.realtime.workspace-id=
spring.ai.aliyun.realtime.max-concurrent-per-user=4
spring.ai.aliyun.realtime.max-concurrent-total=200
spring.ai.aliyun.realtime.idle-timeout-seconds=300    # △ 已定义但当前不生效
spring.ai.aliyun.realtime.max-session-duration-seconds=3600  # △ 已定义但当前不生效
spring.ai.aliyun.realtime.max-message-bytes=1048576
spring.ai.aliyun.realtime.max-queue-bytes=4194304     # ✗ 已定义但未使用
spring.ai.aliyun.realtime.ticket-ttl-seconds=60
spring.ai.aliyun.realtime.ticket-max-per-minute-per-user=30
spring.ai.aliyun.realtime.aoq-max-per-minute-per-user=30
```

## 握手认证（D10）

`/ws/**` 在 `WebSecurityConfig` 中为 `permitAll`，不经过 JWT 校验，因此**只接受一次性票据**：

- 浏览器：`new WebSocket(url, ["aliyun-ticket.<ticket>"])`，服务端从 `Sec-WebSocket-Protocol` 读取；
- 非浏览器：`Authorization: Bearer <ticket>`；
- **拒绝** URL 查询参数携带票据（会进访问日志）。

## 已知限制

票据与账本均为内存态（单实例语义）；空闲 / 绝对超时与背压队列当前未生效。详见规划文档 §8.3。
