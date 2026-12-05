/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.realtime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import lombok.RequiredArgsConstructor;

/**
 * 注册豆包端到端实时语音（Seeduplex / Seed-Realtime）WebSocket 桥接端点。
 *
 * <p>仅当 {@code spring.ai.volcengine.realtime.enabled=true} 时注册（默认关闭），
 * 与智谱 Realtime {@code ZhipuaiRealtimeWebSocketConfig} / DeepSeek TTS 桥接同一注册方式。
 * 路径可配置，默认 {@code /ws/volcengine/realtime}，握手 query {@code kind=seeduplex|seedrealtime}
 * 选择版本；Origin 白名单由 {@code spring.ai.volcengine.realtime.allowed-origins} 控制，默认 {@code *}。</p>
 */
@Configuration
@EnableWebSocket
@ConditionalOnProperty(prefix = "spring.ai.volcengine.realtime", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class VolcengineRealtimeWebSocketConfig implements WebSocketConfigurer {

    private final VolcengineRealtimeWebSocketHandler volcengineRealtimeWebSocketHandler;

    private final VolcengineRealtimeProperties properties;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(volcengineRealtimeWebSocketHandler, properties.getPath())
                .setAllowedOriginPatterns(properties.getAllowedOrigins());
    }
}
