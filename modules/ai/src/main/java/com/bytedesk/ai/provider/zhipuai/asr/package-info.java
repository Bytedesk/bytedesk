/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Zhipuai asr package: speech-to-text via the Zhipuai open platform (GLM-ASR-2512).
 *
 * 智谱 语音转文本（ASR）子包，负责上传音频并调用 GLM-ASR-2512 模型转录为文本，
 * 支持多语言 / 方言、热词表与上下文 prompt，提供同步与 SSE 流式两种调用方式，
 * 适用于会议纪要、客服质检、实时字幕、语音输入等场景。
 *
 * <p>
 * z-ai-sdk（0.3.5）的 {@code AudioTranscriptionRequest} 只接受本地 {@code java.io.File}，且未实现
 * {@code hotwords} / {@code prompt} / {@code file_base64}，因此本包通过 {@code RestClient} 以 multipart
 * 直接调用
 * <pre>
 * POST {base-url}/audio/transcriptions
 * </pre>
 * base-url / api-key 复用 {@code spring.ai.zhipuai.base-url} / {@code spring.ai.zhipuai.api-key}。
 * </p>
 *
 * https://docs.bigmodel.cn/api-reference/模型-api/语音转文本
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.zhipuai.asr;

import org.jspecify.annotations.NullMarked;
