# DeepSeek TTS WebSocket 桥接

DeepSeek **WebSocket 流式语音合成**——[HTTP TTS](../readme.zh.md) 的分段输入变体，用于在模型仍在生成时分段发送文本。

- 使用指南：<https://api-docs.deepseek.com/zh-cn/guides/tts>（"WebSocket 流式合成"一节）
- 上游：`wss://api.deepseek.com/v1/tools/tts?voice_id=…&format=…&filter_markdown=…`

> 浏览器**无法**给 WebSocket 握手加 `Authorization` 头，因此由后端桥接：浏览器连本地端点，后端用注入的 API Key 连上游，双向原样转发帧。API Key 不会到达浏览器。

## 文件

| 文件 | 说明 |
| --- | --- |
| `DeepseekTtsWebSocketProperties.java` | `spring.ai.deepseek.tts.websocket.{enabled,path,url}` —— `enabled` 默认 **false** |
| `DeepseekTtsWebSocketHandler.java` | `AbstractWebSocketHandler` 桥接：文本↔文本、二进制音频↓、任一侧关闭即关闭另一侧；按可选 `providerUid` 解析凭据 |
| `DeepseekTtsWebSocketConfig.java` | **仅在 `enabled=true` 时**（`@ConditionalOnProperty`）按 `path` 注册处理器，与企业版 realtime 桥接同一方式 |
| `package-info.java` | 包说明 |

## 配置

```properties
# 必须显式开启；否则端点根本不会注册
spring.ai.deepseek.tts.websocket.enabled=true
# 可选：本地路径（默认 /ws/deepseek/tts）
spring.ai.deepseek.tts.websocket.path=/ws/deepseek/tts
# 可选：显式上游地址；为空时按 spring.ai.deepseek.base-url 推导（http→ws，https→wss）+ /v1/tools/tts
spring.ai.deepseek.tts.websocket.url=
# 与其它 DeepSeek 接口共用
spring.ai.deepseek.api-key=sk-xxx
bytedesk.debug=true
```

> `spring-boot-starter-websocket` 在 `modules/ai` 中声明为 `provided`（与 `modules/core` 一致），运行时由 starter 提供。

## 接口

`ws://<host>:9003/ws/deepseek/tts?voice_id=stella&format=pcm&filter_markdown=true[&providerUid=…]`

透传到上游的查询参数：`voice_id`（`stella`/`tide`）、`format`（WS 默认 `pcm`，也可 `wav`、`opus`——opus 为裸包，非 Ogg 文件）、`filter_markdown`。`providerUid` 仅本地消费，不会转发。

## 协议（客户端 ↔ 桥接，与上游一致）

| 方向 | 帧 | 负载 |
| --- | --- | --- |
| 客户端 → 上游 | 文本 | `{"event":"text","text":"..."}` —— 可分任意多段发送 |
| 客户端 → 上游 | 文本 | `{"event":"finish_text"}` —— 最后一段之后 |
| 上游 → 客户端 | **二进制** | 音频字节（默认裸 16 bit 有符号单声道 PCM @24 kHz） |
| 上游 → 客户端 | 文本 | `{"event":"finish","code":"success","message":"..."}` —— 终止；`code` 也可能为 `invalid_input`、`content_filter`、`input_timeout`、`service_error` |
| 桥接 → 客户端 | 文本 | `{"event":"error","code":"bridge_error","message":"…"}` —— 本地失败（未开启、无 key、`providerUid` 无效、上游连接失败） |
| 桥接 → 客户端 | 文本 | `{"event":"error","code":"not_connected",…}` —— 上游就绪前发送了文本 |

客户端发来的二进制帧会被拒绝（`invalid_input`）——官方协议只发文本。收到 `finish` 后桥接关闭两侧，客户端不会悬挂。

### 上游限制

60 s 无文本会话结束；单次 ≤30 分钟；每会话 ≤10,000 计费字符 / 64 KiB；服务端每 25 s ping。每账号最多 50 并发（超出 `429`）。

## 示例

```bash
# websocat：发两段文本后 finish；二进制帧写到 stdout
websocat 'ws://127.0.0.1:9003/ws/deepseek/tts?voice_id=stella&format=pcm' \
  -0 'binary' < <(printf '%s\n' '{"event":"text","text":"Hello "}' '{"event":"text","text":"from DeepSeek."}' '{"event":"finish_text"}')
```

```js
// 浏览器
const ws = new WebSocket('ws://127.0.0.1:9003/ws/deepseek/tts?voice_id=stella&format=pcm');
ws.binaryType = 'arraybuffer';
ws.onmessage = (e) => {
  if (typeof e.data === 'string') { console.log(JSON.parse(e.data)); return; }  // finish / error
  playPcm(new Uint8Array(e.data));                                             // 音频
};
ws.onopen = () => {
  ws.send(JSON.stringify({ event: 'text', text: 'Hello ' }));
  ws.send(JSON.stringify({ event: 'text', text: 'from DeepSeek.' }));
  ws.send(JSON.stringify({ event: 'finish_text' }));
};
```
