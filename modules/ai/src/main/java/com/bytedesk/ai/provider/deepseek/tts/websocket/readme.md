# DeepSeek TTS WebSocket Bridge

DeepSeek **streaming TTS over WebSocket** — the chunked-input variant of [HTTP TTS](../readme.md), for sending text in segments (e.g. while the model is still generating).

- User guide: <https://api-docs.deepseek.com/zh-cn/guides/tts> (section "WebSocket 流式合成")
- Upstream: `wss://api.deepseek.com/v1/tools/tts?voice_id=…&format=…&filter_markdown=…`

> Browsers **cannot** set an `Authorization` header on a WebSocket handshake, so the backend bridges: the browser connects to the local endpoint, the backend opens the upstream socket with the API key injected, and relays frames verbatim in both directions. The API key never reaches the browser.

## Files

| File | Description |
| --- | --- |
| `DeepseekTtsWebSocketProperties.java` | `spring.ai.deepseek.tts.websocket.{enabled,path,url}` — `enabled` defaults to **false** |
| `DeepseekTtsWebSocketHandler.java` | `AbstractWebSocketHandler` bridge: text↔text, binary audio↓, closes both sides on either close; resolves credentials from optional `providerUid` |
| `DeepseekTtsWebSocketConfig.java` | Registers the handler at `path` **only when `enabled=true`** (`@ConditionalOnProperty`), same pattern as the enterprise realtime bridges |
| `package-info.java` | Package description |

## Configuration

```properties
# Required: opt in. Without this the endpoint is not registered at all
spring.ai.deepseek.tts.websocket.enabled=true
# Optional: local path (default /ws/deepseek/tts)
spring.ai.deepseek.tts.websocket.path=/ws/deepseek/tts
# Optional: explicit upstream url; when blank it is derived from spring.ai.deepseek.base-url (http→ws, https→wss) + /v1/tools/tts
spring.ai.deepseek.tts.websocket.url=
# Shared with the other DeepSeek endpoints
spring.ai.deepseek.api-key=sk-xxx
bytedesk.debug=true
```

> `spring-boot-starter-websocket` is declared `provided` in `modules/ai` (same as `modules/core`); the starter supplies it at runtime.

## Endpoint

`ws://<host>:9003/ws/deepseek/tts?voice_id=stella&format=pcm&filter_markdown=true[&providerUid=…]`

Query params forwarded upstream: `voice_id` (`stella`/`tide`), `format` (`pcm` default for WS, `wav`, `opus` — opus is raw packets, not an Ogg file), `filter_markdown`. `providerUid` is consumed locally and never forwarded.

## Protocol (client ↔ bridge, identical to upstream)

| Direction | Frame | Payload |
| --- | --- | --- |
| client → upstream | text | `{"event":"text","text":"..."}` — send in as many chunks as needed |
| client → upstream | text | `{"event":"finish_text"}` — after the last chunk |
| upstream → client | **binary** | audio bytes (raw 16-bit signed mono PCM @24 kHz by default) |
| upstream → client | text | `{"event":"finish","code":"success","message":"..."}` — terminal; `code` may also be `invalid_input`, `content_filter`, `input_timeout`, `service_error` |
| bridge → client | text | `{"event":"error","code":"bridge_error","message":"…"}` — local failure (disabled, no key, bad `providerUid`, upstream connect failed) |
| bridge → client | text | `{"event":"error","code":"not_connected",…}` — text sent before upstream is ready |

Binary frames from the client are rejected (`invalid_input`) — the official protocol only sends text. After `finish` the bridge closes both sides so the client never hangs.

### Limits (upstream)

Session ends after 60 s without text; max 30 min per session; ≤10,000 billable chars / 64 KiB per session; server pings every 25 s. Up to 50 concurrent requests per account (`429` beyond).

## Example

```bash
# Using websocat: send two chunks, then finish; binary frames are written to stdout
websocat 'ws://127.0.0.1:9003/ws/deepseek/tts?voice_id=stella&format=pcm' \
  -0 'binary' < <(printf '%s\n' '{"event":"text","text":"Hello "}' '{"event":"text","text":"from DeepSeek."}' '{"event":"finish_text"}')
```

```js
// Browser
const ws = new WebSocket('ws://127.0.0.1:9003/ws/deepseek/tts?voice_id=stella&format=pcm');
ws.binaryType = 'arraybuffer';
ws.onmessage = (e) => {
  if (typeof e.data === 'string') { console.log(JSON.parse(e.data)); return; }  // finish / error
  playPcm(new Uint8Array(e.data));                                             // audio
};
ws.onopen = () => {
  ws.send(JSON.stringify({ event: 'text', text: 'Hello ' }));
  ws.send(JSON.stringify({ event: 'text', text: 'from DeepSeek.' }));
  ws.send(JSON.stringify({ event: 'finish_text' }));
};
```
