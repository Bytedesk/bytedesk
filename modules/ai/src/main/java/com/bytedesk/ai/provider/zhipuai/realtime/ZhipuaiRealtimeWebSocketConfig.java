package com.bytedesk.ai.provider.zhipuai.realtime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import lombok.RequiredArgsConstructor;

/**
 * 注册 智谱 Realtime WebSocket 桥接端点。
 *
 * <p>
 * 仅当 {@code spring.ai.zhipuai.realtime.enabled=true} 时才注册（默认关闭），
 * 与 DeepSeek TTS 桥接 {@code DeepseekTtsWebSocketConfig} 同一注册方式。
 * 路径可配置，默认 {@code /ws/zhipuai/realtime}。
 * </p>
 */
@Configuration
@EnableWebSocket
@ConditionalOnProperty(prefix = "spring.ai.zhipuai.realtime", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class ZhipuaiRealtimeWebSocketConfig implements WebSocketConfigurer {

    private final ZhipuaiRealtimeWebSocketHandler zhipuaiRealtimeWebSocketHandler;

    private final ZhipuaiRealtimeProperties properties;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(zhipuaiRealtimeWebSocketHandler, properties.getPath()).setAllowedOriginPatterns("*");
    }
}
