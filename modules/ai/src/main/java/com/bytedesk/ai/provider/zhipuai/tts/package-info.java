/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Zhipuai tts package: text-to-speech via the Zhipuai open platform (GLM-TTS).
 *
 * 智谱 文本转语音（TTS）子包，负责调用 GLM-TTS 模型将文本合成为自然语音，支持系统音色与复刻音色、
 * 语速 / 音量调节，提供同步（返回 wav / pcm 二进制）与 SSE 流式（逐帧下发 base64 / hex 编码的 pcm 分片）
 * 两种调用方式，适用于智能客服、有声阅读、智能交互助手、会议纪要播报等场景。
 *
 * <p>
 * 与 asr / ocr 子包一致，本包不经过 z-ai-sdk，而是通过 {@code RestClient} 直接调用
 * <pre>
 * POST {base-url}/audio/speech
 * </pre>
 * base-url / api-key 复用 {@code spring.ai.zhipuai.base-url} / {@code spring.ai.zhipuai.api-key}。
 * 同步模式响应体为音频二进制而非 JSON；流式模式为 text/event-stream，以 {@code finish_reason=stop} 帧结束，
 * 上游<b>不发送</b> {@code [DONE]} 标记。
 * </p>
 *
 * https://docs.bigmodel.cn/api-reference/模型-api/文本转语音
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.zhipuai.tts;

import org.jspecify.annotations.NullMarked;
