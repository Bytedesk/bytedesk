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

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import lombok.RequiredArgsConstructor;

/**
 * 注册 DeepSeek TTS WebSocket 桥接端点。
 *
 * <p>
 * 仅当 {@code spring.ai.deepseek.tts.websocket.enabled=true} 时才注册（默认关闭），
 * 与企业版 {@code TtsRealtimeWebSocketConfig} 同一注册方式。路径可配置，默认 {@code /ws/deepseek/tts}。
 * </p>
 */
@Configuration
@EnableWebSocket
@ConditionalOnProperty(prefix = "spring.ai.deepseek.tts.websocket", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class DeepseekTtsWebSocketConfig implements WebSocketConfigurer {

    private final DeepseekTtsWebSocketHandler deepseekTtsWebSocketHandler;

    private final DeepseekTtsWebSocketProperties properties;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(deepseekTtsWebSocketHandler, properties.getPath()).setAllowedOriginPatterns("*");
    }
}
