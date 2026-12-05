# Realtime (WebSocket bridge)

Browsers cannot set an `Authorization` header on a WebSocket handshake, so the
backend bridges GLM-Realtime: the client connects to the local endpoint and the
backend connects to `wss://open.bigmodel.cn/api/paas/v4/realtime` with the API key.

The bridge is **disabled by default**. Enable it with
`spring.ai.zhipuai.realtime.enabled=true`; it still requires `bytedesk.debug=true`
and `spring.ai.zhipuai.api-key`. The local path defaults to
`/ws/zhipuai/realtime` (`spring.ai.zhipuai.realtime.path`). To point at a different
upstream, set `spring.ai.zhipuai.realtime.base-url` to a `ws(s)://` URL; otherwise the
upstream is derived from `spring.ai.zhipuai.base-url`.

Text frames (JSON events) are relayed unchanged in both directions, for example
`session.update`, `input_audio_buffer.append`, `response.create` and
`session.updated`, `response.audio.delta`, `response.done`. Audio is carried as
base64 inside JSON text frames; binary frames from the client are rejected with a
bridge `error` event. Either side closing closes the other.

```sh
websocat ws://localhost:9003/ws/zhipuai/realtime
{"type":"session.update","session":{"model":"glm-realtime-flash","voice":"tongtong","input_audio_format":"wav","output_audio_format":"pcm"}}
```

Real upstream behavior, including the handshake and event set, has not yet been verified.
