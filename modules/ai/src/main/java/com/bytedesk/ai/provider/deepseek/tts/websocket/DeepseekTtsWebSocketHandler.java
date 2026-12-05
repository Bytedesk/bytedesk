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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.core.config.properties.BytedeskProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek TTS WebSocket 桥接。
 * https://api-docs.deepseek.com/zh-cn/guides/tts
 *
 * <p>
 * 浏览器无法给 WebSocket 握手加 {@code Authorization} 头，因此由后端桥接：
 * 前端连本地 {@code /ws/deepseek/tts?voice_id=stella&format=pcm[&providerUid=...]}，
 * 后端用 JDK {@code HttpClient} 连 {@code wss://api.deepseek.com/v1/tools/tts?...} 并注入 Bearer。
 * 双向<b>原样转发</b>：客户端文本帧 → 上游文本帧；上游二进制音频帧 → 客户端二进制帧；
 * 上游文本帧（{@code {"event":"finish",...}}）→ 客户端文本帧。任一侧关闭即关闭另一侧。
 * </p>
 * <p>
 * 协议（客户端 → 本桥接，与官方一致）：
 * </p>
 * <pre>
 * {"event": "text", "text": "..."}      // 分段发送文本
 * {"event": "finish_text"}              // 最后一段之后
 * </pre>
 * 上游返回二进制音频帧，最后以文本帧 {@code {"event":"finish","code":"success|invalid_input|content_filter|input_timeout|service_error","message":"..."}} 结束。
 * 限制：60 s 无文本会话结束；单次 ≤30 分钟、≤10,000 计费字符 / 64 KiB。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeepseekTtsWebSocketHandler extends AbstractWebSocketHandler {

    private final DeepseekTtsWebSocketProperties properties;

    // private final DeepseekProperties deepseekProperties;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final BytedeskProperties bytedeskProperties;

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** 浏览器 session id → 上游连接 */
    private final Map<String, WebSocket> upstreams = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession browserSession) throws Exception {
        if (!properties.isEnabled() || !Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION, "DeepSeek TTS websocket is not available");
            return;
        }
        String providerUid = queryParam(browserSession, "providerUid");
        DeepseekCredentials credentials;
        try {
            credentials = credentialsResolver.resolve(providerUid);
        } catch (IllegalArgumentException e) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION, e.getMessage());
            return;
        }
        if (!StringUtils.hasText(credentials.apiKey())) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION, "Deepseek api key is not configured");
            return;
        }
        URI upstreamUri = buildUpstreamUri(browserSession, credentials);
        log.info("DeepSeek TTS websocket: session={} connecting to {} (format={})",
                browserSession.getId(), redact(upstreamUri), queryParam(browserSession, "format"));
        try {
            WebSocket upstream = httpClient.newWebSocketBuilder()
                    .header("Authorization", "Bearer " + credentials.apiKey())
                    .connectTimeout(Duration.ofSeconds(10))
                    .buildAsync(upstreamUri, new UpstreamListener(browserSession))
                    .join();
            upstreams.put(browserSession.getId(), upstream);
        } catch (Exception e) {
            log.error("Failed to connect to DeepSeek TTS websocket for session {}: {}",
                    browserSession.getId(), e.getMessage());
            closeWithError(browserSession, CloseStatus.SERVER_ERROR, "Failed to connect to DeepSeek TTS");
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession browserSession, TextMessage message) throws Exception {
        WebSocket upstream = upstreams.get(browserSession.getId());
        if (upstream == null || upstream.isOutputClosed()) {
            sendText(browserSession, "{\"event\":\"error\",\"code\":\"not_connected\",\"message\":\"upstream not connected\"}");
            return;
        }
        // 原样转发文本（{"event":"text",...} / {"event":"finish_text"}），由上游校验
        upstream.sendText(message.getPayload(), true);
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession browserSession, BinaryMessage message) {
        // 官方协议客户端只发文本；二进制帧视为误用
        sendText(browserSession, "{\"event\":\"error\",\"code\":\"invalid_input\",\"message\":\"only text frames are accepted\"}");
    }

    @Override
    public void afterConnectionClosed(WebSocketSession browserSession, CloseStatus status) {
        WebSocket upstream = upstreams.remove(browserSession.getId());
        if (upstream != null) {
            closeQuietly(upstream);
        }
        log.info("DeepSeek TTS websocket: session={} closed ({})", browserSession.getId(), status);
    }

    @Override
    public void handleTransportError(WebSocketSession browserSession, Throwable exception) {
        log.warn("DeepSeek TTS websocket transport error for session {}", browserSession.getId(), exception);
        WebSocket upstream = upstreams.remove(browserSession.getId());
        if (upstream != null) {
            closeQuietly(upstream);
        }
        closeQuietly(browserSession);
    }

    /**
     * 上游事件监听：二进制 → 客户端二进制；文本 → 客户端文本；关闭 → 关闭客户端。
     */
    private final class UpstreamListener implements WebSocket.Listener {

        private final WebSocketSession browserSession;

        private final StringBuilder textBuffer = new StringBuilder();

        private UpstreamListener(WebSocketSession browserSession) {
            this.browserSession = browserSession;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, java.nio.ByteBuffer data, boolean last) {
            byte[] bytes = new byte[data.remaining()];
            data.get(bytes);
            try {
                synchronized (browserSession) {
                    browserSession.sendMessage(new BinaryMessage(bytes));
                }
            } catch (IOException e) {
                log.warn("Failed to relay audio frame to session {}: {}", browserSession.getId(), e.getMessage());
                webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "client gone").thenRun(() -> closeQuietly(webSocket));
            }
            webSocket.request(1);
            return null;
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
            // 终止事件：finish 后由上游关闭；这里主动收尾，避免客户端悬挂
            if (payload.contains("\"event\":\"finish\"") || payload.contains("\"event\": \"finish\"")) {
                webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "finished").thenRun(() -> {
                    upstreams.remove(browserSession.getId());
                    closeQuietly(browserSession);
                });
                return null;
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            upstreams.remove(browserSession.getId());
            closeQuietly(browserSession);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            log.warn("DeepSeek TTS upstream error for session {}: {}", browserSession.getId(), error.getMessage());
            upstreams.remove(browserSession.getId());
            closeWithError(browserSession, CloseStatus.SERVER_ERROR, "Upstream error");
        }
    }

    /**
     * 构造上游 URI：优先 {@code spring.ai.deepseek.tts.websocket.url}；否则按 base-url 把 http(s) 换成 ws(s)，
     * 路径固定 /v1/tools/tts，透传客户端的 voice_id / format / filter_markdown 查询参数。
     */
    URI buildUpstreamUri(WebSocketSession browserSession, DeepseekCredentials credentials) {
        if (StringUtils.hasText(properties.getUrl())) {
            return URI.create(appendQuery(properties.getUrl(), browserSession));
        }
        String base = credentials.baseUrl();
        String wsBase = base.startsWith("https://") ? "wss://" + base.substring("https://".length())
                : base.startsWith("http://") ? "ws://" + base.substring("http://".length())
                        : base;
        return URI.create(appendQuery(StringUtils.trimTrailingCharacter(wsBase, '/') + "/v1/tools/tts", browserSession));
    }

    private static String appendQuery(String url, WebSocketSession session) {
        StringBuilder sb = new StringBuilder(url);
        String sep = url.contains("?") ? "&" : "?";
        for (String name : new String[] { "voice_id", "format", "filter_markdown" }) {
            String value = queryParam(session, name);
            if (StringUtils.hasText(value)) {
                sb.append(sep).append(name).append('=').append(value);
                sep = "&";
            }
        }
        return sb.toString();
    }

    private static String queryParam(WebSocketSession session, String name) {
        try {
            String query = session.getUri() == null ? null : session.getUri().getQuery();
            if (query == null) {
                return null;
            }
            for (String pair : query.split("&")) {
                int eq = pair.indexOf('=');
                String key = eq < 0 ? pair : pair.substring(0, eq);
                if (name.equals(key)) {
                    return eq < 0 ? "" : java.net.URLDecoder.decode(pair.substring(eq + 1), java.nio.charset.StandardCharsets.UTF_8);
                }
            }
        } catch (Exception e) {
            log.debug("Failed to parse query param {}", name, e);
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
        sendText(session, "{\"event\":\"error\",\"code\":\"bridge_error\",\"message\":\"" + reason + "\"}");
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
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "client closed");
        } catch (Exception e) {
            log.debug("Failed to close upstream websocket", e);
        }
    }

    /** 日志脱敏：去掉 query，避免误带 key 之类的参数 */
    private static String redact(URI uri) {
        return uri == null ? "null" : uri.getScheme() + "://" + uri.getHost() + uri.getPath();
    }
}
