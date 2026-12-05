/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 12:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * DeepSeek TTS WebSocket 桥接子包。
 *
 * <p>
 * 浏览器无法给 WebSocket 握手加 {@code Authorization} 头，因此由后端做桥接：前端连本地
 * {@code /ws/deepseek/tts}，后端用 JDK {@code HttpClient} 连 {@code wss://api.deepseek.com/v1/tools/tts}
 * 并注入 API Key；双向<b>原样转发</b>文本 / 二进制帧，不做协议解析。与官方 HTTP TTS
 * （{@code POST /v1/tools/tts}，见 {@code tts} 包）互补：WebSocket 用于分段发送文本（如模型仍在生成时）。
 * </p>
 * <p>
 * 默认<b>关闭</b>（{@code spring.ai.deepseek.tts.websocket.enabled=false}），且仍受 {@code bytedesk.debug=true} 门禁。
 * </p>
 *
 * https://api-docs.deepseek.com/zh-cn/guides/tts
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.deepseek.tts.websocket;

import org.jspecify.annotations.NullMarked;
