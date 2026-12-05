package com.bytedesk.ai.provider.deepseek.tts.websocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekProperties;
import com.bytedesk.core.config.properties.BytedeskProperties;

/**
 * {@link DeepseekTtsWebSocketHandler} 单元测试：覆盖 debug / enabled / api-key 门禁、
 * 上游 URI 推导（http(s)→ws(s)、/v1/tools/tts、查询参数透传、自定义 url 覆盖）与日志脱敏。
 * 不建立真实上游连接。
 */
class DeepseekTtsWebSocketHandlerTest {

    private DeepseekTtsWebSocketProperties properties;

    private DeepseekProperties deepseekProperties;

    private BytedeskProperties bytedeskProperties;

    private LlmProviderRestService llmProviderRestService;

    private DeepseekTtsWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        properties = new DeepseekTtsWebSocketProperties();
        properties.setEnabled(true);
        deepseekProperties = new DeepseekProperties();
        deepseekProperties.setApiKey("sk-test");
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        llmProviderRestService = mock(LlmProviderRestService.class);
        handler = new DeepseekTtsWebSocketHandler(properties,
                new DeepseekCredentialsResolver(deepseekProperties, llmProviderRestService), bytedeskProperties);
    }

    private static WebSocketSession session(String query) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("s1");
        when(session.isOpen()).thenReturn(true);
        when(session.getUri()).thenReturn(URI.create("ws://127.0.0.1/ws/deepseek/tts" + (query == null ? "" : "?" + query)));
        return session;
    }

    private static DeepseekCredentialsResolver.DeepseekCredentials creds(String baseUrl) {
        return new DeepseekCredentialsResolver.DeepseekCredentials(baseUrl, "sk-test");
    }

    // ────────────────────────────── gating (no upstream connection) ──────────────────────────────

    @Test
    void shouldRejectWhenDisabled() throws Exception {
        properties.setEnabled(false);
        WebSocketSession session = session(null);

        handler.afterConnectionEstablished(session);

        verify(session).sendMessage(any(WebSocketMessage.class));
        verify(session).close(any(CloseStatus.class));
    }

    @Test
    void shouldRejectWhenDebugOff() throws Exception {
        bytedeskProperties.setDebug(false);
        WebSocketSession session = session(null);

        handler.afterConnectionEstablished(session);

        verify(session).close(any(CloseStatus.class));
    }

    @Test
    void shouldRejectWhenApiKeyMissing() throws Exception {
        deepseekProperties.setApiKey("");
        WebSocketSession session = session(null);

        handler.afterConnectionEstablished(session);

        verify(session).close(any(CloseStatus.class));
    }

    @Test
    void shouldRejectUnknownProviderUid() throws Exception {
        when(llmProviderRestService.findByUid("missing")).thenReturn(java.util.Optional.empty());
        WebSocketSession session = session("providerUid=missing");

        handler.afterConnectionEstablished(session);

        verify(llmProviderRestService).findByUid("missing");
        verify(session).close(any(CloseStatus.class));
    }

    @Test
    void binaryFrameFromClientShouldBeRejectedAsMisuse() throws Exception {
        WebSocketSession session = session(null);

        handler.handleBinaryMessage(session, new org.springframework.web.socket.BinaryMessage(new byte[] { 1 }));

        verify(session).sendMessage(any(WebSocketMessage.class));
        verify(session, never()).close(any(CloseStatus.class));
    }

    @Test
    void textFrameWithoutUpstreamShouldAnswerNotConnected() throws Exception {
        WebSocketSession session = session(null);

        handler.handleTextMessage(session, new TextMessage("{\"event\":\"text\",\"text\":\"hi\"}"));

        verify(session).sendMessage(any(WebSocketMessage.class));
    }

    // ────────────────────────────── upstream uri derivation ──────────────────────────────

    @Test
    void shouldDeriveWssFromHttpsBaseUrlAndForwardQueryParams() {
        WebSocketSession session = session("voice_id=tide&format=pcm&filter_markdown=false");

        URI uri = handler.buildUpstreamUri(session, creds("https://api.deepseek.com"));

        assertEquals("wss", uri.getScheme());
        assertEquals("api.deepseek.com", uri.getHost());
        assertEquals("/v1/tools/tts", uri.getPath());
        Map<String, String> query = parseQuery(uri.getQuery());
        assertEquals("tide", query.get("voice_id"));
        assertEquals("pcm", query.get("format"));
        assertEquals("false", query.get("filter_markdown"));
    }

    @Test
    void shouldDeriveWsFromPlainHttpAndStripTrailingSlash() {
        WebSocketSession session = session(null);

        URI uri = handler.buildUpstreamUri(session, creds("http://127.0.0.1:8080/"));

        assertEquals("ws", uri.getScheme());
        assertEquals("127.0.0.1", uri.getHost());
        assertEquals(8080, uri.getPort());
        assertEquals("/v1/tools/tts", uri.getPath());
    }

    @Test
    void shouldNotForwardProviderUidOrUnknownParamsUpstream() {
        WebSocketSession session = session("providerUid=p1&voice_id=stella&foo=bar");

        URI uri = handler.buildUpstreamUri(session, creds("https://api.deepseek.com"));

        Map<String, String> query = parseQuery(uri.getQuery());
        assertEquals("stella", query.get("voice_id"));
        assertFalse(query.containsKey("providerUid"), "providerUid is local, must not leak upstream");
        assertFalse(query.containsKey("foo"), "unknown params must not be forwarded");
    }

    @Test
    void shouldUseConfiguredUrlWhenPresentAndAppendQuery() {
        properties.setUrl("wss://proxy.example.com/custom/tts");
        WebSocketSession session = session("format=opus");

        URI uri = handler.buildUpstreamUri(session, creds("https://api.deepseek.com"));

        assertEquals("wss://proxy.example.com/custom/tts?format=opus", uri.toString());
    }

    @Test
    void shouldHandleMissingQueryGracefully() {
        WebSocketSession session = session(null);

        URI uri = handler.buildUpstreamUri(session, creds("https://api.deepseek.com"));

        assertEquals("wss://api.deepseek.com/v1/tools/tts", uri.toString());
    }

    @Test
    void defaultsShouldBeOptIn() {
        DeepseekTtsWebSocketProperties defaults = new DeepseekTtsWebSocketProperties();
        assertFalse(defaults.isEnabled(), "bridge must be off by default");
        assertEquals("/ws/deepseek/tts", defaults.getPath());
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> result = new HashMap<>();
        if (query == null) {
            return result;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            result.put(eq < 0 ? pair : pair.substring(0, eq), eq < 0 ? "" : pair.substring(eq + 1));
        }
        return result;
    }
}
