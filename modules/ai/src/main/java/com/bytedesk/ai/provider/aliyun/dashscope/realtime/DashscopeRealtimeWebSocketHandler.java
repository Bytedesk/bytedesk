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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeConnectionLedger;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeControlEventGuard;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeHandshakeInterceptor;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeProperties;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeTicketStore.Ticket;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeUrlSupport;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeUrlSupport.Kind;

import jakarta.annotation.PreDestroy;

import lombok.extern.slf4j.Slf4j;

/**
 * 百炼 Realtime WebSocket 桥接（规划 P3 / §4.5）。
 *
 * <p>握手由 {@link AliyunRealtimeHandshakeInterceptor} 完成票据认证、Origin 校验与模型授权；
 * 本类用 JDK {@code HttpClient} 连上游并注入 Bearer，双向转发文本 / 二进制帧（保留边界与顺序）。
 * 仅对授权相关的控制事件做最小校验（{@link AliyunRealtimeControlEventGuard}），其余帧透传；
 * 不执行工具、不解释音视频。入站帧大小、并发、空闲与绝对时长受限；超限显式关闭并释放账本。</p>
 */
@Slf4j
public class DashscopeRealtimeWebSocketHandler extends AbstractWebSocketHandler {

    private static final String BRIDGE_ERROR_EVENT =
            "{\"type\":\"error\",\"error\":{\"code\":\"bridge_error\",\"message\":\"%s\"}}";

    private final AliyunRealtimeProperties properties;

    private final AliyunRealtimeUrlSupport urlSupport;

    private final AliyunRealtimeControlEventGuard guard;

    private final AliyunRealtimeConnectionLedger ledger;

    private final AliyunRestClientSupport restClientSupport;

    private final HttpClient httpClient;

    /** browser session id → upstream connection */
    private final Map<String, WebSocket> upstreams = new ConcurrentHashMap<>();

