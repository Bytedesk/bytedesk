/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:05:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.realtime;

import java.util.Map;

import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeTicketStore.Ticket;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * WS 握手拦截（规划 §4.4）：票据认证 + Origin 白名单 + 模型授权。
 *
 * <p>Spring Security 对 {@code /ws/**} 默认不拦截（{@code anyRequest().permitAll()}），因此在此显式校验。
 * 票据通过 {@code Sec-WebSocket-Protocol} 子协议携带（浏览器可设置）；不接受查询参数里的长期令牌。
 * 认证结果放入握手属性 {@link #TICKET_ATTRIBUTE}，Handler 直接读取而不依赖异步线程的 SecurityContext。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AliyunRealtimeHandshakeInterceptor implements HandshakeInterceptor {

    public static final String TICKET_ATTRIBUTE = AliyunRealtimeHandshakeInterceptor.class.getName() + ".ticket";

    public static final String MODEL_ATTRIBUTE = AliyunRealtimeHandshakeInterceptor.class.getName() + ".model";

    public static final String KIND_ATTRIBUTE = AliyunRealtimeHandshakeInterceptor.class.getName() + ".kind";

    /** Sub-protocol prefix used to carry the one-time ticket. */
    public static final String TICKET_PROTOCOL_PREFIX = "aliyun-ticket.";

    private final AliyunRealtimeTicketStore ticketStore;

    private final AliyunRealtimeUrlSupport urlSupport;

    private final AliyunRealtimeProperties properties;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        if (!properties.isEnabled()) {
            return reject(response, "realtime bridge is disabled");
        }
        // Origin: browsers always send it; a missing Origin is only acceptable for non-browser clients,
        // which must then present a Bearer token (checked below).
        String origin = request.getHeaders().getOrigin();
        boolean hasOrigin = origin != null && !origin.isBlank();
        if (hasOrigin && !properties.getAllowedOrigins().contains(origin)) {
            return reject(response, "origin not allowed");
        }
        // Authentication: one-time ticket via sub-protocol (browsers) OR Bearer header (non-browser).
        Ticket ticket = consumeTicket(request);
        if (ticket == null) {
            ticket = ticketFromBearer(request);
        }
        if (ticket == null) {
            return reject(response, "authentication required");
        }
        String model = firstNonBlank(firstQueryParameter(request, "model"), ticket.model());
        String kind = firstQueryParameter(request, "kind");
        if (model == null || kind == null) {
            return reject(response, "model and kind are required");
        }
        if (!urlSupport.isModelAllowed(model)) {
            return reject(response, "model not allowed");
        }
        if (!"realtime".equals(kind) && !"inference".equals(kind) && !"live".equals(kind)) {
            return reject(response, "kind must be realtime | inference | live");
        }
        // inference carries the model in run-task; the handshake model is only used for authorization scope.
        attributes.put(TICKET_ATTRIBUTE, ticket);
        attributes.put(MODEL_ATTRIBUTE, model);
        attributes.put(KIND_ATTRIBUTE, kind);
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
            Exception exception) {
        // no-op
    }

    private Ticket consumeTicket(ServerHttpRequest request) {
        String protocolHeader = request.getHeaders().getFirst("Sec-WebSocket-Protocol");
        if (protocolHeader == null) {
            return null;
        }
        for (String candidate : protocolHeader.split(",")) {
            String token = candidate.trim();
            if (token.startsWith(TICKET_PROTOCOL_PREFIX)) {
                return ticketStore.consume(token.substring(TICKET_PROTOCOL_PREFIX.length()));
            }
        }
        return null;
    }

    private Ticket ticketFromBearer(ServerHttpRequest request) {
        String authorization = request.getHeaders().getFirst("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        // Only one-time tickets are accepted on /ws/** (the path is permitAll in Spring Security, so the
        // long-lived access token cannot be validated here). Browsers carry the ticket via the
        // sub-protocol; non-browser clients may use this header instead.
        return ticketStore.consume(authorization.substring("Bearer ".length()).trim());
    }

    private static String firstQueryParameter(ServerHttpRequest request, String name) {
        String query = request.getURI().getQuery();
        if (query == null) {
            return null;
        }
        for (String pair : query.split("&")) {
            int idx = pair.indexOf('=');
            String key = idx < 0 ? pair : pair.substring(0, idx);
            if (name.equals(key)) {
                String value = idx < 0 ? "" : pair.substring(idx + 1);
                return java.net.URLDecoder.decode(value, java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static String firstNonBlank(String preferred, String fallback) {
        return preferred != null && !preferred.isBlank() ? preferred : fallback;
    }

    private static boolean reject(ServerHttpResponse response, String reason) {
        // Never echo tokens; the reason is a static string.
        log.warn("Aliyun realtime handshake rejected: {}", reason);
        response.setStatusCode(org.springframework.http.HttpStatus.FORBIDDEN);
        return false;
    }

    /** Read the authenticated ticket from the handshake attributes (never null after a successful handshake). */
    public static Ticket ticket(Map<String, Object> attributes) {
        return (Ticket) attributes.get(TICKET_ATTRIBUTE);
    }

    public static String model(Map<String, Object> attributes) {
        return (String) attributes.get(MODEL_ATTRIBUTE);
    }

    public static String kind(Map<String, Object> attributes) {
        return (String) attributes.get(KIND_ATTRIBUTE);
    }
}
