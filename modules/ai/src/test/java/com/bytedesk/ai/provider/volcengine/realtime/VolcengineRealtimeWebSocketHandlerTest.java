package com.bytedesk.ai.provider.volcengine.realtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeService.Kind;
import com.bytedesk.core.config.properties.BytedeskProperties;

/**
 * {@link VolcengineRealtimeWebSocketHandler} 单元测试：覆盖 debug / enabled / api-key 门禁、
 * API Key 回退、kind 解析、非法上行帧拒绝（不转发）、二进制帧拒绝、桥接 error 事件转义与状态清理。
 * 不建立真实上游连接。
 */
class VolcengineRealtimeWebSocketHandlerTest {

    private VolcengineRealtimeProperties properties;

    private BytedeskProperties bytedeskProperties;

    private VolcengineRealtimeService service;

    private VolcengineRealtimeWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        properties = new VolcengineRealtimeProperties();
        properties.setEnabled(true);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        service = new VolcengineRealtimeService();
        handler = new VolcengineRealtimeWebSocketHandler(properties, service, bytedeskProperties, "ark-key");
    }

    private static WebSocketSession session(String query) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("s1");
        when(session.isOpen()).thenReturn(true);
        when(session.getUri()).thenReturn(URI.create("ws://127.0.0.1/ws/volcengine/realtime" + (query == null ? "" : "?" + query)));
        return session;
    }

    // ────────────────────────────── gating (no upstream connection) ──────────────────────────────

    @Test
    void defaultsShouldBeOptIn() {
        VolcengineRealtimeProperties defaults = new VolcengineRealtimeProperties();
        assertFalse(defaults.isEnabled(), "bridge must be off by default");
        assertEquals("/ws/volcengine/realtime", defaults.getPath());
        assertTrue(defaults.isApiKeyFallback());
        assertEquals("*", defaults.getAllowedOrigins());
    }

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
    void shouldRejectWhenNoKeyResolvable() throws Exception {
        properties.setApiKeyFallback(false);
        WebSocketSession session = session(null);

        handler.afterConnectionEstablished(session);

        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session).sendMessage(captor.capture());
        assertTrue(captor.getValue().getPayload().toString().contains("api key is not configured"));
        verify(session).close(any(CloseStatus.class));
    }

    @Test
    void shouldRejectUnknownKindWithoutConnecting() throws Exception {
        // 使用不可路由的地址 + 非法 kind：kind 校验先于连接，直接关闭
        properties.setBaseUrl("wss://127.0.0.1:1/api/v3");
        WebSocketSession session = session("kind=duplex");

        handler.afterConnectionEstablished(session);

        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session).sendMessage(captor.capture());
        assertTrue(captor.getValue().getPayload().toString().contains("seeduplex, seedrealtime"));
        verify(session).close(any(CloseStatus.class));
    }

    @Test
    void shouldRejectBadBaseUrlWithoutConnecting() throws Exception {
        properties.setBaseUrl("ftp://example.com");
        WebSocketSession session = session("kind=seeduplex");

        handler.afterConnectionEstablished(session);

        verify(session).sendMessage(any(WebSocketMessage.class));
        verify(session).close(any(CloseStatus.class));
    }

    @Test
    void shouldRejectImageFrameForSeeduplexAndNotForward() throws Exception {
        // 未建立上游：先过校验；非法帧应返回 bridge error 而非 "upstream not connected"
        WebSocketSession session = session("kind=seeduplex");
        handler.handleTextMessage(session, new TextMessage(
                "{\"type\":\"input_image_buffer.append\",\"image\":\"AQI=\"}"));

        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session).sendMessage(captor.capture());
        String payload = captor.getValue().getPayload().toString();
        assertTrue(payload.contains("bridge_error"));
        assertTrue(payload.contains("unsupported client event"), payload);
    }

    @Test
    void shouldRejectMalformedClientFrameWithoutForwarding() throws Exception {
        WebSocketSession session = session("kind=seeduplex");
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"input_audio_buffer.append\",\"audio\":\"@@\"}"));

        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session).sendMessage(captor.capture());
        assertTrue(captor.getValue().getPayload().toString().contains("Base64"));
    }

    @Test
    void bridgeErrorShouldEscapeQuotesInReason() throws Exception {
        WebSocketSession session = session("kind=seeduplex");
        // 非法 JSON 的错误信息含引号，必须被转义后仍是合法 JSON
        handler.handleTextMessage(session, new TextMessage("{\"type\": nope}"));

        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session).sendMessage(captor.capture());
        String payload = captor.getValue().getPayload().toString();
        assertTrue(payload.startsWith("{\"type\":\"error\""), payload);
        // 能被重新解析为合法 JSON
        assertNotNull(new com.fasterxml.jackson.databind.ObjectMapper().readTree(payload));
    }

    @Test
    void textFrameWithoutUpstreamShouldAnswerNotConnected() throws Exception {
        WebSocketSession session = session("kind=seeduplex");

        // 合法帧但无上游 → upstream not connected（而不是 bridge 校验错误）
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"response.cancel\"}"));

        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session).sendMessage(captor.capture());
        assertTrue(captor.getValue().getPayload().toString().contains("upstream not connected"));
    }

    @Test
    void binaryFrameFromClientShouldBeRejectedAsMisuse() throws Exception {
        WebSocketSession session = session(null);

        handler.handleBinaryMessage(session, new BinaryMessage(new byte[] { 1 }));

        verify(session).sendMessage(any(WebSocketMessage.class));
        verify(session, never()).close(any(CloseStatus.class));
    }

    @Test
    void closingOrTransportErrorShouldClearPlaybackState() throws Exception {
        WebSocketSession session = session("kind=seedrealtime");
        assertNull(handler.playbackState("s1"));

        handler.afterConnectionClosed(session, CloseStatus.NORMAL);
        assertNull(handler.playbackState("s1"));

        handler.handleTransportError(session, new IllegalStateException("boom"));
        verify(session).close(any(CloseStatus.class));
        assertNull(handler.playbackState("s1"));
    }

    // ────────────────────────────── api key resolution ──────────────────────────────

    @Test
    void voiceKeyShouldTakePrecedenceOverArkKey() {
        properties.setApiKey(" voice-key ");
        assertEquals("voice-key", handler.resolveApiKey());
    }

    @Test
    void shouldFallBackToArkKeyWhenEnabled() {
        properties.setApiKey("");
        assertEquals("ark-key", handler.resolveApiKey());
    }

    @Test
    void shouldNotFallBackWhenDisabled() {
        properties.setApiKeyFallback(false);
        assertNull(handler.resolveApiKey());
    }

    @Test
    void shouldReturnNullWhenNeitherKeyPresent() {
        properties.setApiKey("");
        VolcengineRealtimeWebSocketHandler noKey = new VolcengineRealtimeWebSocketHandler(properties, service,
                bytedeskProperties, "");
        assertNull(noKey.resolveApiKey());
    }

    // ────────────────────────────── kind / uri helpers ──────────────────────────────

    @Test
    void kindOfShouldParseQueryAndDefaultToSeeduplex() {
        assertEquals(Kind.SEEDREALTIME, handler.kindOf(session("kind=seed-realtime")));
        assertEquals(Kind.SEEDREALTIME, handler.kindOf(session("kind=SeedRealtime")));
        assertEquals(Kind.SEEDUPLEX, handler.kindOf(session(null)));
        assertEquals(Kind.SEEDUPLEX, handler.kindOf(session("kind=bogus")));
        assertEquals(Kind.SEEDUPLEX, handler.kindOf(session("other=1")));
    }

    @Test
    void upstreamUrlShouldBeDerivedFromProperties() {
        assertEquals("wss://openspeech.bytedance.com/api/v3/duplex/realtime/dialogue",
                service.upstreamUrl(Kind.SEEDUPLEX, properties.getBaseUrl()));
        assertEquals("wss://openspeech.bytedance.com/api/v3/realtime",
                service.upstreamUrl(Kind.SEEDREALTIME, properties.getBaseUrl()));
    }

    @Test
    void shouldRejectConnectWhenKindMissingButStillGate() throws Exception {
        // 合法 kind + 可连但不可达的地址：连接失败 → SERVER_ERROR 关闭
        properties.setBaseUrl("ws://127.0.0.1:1/api/v3");
        properties.setConnectTimeoutSeconds(1);
        WebSocketSession session = session("kind=seeduplex");

        handler.afterConnectionEstablished(session);

        ArgumentCaptor<CloseStatus> captor = ArgumentCaptor.forClass(CloseStatus.class);
        verify(session).close(captor.capture());
        assertEquals(CloseStatus.SERVER_ERROR, captor.getValue());
        verify(session).sendMessage(any(WebSocketMessage.class));
    }
}