    public DashscopeRealtimeWebSocketHandler(AliyunRealtimeProperties properties, AliyunRealtimeUrlSupport urlSupport,
            AliyunRealtimeControlEventGuard guard, AliyunRealtimeConnectionLedger ledger,
            AliyunRestClientSupport restClientSupport) {
        this.properties = properties;
        this.urlSupport = urlSupport;
        this.guard = guard;
        this.ledger = ledger;
        this.restClientSupport = restClientSupport;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /** Set the maximum message size on the servlet container session (best effort; container-dependent). */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Ticket ticket = AliyunRealtimeHandshakeInterceptor.ticket(session.getAttributes());
        String model = AliyunRealtimeHandshakeInterceptor.model(session.getAttributes());
        String kindName = AliyunRealtimeHandshakeInterceptor.kind(session.getAttributes());
        Kind kind;
        try {
            kind = kindName == null ? null : Kind.valueOf(kindName.toUpperCase());
        } catch (IllegalArgumentException e) {
            kind = null;
        }
        if (ticket == null || model == null || kind == null) {
            closeWithError(session, CloseStatus.POLICY_VIOLATION, "handshake attributes missing");
            return;
        }
        if (ledger.tryAcquire(session.getId(), ticket.userUid(), ticket.orgUid(), model) == null) {
            closeWithError(session, CloseStatus.POLICY_VIOLATION, "too many concurrent connections");
            return;
        }
        try {
            AliyunConnection connection = restClientSupport.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE,
                    ticket.providerUid(), DashScopeBaseUrlSupport::normalize);
            URI upstreamUri = urlSupport.websocket(kind, model, connection.baseUrl());
            WebSocket.Builder builder = httpClient.newWebSocketBuilder()
                    .header("Authorization", "Bearer " + connection.apiKey())
                    .connectTimeout(Duration.ofSeconds(10));
            if (properties.getDataInspection() != null && !properties.getDataInspection().isBlank()) {
                builder.header("X-DashScope-DataInspection", properties.getDataInspection());
            }
            WebSocket upstream = builder.buildAsync(upstreamUri, new UpstreamListener(session)).join();
            upstreams.put(session.getId(), upstream);
            log.info("Aliyun realtime bridge: session={} kind={} model={} connected", session.getId(), kind, model);
        } catch (AliyunProviderException e) {
            release(session.getId());
            closeWithError(session, CloseStatus.POLICY_VIOLATION, e.getKind() == AliyunProviderException.Kind.FORBIDDEN
                    ? "provider not allowed" : "realtime provider not configured");
        } catch (Exception e) {
            release(session.getId());
            log.warn("Aliyun realtime bridge: failed to connect upstream for session {}: {}", session.getId(), e.getMessage());
            closeWithError(session, CloseStatus.SERVER_ERROR, "failed to connect upstream");
        }
    }

    @Override
    public void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        if (exceedsMessageLimit(session, message.getPayloadLength())) {
            return;
        }
        String kind = AliyunRealtimeHandshakeInterceptor.kind(session.getAttributes());
        AliyunRealtimeControlEventGuard.Verdict verdict = guard.check(kind, message.getPayload());
        if (verdict == AliyunRealtimeControlEventGuard.Verdict.REJECTED) {
            sendText(session, String.format(BRIDGE_ERROR_EVENT, "control event rejected"));
            closeWithError(session, CloseStatus.POLICY_VIOLATION, "control event rejected");
            return;
        }
        WebSocket upstream = upstreams.get(session.getId());
        if (upstream == null || upstream.isOutputClosed()) {
            sendText(session, String.format(BRIDGE_ERROR_EVENT, "upstream not connected"));
            return;
        }
        ledger.touch(session.getId());
        upstream.sendText(message.getPayload(), true);
    }

    @Override
    public void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        if (exceedsMessageLimit(session, message.getPayloadLength())) {
            return;
        }
        WebSocket upstream = upstreams.get(session.getId());
        if (upstream == null || upstream.isOutputClosed()) {
            sendText(session, String.format(BRIDGE_ERROR_EVENT, "upstream not connected"));
            return;
        }
        ledger.touch(session.getId());
        upstream.sendBinary(message.getPayload(), true);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        release(session.getId());
        log.info("Aliyun realtime bridge: session={} closed ({})", session.getId(), status);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.warn("Aliyun realtime bridge transport error for session {}: {}", session.getId(), exception.getMessage());
        release(session.getId());
        closeQuietly(session);
    }

    @PreDestroy
    public void shutdown() {
        for (WebSocket upstream : upstreams.values()) {
            closeQuietly(upstream);
        }
        upstreams.clear();
    }

    private boolean exceedsMessageLimit(WebSocketSession session, int length) {
        if (length > properties.getMaxMessageBytes()) {
            closeWithError(session, CloseStatus.TOO_BIG_TO_PROCESS, "message too large");
            return true;
        }
        return false;
    }

    private void release(String sessionId) {
        WebSocket upstream = upstreams.remove(sessionId);
        if (upstream != null) {
            closeQuietly(upstream);
        }
        ledger.release(sessionId);
    }

    /** Upstream → browser forwarding; preserves text / binary message boundaries. */
    private final class UpstreamListener implements WebSocket.Listener {

        private final WebSocketSession session;

        private final StringBuilder textBuffer = new StringBuilder();

        private final ByteArrayOutputStream binaryBuffer = new ByteArrayOutputStream();

        UpstreamListener(WebSocketSession session) {
            this.session = session;
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            textBuffer.append(data);
            if (textBuffer.length() > properties.getMaxMessageBytes()) {
                closeWithError(session, CloseStatus.TOO_BIG_TO_PROCESS, "upstream message too large");
                return null;
            }
            if (!last) {
                webSocket.request(1);
                return null;
            }
            String payload = textBuffer.toString();
            textBuffer.setLength(0);
            ledger.touch(session.getId());
            sendText(session, payload);
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            byte[] bytes = new byte[data.remaining()];
            data.get(bytes);
            binaryBuffer.write(bytes, 0, bytes.length);
            if (binaryBuffer.size() > properties.getMaxMessageBytes()) {
                binaryBuffer.reset();
                closeWithError(session, CloseStatus.TOO_BIG_TO_PROCESS, "upstream message too large");
                return null;
            }
            if (!last) {
                webSocket.request(1);
                return null;
            }
            byte[] payload = binaryBuffer.toByteArray();
            binaryBuffer.reset();
            ledger.touch(session.getId());
            try {
                synchronized (session) {
                    session.sendMessage(new BinaryMessage(payload));
                }
            } catch (IOException | IllegalStateException e) {
                log.debug("Failed to relay binary frame to session {}", session.getId());
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            upstreams.remove(session.getId());
            closeQuietly(session);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            log.warn("Aliyun realtime upstream error for session {}: {}", session.getId(), error.getMessage());
            upstreams.remove(session.getId());
            closeWithError(session, CloseStatus.SERVER_ERROR, "upstream error");
        }
    }

    private static void sendText(WebSocketSession session, String payload) {
        try {
            synchronized (session) {
                session.sendMessage(new TextMessage(payload));
            }
        } catch (IOException | IllegalStateException e) {
            log.debug("Failed to send text to session {}: {}", session.getId(), e.getMessage());
        }
    }

    private void closeWithError(WebSocketSession session, CloseStatus status, String reason) {
        sendText(session, String.format(BRIDGE_ERROR_EVENT, reason));
        release(session.getId());
        closeQuietly(session);
    }

    private static void closeQuietly(WebSocketSession session) {
        try {
            if (session.isOpen()) {
                session.close(CloseStatus.NORMAL);
            }
        } catch (IOException e) {
            log.debug("Failed to close session {}", session.getId(), e);
        }
    }

    private static void closeQuietly(WebSocket webSocket) {
        try {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "bridge closed");
        } catch (Exception e) {
            log.debug("Failed to close upstream websocket");
        }
    }
}
