# Realtime（WebSocket 桥接）

豆包端到端实时语音 / 音视频通话的 Realtime 协议走 WebSocket，且浏览器无法给握手加 `X-Api-Key` 头，
因此由后端桥接：客户端连本地端点，后端注入 API Key 连 `wss://openspeech.bytedance.com/api/v3/...`。

支持两种版本（握手 query `kind` 选择）：

| kind              | 产品                                  | 上游路径                                  | `session.model` | 视频帧 |
|-------------------|---------------------------------------|-------------------------------------------|-----------------|--------|
| `seeduplex`（默认）| 豆包实时语音模型 3.0（全双工 Seeduplex）| `/api/v3/duplex/realtime/dialogue`        | `1.2.6.1`       | ✗      |
| `seedrealtime`    | Doubao-Seed-Realtime-1.0（音视频通话） | `/api/v3/realtime`                        | `1.3.0.0`       | ✓ ≤2 FPS |

桥接**默认关闭**。开启需 `spring.ai.volcengine.realtime.enabled=true`，并仍受 `bytedesk.debug=true` 门禁。

```properties
spring.ai.volcengine.realtime.enabled=true
spring.ai.volcengine.realtime.path=/ws/volcengine/realtime
# 豆包语音控制台 > API Key 管理（与方舟 spring.ai.volcengine.api-key 不是同一产品）
spring.ai.volcengine.realtime.api-key=
# 为空时是否回退到方舟 key（默认 true）
spring.ai.volcengine.realtime.api-key-fallback=true
# 可选：指向 /api/v3 这一级，http(s) 自动转 ws(s)；留空用官方默认
spring.ai.volcengine.realtime.base-url=
spring.ai.volcengine.realtime.allowed-origins=*
```

## REST 辅助接口（`bytedesk.debug=true`）

| 方法 | 路径                                                  | 说明                                                          |
|------|-------------------------------------------------------|---------------------------------------------------------------|
| POST | `/api/v1/volcengine/realtime/session?kind=seeduplex`  | 构造规范的 `session.create` 载荷；`session` 字段可覆盖默认值，`model` 固定 |
| GET  | `/api/v1/volcengine/realtime/events?kind=`            | 该版本支持的上行 / 下行事件目录                                |
| POST | `/api/v1/volcengine/realtime/validate?kind=`          | 校验一条客户端事件（不发送）                                   |
| GET  | `/api/v1/volcengine/realtime/status`                  | 桥接是否启用、Key 是否可解析                                   |

## WebSocket 用法

```sh
websocat ws://localhost:9003/ws/volcengine/realtime?kind=seeduplex
{"type":"session.create","session":{"model":"1.2.6.1","instructions":"You are a helpful assistant.","audio":{"input":{"format":{"type":"pcm","rate":16000}},"output":{"format":{"type":"pcm_s16le","rate":24000},"voice":"zh_female_vv_jupiter_bigtts","speed":0,"loudness":0}}}}
{"type":"input_audio_buffer.append","audio":"<base64 pcm 16k int16, 20ms/包=640B>"}
{"type":"input_audio_buffer.commit"}
{"type":"session.close"}
```

- 音频 / 视频帧以 Base64 放在 JSON **文本帧**中；客户端发来的二进制帧会收到桥接 `error` 事件。
- 上行帧先经 `VolcengineRealtimeService.validateClientEvent` 校验（事件名、必填字段、取值范围），非法帧回
  `{"type":"error","error":{"code":"bridge_error","message":"..."}}` 且不转发。
- 下行事件原样转发；桥接同时推导客户端播放状态（`LISTENING` / `SPEAKING`）：
  - **Seed-Realtime**：只由 `response.created → SPEAKING`，`response.canceled` / `response.done → LISTENING` 驱动，
    ASR 事件与状态机完全解耦；
  - **Seeduplex**：`response.output_audio.started → SPEAKING`，`response.output_audio.done` / `response.canceled` / `response.done → LISTENING`。
- 上游 `error` 且错误码为 5xx 类（`5xxxxxxx` / `50700000` / `52000022` / `52000035`）时桥接主动关闭，由客户端统一重连；
  4xx（鉴权 / 参数）不应重试。
- 客户端应先发 `session.close` 并收到 `session.closed` 再断开，否则上游报 `ContextCanceled (55000001)`。
- Function Calling：收到 `response.function_call_arguments.done` 后，用 `conversation.item.create`（`role=tool`，携带相同 `call_id`）回传结果。

## 关键约束（接入必读）

- 输入 PCM：单声道、16000Hz、int16、小端；按 20ms 分包；人声 RMS -31.7 ~ -23.9 dBFS。
- 关麦后不发音频须发 `input_audio_mute.commit`，恢复时 `input_audio_unmute.commit`，否则服务端超时。
- `session.update` 的 `tools` 为**全量覆盖**；上下文须 `user` / `assistant` 成对，每次 ≤ 20 轮（40 条）。
- QPM 默认 60（`StartSession` 调用）、TPM 默认 10 万，按 AppID / 项目维度计算。

参考：

- <https://docs.volcengine.com/docs/doubao-voice/end-to-end-real-time-voice-full-duplex-version>
- <https://docs.volcengine.com/docs/doubao-voice/seedrealtime>
- <https://docs.volcengine.com/docs/doubao-voice/access-must-read>

真实上游（握手与事件集）尚未验收。
