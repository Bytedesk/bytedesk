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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels.PlaybackState;
import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeService.Kind;
import com.bytedesk.core.config.properties.BytedeskProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * 豆包端到端实时语音（Seeduplex / Seed-Realtime）WebSocket 桥接。
 *
 * <p>浏览器无法给 WebSocket 握手加 {@code X-Api-Key} 头，因此由后端桥接：前端连本地
 * {@code /ws/volcengine/realtime?kind=seeduplex|seedrealtime}，后端用 JDK {@code HttpClient} 连
 * {@code wss://openspeech.bytedance.com/api/v3/...} 并注入 API Key。</p>
 *
 * <p>双向<b>原样转发文本帧</b>（JSON 事件）：客户端 {@code session.create / input_audio_buffer.append /
 * response.cancel / ...} → 上游；上游 {@code session.created / response.output_audio.delta / response.done / ...}
 * → 客户端。音频 / 视频帧以 Base64 放在 JSON 文本帧中，二进制帧视为误用。任一侧关闭即关闭另一侧。</p>
 *
 * <p>上行帧先经 {@link VolcengineRealtimeService#validateClientEvent} 校验（事件名、必填字段、取值范围），
 * 非法帧回桥接 {@code error} 事件且<b>不</b>转发；下游事件经
 * {@link VolcengineRealtimeService#parseServerEvent} 推导播放状态并记入 {@code playbackState} 查询，
 * 便于排障。服务端 5xx 类 {@code error} 事件视为不可恢复：关闭连接让客户端走重连逻辑。</p>
 *
 * https://docs.volcengine.com/docs/doubao-voice/end-to-end-real-time-voice-full-duplex-version
 * https://docs.volcengine.com/docs/doubao-voice/seedrealtime
 */
@Slf4j
@Component
public class VolcengineRealtimeWebSocketHandler extends AbstractWebSocketHandler {

    private static final String BRIDGE_ERROR_EVENT =
            "{\"type\":\"error\",\"error\":{\"code\":\"bridge_error\",\"message\":\"%s\"}}";

    private final VolcengineRealtimeProperties properties;

    private final VolcengineRealtimeService realtimeService;

    private final BytedeskProperties bytedeskProperties;

    /** 方舟 API Key（{@code spring.ai.volcengine.api-key}），仅在 {@code apiKeyFallback=true} 时作为回退 */
    private final String arkApiKey;

    private final HttpClient httpClient;

    /** 浏览器 session id → 上游连接 */
    private final Map<String, WebSocket> upstreams = new ConcurrentHashMap<>();

    /** 浏览器 session id → 桥接推导的播放状态 */
    private final Map<String, PlaybackState> playbackStates = new ConcurrentHashMap<>();

    public VolcengineRealtimeWebSocketHandler(
            VolcengineRealtimeProperties properties,
            VolcengineRealtimeService realtimeService,
            BytedeskProperties bytedeskProperties,
            @Value("${spring.ai.volcengine.api-key:}") String arkApiKey) {
        this.properties = properties;
        this.realtimeService = realtimeService;
        this.bytedeskProperties = bytedeskProperties;
        this.arkApiKey = arkApiKey;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.max(1, properties.getConnectTimeoutSeconds())))
                .build();
    }

    /** 实际使用的上游 API Key：语音 Key 优先；为空且允许回退时用方舟 Key。 */
    public String resolveApiKey() {
        String voiceApiKey = properties.getApiKey();
        if (StringUtils.hasText(voiceApiKey)) {
            return voiceApiKey.trim();
        }
        if (properties.isApiKeyFallback() && StringUtils.hasText(arkApiKey)) {
            return arkApiKey.trim();
        }
        return null;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession browserSession) throws Exception {
        if (!properties.isEnabled() || !Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION, "Volcengine realtime websocket is not available");
            return;
        }
        String apiKey = resolveApiKey();
        if (apiKey == null) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION,
                    "Volcengine realtime api key is not configured");
            return;
        }
        Kind kind;
        try {
            kind = Kind.parse(queryParam(browserSession, "kind"));
        } catch (IllegalArgumentException e) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION, e.getMessage());
            return;
        }
        URI upstreamUri;
        try {
            upstreamUri = URI.create(realtimeService.upstreamUrl(kind, properties.getBaseUrl()));
        } catch (IllegalArgumentException e) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION, e.getMessage());
            return;
        }
        log.info("Volcengine realtime websocket: session={} kind={} connecting to {}",
                browserSession.getId(), kind.name().toLowerCase(), redact(upstreamUri));
        try {
            WebSocket upstream = httpClient.newWebSocketBuilder()
                    .header("X-Api-Key", apiKey)
                    .connectTimeout(Duration.ofSeconds(Math.max(1, properties.getConnectTimeoutSeconds())))
                    .buildAsync(upstreamUri, new UpstreamListener(browserSession, kind))
                    .join();
            upstreams.put(browserSession.getId(), upstream);
            playbackStates.put(browserSession.getId(), PlaybackState.LISTENING);
        } catch (Exception e) {
            log.error("Failed to connect to Volcengine realtime websocket for session {}: {}",
                    browserSession.getId(), e.getMessage());
            closeWithError(browserSession, CloseStatus.SERVER_ERROR, "Failed to connect to Volcengine realtime");
        }
    }

    @Override
    public void handleTextMessage(WebSocketSession browserSession, TextMessage message) throws Exception {
        Kind kind = kindOf(browserSession);
        // 先校验再转发：非法帧即便上游未连接也应得到明确的校验错误，而非含糊的 not connected
        String payload;
        try {
            payload = realtimeService.validateClientEvent(kind, message.getPayload());
        } catch (IllegalArgumentException e) {
            log.debug("Rejected invalid client event from session {}: {}", browserSession.getId(), e.getMessage());
            sendText(browserSession, String.format(BRIDGE_ERROR_EVENT, escape(e.getMessage())));
            return;
        }
        WebSocket upstream = upstreams.get(browserSession.getId());
        if (upstream == null || upstream.isOutputClosed()) {
            sendText(browserSession, String.format(BRIDGE_ERROR_EVENT, "upstream not connected"));
            return;
        }
        // 校验通过后原样转发 JSON 事件，由上游处理
        upstream.sendText(payload, true);
    }

    @Override
    public void handleBinaryMessage(WebSocketSession browserSession, BinaryMessage message) {
        // Realtime 协议音频 / 视频帧以 base64 放在文本帧中；二进制帧视为误用
        sendText(browserSession, String.format(BRIDGE_ERROR_EVENT, "only text frames are accepted"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession browserSession, CloseStatus status) {
        WebSocket upstream = upstreams.remove(browserSession.getId());
        playbackStates.remove(browserSession.getId());
        if (upstream != null) {
            closeQuietly(upstream);
        }
        log.info("Volcengine realtime websocket: session={} closed ({})", browserSession.getId(), status);
    }

    @Override
    public void handleTransportError(WebSocketSession browserSession, Throwable exception) {
        log.warn("Volcengine realtime websocket transport error for session {}: {}",
                browserSession.getId(), exception.getMessage());
        WebSocket upstream = upstreams.remove(browserSession.getId());
        playbackStates.remove(browserSession.getId());
        if (upstream != null) {
            closeQuietly(upstream);
        }
        closeQuietly(browserSession);
    }

    /** 当前桥接推导的播放状态（连接未建立时为 {@code null}）。 */
    public PlaybackState playbackState(String sessionId) {
        return playbackStates.get(sessionId);
    }

    /** 当前连接的版本类型（从握手 {@code kind} 参数解析；默认 seeduplex）。 */
    public Kind kindOf(WebSocketSession browserSession) {
        try {
            return Kind.parse(queryParam(browserSession, "kind"));
        } catch (IllegalArgumentException e) {
            return Kind.SEEDUPLEX;
        }
    }

    /**
     * 上游事件监听：文本帧原样转发到客户端；关闭 / 出错 → 关闭客户端。
     * Realtime 以 {@code response.done} 等事件表示单轮结束但连接保持，不主动断开；由客户端决定何时关闭。
     * 仅服务端 {@code error} 且错误码为 5xx 类时主动断开，让客户端走统一重连。
     */
    private final class UpstreamListener implements WebSocket.Listener {

        private final WebSocketSession browserSession;

        private final Kind kind;

        private final StringBuilder textBuffer = new StringBuilder();

        private UpstreamListener(WebSocketSession browserSession, Kind kind) {
            this.browserSession = browserSession;
            this.kind = kind;
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            textBuffer.append(data);
            if (!last) {
                webSocket.request(1);
                return null;
            }
            String payload = textBuffer.toString();
            textBuffer.setLength(0);
            sendText(browserSession, payload);
            try {
                PlaybackState current = playbackStates.getOrDefault(browserSession.getId(), PlaybackState.LISTENING);
                var event = realtimeService.parseServerEvent(kind, payload, current);
                if (event.getPlaybackState() != null) {
                    playbackStates.put(browserSession.getId(), event.getPlaybackState());
                }
                if (event.getError() != null && realtimeService.shouldReconnect(event.getError().getCode())) {
                    log.warn("Volcengine realtime upstream fatal error code={} for session {}: closing for reconnect",
                            event.getError().getCode(), browserSession.getId());
                    upstreams.remove(browserSession.getId());
                    playbackStates.remove(browserSession.getId());
                    closeWithError(browserSession, CloseStatus.SERVER_ERROR,
                            "upstream error " + event.getError().getCode());
                }
            } catch (IllegalArgumentException e) {
                // 非法上游帧：记录但不中断会话
                log.debug("Ignoring malformed upstream event for session {}: {}", browserSession.getId(), e.getMessage());
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, java.nio.ByteBuffer data, boolean last) {
            // 官方协议不使用二进制帧；若出现则原样透传，避免丢失
            byte[] bytes = new byte[data.remaining()];
            data.get(bytes);
            try {
                synchronized (browserSession) {
                    browserSession.sendMessage(new BinaryMessage(bytes));
                }
            } catch (IOException e) {
                log.debug("Failed to relay binary frame to session {}", browserSession.getId());
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            upstreams.remove(browserSession.getId());
            playbackStates.remove(browserSession.getId());
            closeQuietly(browserSession);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            log.warn("Volcengine realtime upstream error for session {}: {}", browserSession.getId(), error.getMessage());
            upstreams.remove(browserSession.getId());
            playbackStates.remove(browserSession.getId());
            closeWithError(browserSession, CloseStatus.SERVER_ERROR, "Upstream error");
        }
    }

    private static String queryParam(WebSocketSession session, String name) {
        URI uri = session.getUri();
        if (uri == null || uri.getQuery() == null) {
            return null;
        }
        for (String pair : uri.getQuery().split("&")) {
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            if (name.equals(key)) {
                return eq < 0 ? "" : pair.substring(eq + 1);
            }
        }
        return null;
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

    private static void closeWithError(WebSocketSession session, CloseStatus status, String reason) {
        sendText(session, String.format(BRIDGE_ERROR_EVENT, escape(reason)));
        try {
            if (session.isOpen()) {
                session.close(status);
            }
        } catch (IOException e) {
            log.debug("Failed to close session {}", session.getId(), e);
        }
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
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "client closed");
        } catch (Exception e) {
            log.debug("Failed to close upstream websocket", e);
        }
    }

    /** 错误原因嵌入 JSON 字符串前转义，避免引号 / 反斜杠破坏桥接 error 事件。 */
    private static String escape(String reason) {
        if (reason == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(reason.length() + 8);
        for (int i = 0; i < reason.length(); i++) {
            char c = reason.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    /** 日志脱敏：去掉 query，避免误带 key 之类的参数 */
    private static String redact(URI uri) {
        return uri == null ? "null" : uri.getScheme() + "://" + uri.getHost() + uri.getPath();
    }
}
