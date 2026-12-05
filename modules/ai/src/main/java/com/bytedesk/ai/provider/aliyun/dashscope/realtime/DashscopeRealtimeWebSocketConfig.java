/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.realtime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeConnectionLedger;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeControlEventGuard;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeHandshakeInterceptor;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeProperties;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeUrlSupport;

import lombok.RequiredArgsConstructor;

/**
 * 注册百炼 Realtime WS 桥接（规划 P3）。
 *
 * <p>仅当 {@code spring.ai.aliyun.realtime.enabled=true} 时注册；Origin 由握手拦截器按白名单精确校验，
 * 这里不设置通配 {@code *}。Servlet 容器层的消息上限由 {@code maxMessageBytes} 在 Handler 中兜底。</p>
 */
@Configuration
@EnableWebSocket
@ConditionalOnProperty(prefix = "spring.ai.aliyun.realtime", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class DashscopeRealtimeWebSocketConfig implements WebSocketConfigurer {

    private final AliyunRealtimeProperties properties;

    private final AliyunRealtimeUrlSupport urlSupport;

    private final AliyunRealtimeControlEventGuard guard;

    private final AliyunRealtimeConnectionLedger ledger;

    private final AliyunRealtimeHandshakeInterceptor handshakeInterceptor;

    private final AliyunRestClientSupport restClientSupport;

    @Bean
    public DashscopeRealtimeWebSocketHandler dashscopeRealtimeWebSocketHandler() {
        return new DashscopeRealtimeWebSocketHandler(properties, urlSupport, guard, ledger, restClientSupport);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // Exact-match origin allow-list. An empty list rejects every browser Origin at the Spring level;
        // the handshake interceptor enforces the same list again for defense in depth.
        registry.addHandler(dashscopeRealtimeWebSocketHandler(), properties.getPath())
                .addInterceptors(handshakeInterceptor)
                .setAllowedOrigins(properties.getAllowedOrigins().toArray(new String[0]));
    }
}
