package com.bytedesk.ai.provider.zhipuai.realtime;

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

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;
import com.bytedesk.core.config.properties.BytedeskProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 Realtime WebSocket 桥接。
 * https://docs.bigmodel.cn/cn/guide/models/sound-and-video/glm-realtime
 *
 * <p>
 * 浏览器无法给 WebSocket 握手加 {@code Authorization} 头，因此由后端桥接：前端连本地
 * {@code /ws/zhipuai/realtime}，后端用 JDK {@code HttpClient} 连
 * {@code wss://open.bigmodel.cn/api/paas/v4/realtime} 并注入 Bearer。
 * 双向<b>原样转发文本帧</b>（JSON 事件）：客户端 {@code session.update / input_audio_buffer.append /
 * response.create / ...} → 上游；上游 {@code session.updated / response.audio.delta / response.done / ...}
 * → 客户端。任一侧关闭即关闭另一侧。
 * </p>
 * <p>
 * 与 DeepSeek TTS 桥接不同：Realtime 协议的音频以 base64 字符串放在 JSON 文本帧中
 * （{@code input_audio_buffer.append.audio} / {@code response.audio.delta.delta}），
 * 不使用二进制帧；客户端发来的二进制帧视为误用。
 * </p>
 */
@Slf4j
@Component
public class ZhipuaiRealtimeWebSocketHandler extends AbstractWebSocketHandler {

    private static final String BRIDGE_ERROR_EVENT =
            "{\"type\":\"error\",\"error\":{\"code\":\"bridge_error\",\"message\":\"%s\"}}";

    private final ZhipuaiRealtimeProperties properties;

    private final BytedeskProperties bytedeskProperties;

    private final String apiKey;

    private final String configuredBaseUrl;

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** 浏览器 session id → 上游连接 */
    private final Map<String, WebSocket> upstreams = new ConcurrentHashMap<>();

    public ZhipuaiRealtimeWebSocketHandler(
            ZhipuaiRealtimeProperties properties,
            BytedeskProperties bytedeskProperties,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl) {
        this.properties = properties;
        this.bytedeskProperties = bytedeskProperties;
        this.apiKey = apiKey;
        this.configuredBaseUrl = baseUrl;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession browserSession) throws Exception {
        if (!properties.isEnabled() || !Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION, "Zhipuai realtime websocket is not available");
            return;
        }
        if (!StringUtils.hasText(apiKey)) {
            closeWithError(browserSession, CloseStatus.POLICY_VIOLATION, "Zhipuai api key is not configured");
            return;
        }
        URI upstreamUri = buildUpstreamUri();
        log.info("Zhipuai realtime websocket: session={} connecting to {}", browserSession.getId(), redact(upstreamUri));
        try {
            WebSocket upstream = httpClient.newWebSocketBuilder()
                    .header("Authorization", "Bearer " + apiKey)
                    .connectTimeout(Duration.ofSeconds(10))
                    .buildAsync(upstreamUri, new UpstreamListener(browserSession))
                    .join();
            upstreams.put(browserSession.getId(), upstream);
        } catch (Exception e) {
            log.error("Failed to connect to Zhipuai realtime websocket for session {}: {}",
                    browserSession.getId(), e.getMessage());
            closeWithError(browserSession, CloseStatus.SERVER_ERROR, "Failed to connect to Zhipuai realtime");
        }
    }

    @Override
    public void handleTextMessage(WebSocketSession browserSession, TextMessage message) throws Exception {
        WebSocket upstream = upstreams.get(browserSession.getId());
        if (upstream == null || upstream.isOutputClosed()) {
            sendText(browserSession, String.format(BRIDGE_ERROR_EVENT, "upstream not connected"));
            return;
        }
        // 原样转发 JSON 事件（session.update / input_audio_buffer.append / response.create ...），由上游校验
        upstream.sendText(message.getPayload(), true);
    }

    @Override
    public void handleBinaryMessage(WebSocketSession browserSession, BinaryMessage message) {
        // Realtime 协议音频以 base64 放在文本帧中；二进制帧视为误用
        sendText(browserSession, String.format(BRIDGE_ERROR_EVENT, "only text frames are accepted"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession browserSession, CloseStatus status) {
        WebSocket upstream = upstreams.remove(browserSession.getId());
        if (upstream != null) {
            closeQuietly(upstream);
        }
        log.info("Zhipuai realtime websocket: session={} closed ({})", browserSession.getId(), status);
    }

    @Override
    public void handleTransportError(WebSocketSession browserSession, Throwable exception) {
        log.warn("Zhipuai realtime websocket transport error for session {}", browserSession.getId(), exception);
        WebSocket upstream = upstreams.remove(browserSession.getId());
        if (upstream != null) {
            closeQuietly(upstream);
        }
        closeQuietly(browserSession);
    }

    /**
     * 上游事件监听：文本帧原样转发到客户端；关闭 / 出错 → 关闭客户端。
     * Realtime 以 {@code response.done} 等事件表示单轮结束但连接保持，不主动断开；由客户端决定何时关闭。
     */
    private final class UpstreamListener implements WebSocket.Listener {

        private final WebSocketSession browserSession;

        private final StringBuilder textBuffer = new StringBuilder();

        private UpstreamListener(WebSocketSession browserSession) {
            this.browserSession = browserSession;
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
            closeQuietly(browserSession);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            log.warn("Zhipuai realtime upstream error for session {}: {}", browserSession.getId(), error.getMessage());
            upstreams.remove(browserSession.getId());
            closeWithError(browserSession, CloseStatus.SERVER_ERROR, "Upstream error");
        }
    }

    /**
     * 构造上游 URI：优先 {@code spring.ai.zhipuai.realtime.base-url}（已是 ws(s) 地址）；
     * 否则按 {@code spring.ai.zhipuai.base-url} 把 http(s) 换成 ws(s)，路径为 /api/paas/v4/realtime。
     */
    public URI buildUpstreamUri() {
        if (StringUtils.hasText(properties.getBaseUrl())) {
            return URI.create(properties.getBaseUrl().trim());
        }
        String base = ZhipuaiUrlUtils.normalizeBaseUrl(configuredBaseUrl);
        String wsBase = base.startsWith("https://") ? "wss://" + base.substring("https://".length())
                : base.startsWith("http://") ? "ws://" + base.substring("http://".length())
                        : base;
        // normalizeBaseUrl 结果形如 https://host/api/paas/v4/，去掉结尾斜杠后拼 /realtime
        return URI.create(StringUtils.trimTrailingCharacter(wsBase, '/') + "/realtime");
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
        sendText(session, String.format(BRIDGE_ERROR_EVENT, reason));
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

    /** 日志脱敏：去掉 query，避免误带 key 之类的参数 */
    private static String redact(URI uri) {
        return uri == null ? "null" : uri.getScheme() + "://" + uri.getHost() + uri.getPath();
    }
}
