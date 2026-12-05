# dashscope

Aliyun Bailian DashScope native protocol (`https://dashscope.aliyuncs.com/api/v1/...`). See [readme.zh.md](readme.zh.md) for the full Chinese documentation.

## Subpackages

- [asr](asr/readme.md) — speech recognition (Qwen-Audio-ASR, Filetrans, Captioner)
- [chat](chat/readme.md) — chat via Spring AI `ChatClient`
- [decision](decision/readme.decision.zh.md) — decision model (TypeSafe System One protocol)
- [embedding](embedding/readme.md) — text / batch / multimodal embeddings
- [file](file/readme.md) — file management, temp upload
- [model](model/readme.md) — model list, rate limits, permissions
- [rerank](rerank/readme.md) — text rerank
- [realtime](realtime/readme.md) — WebSocket bridge, WebRTC SDP, AOQ credentials
- [tool](tool/readme.md) — function calling
- [translation](translation/readme.md) — text / image translation
- [tts](tts/readme.md) — TTS (Qwen-Audio-TTS / CosyVoice), audio generation

OpenAI-compatible endpoints live in [`../openai/`](../openai/readme.md).
