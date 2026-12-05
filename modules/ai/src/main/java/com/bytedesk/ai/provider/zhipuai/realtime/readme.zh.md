# Realtime（WebSocket 桥接）

浏览器无法给 WebSocket 握手添加 `Authorization` 头，因此由后端桥接 GLM-Realtime：
客户端连本地端点，后端用 API Key 连 `wss://open.bigmodel.cn/api/paas/v4/realtime`。

桥接**默认关闭**。通过 `spring.ai.zhipuai.realtime.enabled=true` 开启；仍需 `bytedesk.debug=true`
与 `spring.ai.zhipuai.api-key`。本地路径默认 `/ws/zhipuai/realtime`
（`spring.ai.zhipuai.realtime.path`）。如需指向其它上游，把 `spring.ai.zhipuai.realtime.base-url`
设为 `ws(s)://` 地址；否则从 `spring.ai.zhipuai.base-url` 推导。

文本帧（JSON 事件）双向原样转发，例如 `session.update`、`input_audio_buffer.append`、
`response.create` 以及 `session.updated`、`response.audio.delta`、`response.done`。
音频以 base64 放在 JSON 文本帧中；客户端发来的二进制帧会收到桥接 `error` 事件。任一侧关闭即关闭另一侧。

```sh
websocat ws://localhost:9003/ws/zhipuai/realtime
{"type":"session.update","session":{"model":"glm-realtime-flash","voice":"tongtong","input_audio_format":"wav","output_audio_format":"pcm"}}
```

真实上游（握手与事件集）尚未验收。
