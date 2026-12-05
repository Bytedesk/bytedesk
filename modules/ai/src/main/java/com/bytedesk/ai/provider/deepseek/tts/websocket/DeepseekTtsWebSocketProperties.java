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
package com.bytedesk.ai.provider.deepseek.tts.websocket;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * DeepSeek TTS WebSocket 桥接配置。
 *
 * <p>
 * 浏览器无法给 WebSocket 握手加 {@code Authorization} 头，因此由后端做桥接：前端连本地
 * {@code /ws/deepseek/tts}，后端用 JDK {@code HttpClient} 连 {@code wss://api.deepseek.com/v1/tools/tts}
 * 并注入 API Key。桥接默认<b>关闭</b>，需显式开启；且仍受 {@code bytedesk.debug=true} 门禁。
 * </p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "spring.ai.deepseek.tts.websocket")
public class DeepseekTtsWebSocketProperties {

    /** 是否启用桥接端点（默认关闭） */
    private boolean enabled = false;

    /** 本地桥接路径 */
    private String path = "/ws/deepseek/tts";

    /** 上游 WebSocket 地址；为空时按 {@code spring.ai.deepseek.base-url} 把 http(s) 换成 ws(s) 推导 */
    private String url = "";
}
