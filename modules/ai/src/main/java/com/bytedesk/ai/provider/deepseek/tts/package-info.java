/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek 语音合成（TTS）子包：把文本合成为语音，音频边合成边以流的形式返回。
 *
 * <p>
 * 通过 {@code RestClient#exchange} 直接持有上游响应体，由 {@code StreamingResponseBody}
 * 逐块透传给客户端，<b>不在内存中聚合</b>（单次最长 30 分钟音频）：
 * </p>
 * <pre>
 * POST {base-url}/v1/tools/tts
 * Authorization: Bearer {api-key}
 * Content-Type: application/json
 * </pre>
 * 默认返回 {@code audio/wav}；{@code format=pcm} 时返回 24 kHz / 16 bit / 单声道裸 PCM。
 * 上游失败时返回 JSON 错误体而非音频，按 {@code Content-Type} / 状态码识别并抛出
 * {@code DeepseekApiException}。分段发送文本的 WebSocket 链路（{@code wss://.../v1/tools/tts}）
 * 属于第 3 期，不在本包范围。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/guides/tts
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.tts;

import org.jspecify.annotations.NullMarked;
