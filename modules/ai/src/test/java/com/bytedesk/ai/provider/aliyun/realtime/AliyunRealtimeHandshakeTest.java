/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.realtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeUrlSupport.Kind;

/**
 * P3 实时桥接：票据、握手、控制事件校验、URL 解析、连接账本。
 */
class AliyunRealtimeHandshakeTest {

    private AliyunRealtimeProperties properties;

    private AliyunRealtimeTicketStore tickets;

    private AliyunRealtimeUrlSupport urlSupport;

    private AliyunRealtimeHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        properties = new AliyunRealtimeProperties();
        properties.setEnabled(true);
        properties.setAllowedOrigins(List.of("https://admin.example.com"));
        properties.setAllowedModels(List.of("qwen3.8-omni-flash-realtime", "qwen-audio-3.1-tts-flash", "qwen-audio-3.1-live"));
        tickets = new AliyunRealtimeTicketStore(properties);
        urlSupport = new AliyunRealtimeUrlSupport(properties);
        interceptor = new AliyunRealtimeHandshakeInterceptor(tickets, urlSupport, properties);
    }

    // ────────────────────────────── tickets ──────────────────────────────

    @Test
    void ticketIsSingleUseAndExpires() throws Exception {
        String token = tickets.issue("u1", "org-a", null, "qwen3.8-omni-flash-realtime");
        assertNotNull(tickets.consume(token), "first consumption must succeed");
        assertNull(tickets.consume(token), "replay must fail");

        properties.setTicketTtlSeconds(-1);
        String expired = tickets.issue("u1", "org-a", null, "qwen3.8-omni-flash-realtime");
        assertNull(tickets.consume(expired), "expired ticket must fail");
    }

    @Test
    void ticketIssuanceIsRateLimited() {
        properties.setTicketMaxPerMinutePerUser(2);
        tickets.issue("u1", "org-a", null, "m");
        tickets.issue("u1", "org-a", null, "m");
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> tickets.issue("u1", "org-a", null, "m")).getKind());
        // a different user is unaffected
        tickets.issue("u2", "org-a", null, "m");
    }

    @Test
    void ticketRequiresAuthenticatedUser() {
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> tickets.issue(null, "org-a", null, "m")).getKind());
    }

    // ────────────────────────────── handshake ──────────────────────────────

    @Test
    void handshakeAcceptsValidTicketAndPutsContextInAttributes() {
        String ticket = tickets.issue("u1", "org-a", null, "qwen3.8-omni-flash-realtime");
        ServerHttpRequest request = handshakeRequest(ticket, "qwen3.8-omni-flash-realtime");
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        Map<String, Object> attributes = new java.util.HashMap<>();

        assertTrue(interceptor.beforeHandshake(request, response, null, attributes));
        assertEquals(200, servletResponse.getStatus(), "a successful handshake must not set an error status");
        assertEquals("u1", AliyunRealtimeHandshakeInterceptor.ticket(attributes).userUid());
        assertEquals("qwen3.8-omni-flash-realtime", AliyunRealtimeHandshakeInterceptor.model(attributes));
        assertEquals("realtime", AliyunRealtimeHandshakeInterceptor.kind(attributes));
    }

    @Test
    void handshakeRejectsUnknownOriginAndMissingTicket() {
        ServerHttpRequest foreignOrigin = serverHttpRequest(
                "http://localhost/ws/aliyun/realtime?kind=realtime&model=qwen3.8-omni-flash-realtime", "Origin", "https://evil.example.com");
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        assertFalse(interceptor.beforeHandshake(foreignOrigin, response, null, new java.util.HashMap<>()));
        assertEquals(403, servletResponse.getStatus());

        ServerHttpRequest noTicket = serverHttpRequest(
                "http://localhost/ws/aliyun/realtime?kind=realtime&model=qwen3.8-omni-flash-realtime", "Origin", "https://admin.example.com");
        MockHttpServletResponse servletResponse2 = new MockHttpServletResponse();
        ServerHttpResponse response2 = new ServletServerHttpResponse(servletResponse2);
        assertFalse(interceptor.beforeHandshake(noTicket, response2, null, new java.util.HashMap<>()));
        assertEquals(403, servletResponse2.getStatus());
    }

    @Test
    void handshakeRejectsReplayedTicketAndDisallowedModel() {
        String ticket = tickets.issue("u1", "org-a", null, "qwen3.8-omni-flash-realtime");
        tickets.consume(ticket); // replayed elsewhere
        ServerHttpRequest replay = handshakeRequest(ticket, "qwen3.8-omni-flash-realtime");
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        assertFalse(interceptor.beforeHandshake(replay, response, null, new java.util.HashMap<>()));

        String ok = tickets.issue("u1", "org-a", null, "qwen3.8-omni-flash-realtime");
        ServerHttpRequest disallowed = handshakeRequest(ok, "not-allowed-model");
        MockHttpServletResponse servletResponse2 = new MockHttpServletResponse();
        ServerHttpResponse response2 = new ServletServerHttpResponse(servletResponse2);
        assertFalse(interceptor.beforeHandshake(disallowed, response2, null, new java.util.HashMap<>()));
        assertEquals(403, servletResponse2.getStatus());
    }

    @Test
    void handshakeRejectsQueryParameterTicket() {
        // Tickets must never travel in the URL (they would reach access logs).
        String ticket = tickets.issue("u1", "org-a", null, "qwen3.8-omni-flash-realtime");
        ServerHttpRequest request = serverHttpRequest(
                "http://localhost/ws/aliyun/realtime?kind=realtime&model=qwen3.8-omni-flash-realtime&ticket=" + ticket,
                "Origin", "https://admin.example.com");
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        assertFalse(interceptor.beforeHandshake(request, response, null, new java.util.HashMap<>()));
        assertEquals(403, servletResponse.getStatus());
        // the ticket is NOT consumed by a rejected handshake and can still be used once via the header
        assertNotNull(tickets.consume(ticket));
    }

    @Test
    void handshakeRejectsWhenDisabled() {
        properties.setEnabled(false);
        String ticket = tickets.issue("u1", "org-a", null, "qwen3.8-omni-flash-realtime");
        ServerHttpRequest request = handshakeRequest(ticket, "qwen3.8-omni-flash-realtime");
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        assertFalse(interceptor.beforeHandshake(request, response, null, new java.util.HashMap<>()));
        assertEquals(403, servletResponse.getStatus());
    }

    @Test
    void bearerHeaderCarriesTicketForNonBrowserClients() {
        String ticket = tickets.issue("u1", "org-a", null, "qwen3.8-omni-flash-realtime");
        // No Origin header (non-browser client); ticket in Authorization: Bearer
        ServerHttpRequest request = serverHttpRequest(
                "http://localhost/ws/aliyun/realtime?kind=inference&model=qwen-audio-3.1-tts-flash",
                "Authorization", "Bearer " + ticket);
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        Map<String, Object> attributes = new java.util.HashMap<>();
        assertTrue(interceptor.beforeHandshake(request, response, null, attributes));
        assertEquals("inference", AliyunRealtimeHandshakeInterceptor.kind(attributes));
    }

    // ────────────────────────────── control events ──────────────────────────────

    @Test
    void guardAllowsRunTaskForAllowListedModelAndRejectsOthers() {
        AliyunRealtimeControlEventGuard guard = new AliyunRealtimeControlEventGuard(urlSupport);
        String ok = "{\"header\":{\"action\":\"run-task\",\"task_id\":\"t1\"},\"payload\":{\"model\":\"qwen-audio-3.1-tts-flash\"}}";
        String bad = "{\"header\":{\"action\":\"run-task\",\"task_id\":\"t1\"},\"payload\":{\"model\":\"expensive-model\"}}";
        String other = "{\"header\":{\"action\":\"continue-task\",\"task_id\":\"t1\"},\"payload\":{\"input\":{\"text\":\"hi\"}}}";

        assertEquals(AliyunRealtimeControlEventGuard.Verdict.ALLOWED, guard.check("inference", ok));
        assertEquals(AliyunRealtimeControlEventGuard.Verdict.REJECTED, guard.check("inference", bad));
        assertEquals(AliyunRealtimeControlEventGuard.Verdict.PASS_THROUGH, guard.check("inference", other));
        assertEquals(AliyunRealtimeControlEventGuard.Verdict.REJECTED, guard.check("inference", "{not json"));
    }

    @Test
    void guardChecksLiveSessionModelOnlyWhenPresent() {
        AliyunRealtimeControlEventGuard guard = new AliyunRealtimeControlEventGuard(urlSupport);
        String explicit = "{\"type\":\"session.update\",\"session\":{\"model\":\"qwen-audio-3.1-live\"}}";
        String bad = "{\"type\":\"session.update\",\"session\":{\"model\":\"other\"}}";
        String absent = "{\"type\":\"session.update\",\"session\":{\"voice\":\"Tina\"}}";
        String audio = "{\"type\":\"session.input_audio.append\",\"audio\":\"QUJD\"}";

        assertEquals(AliyunRealtimeControlEventGuard.Verdict.ALLOWED, guard.check("live", explicit));
        assertEquals(AliyunRealtimeControlEventGuard.Verdict.REJECTED, guard.check("live", bad));
        assertEquals(AliyunRealtimeControlEventGuard.Verdict.ALLOWED, guard.check("live", absent));
        assertEquals(AliyunRealtimeControlEventGuard.Verdict.PASS_THROUGH, guard.check("live", audio));
    }

    @Test
    void guardPassesRealtimeFramesThroughUntouched() {
        AliyunRealtimeControlEventGuard guard = new AliyunRealtimeControlEventGuard(urlSupport);
        assertEquals(AliyunRealtimeControlEventGuard.Verdict.PASS_THROUGH,
                guard.check("realtime", "{\"type\":\"session.update\",\"session\":{\"model\":\"anything\"}}"));
        assertEquals(AliyunRealtimeControlEventGuard.Verdict.PASS_THROUGH, guard.check("realtime", "not json at all"));
    }

    // ────────────────────────────── URL resolution ──────────────────────────────

    @Test
    void urlSupportDerivesWorkspaceAndSharedDomainsAndRejectsCustomHosts() {
        String workspace = "https://ws-123.cn-beijing.maas.aliyuncs.com/api/v1";
        assertEquals("wss://ws-123.cn-beijing.maas.aliyuncs.com/api-ws/v1/realtime?model=qwen3.8-omni-flash-realtime",
                urlSupport.websocket(Kind.REALTIME, "qwen3.8-omni-flash-realtime", workspace).toString());
        assertEquals("wss://ws-123.cn-beijing.maas.aliyuncs.com/api-ws/v1/inference",
                urlSupport.websocket(Kind.INFERENCE, "m", workspace).toString());
        assertEquals("wss://ws-123.cn-beijing.maas.aliyuncs.com/api-ws/v1/live?model=qwen-audio-3.1-live",
                urlSupport.websocket(Kind.LIVE, "qwen-audio-3.1-live", workspace).toString());
        assertEquals("https://ws-123.cn-beijing.maas.aliyuncs.com/api/v1/webrtc/realtime?model=qwen3.8-omni-flash-realtime",
                urlSupport.webrtc("qwen3.8-omni-flash-realtime", workspace).toString());

        String shared = "https://dashscope.aliyuncs.com/api/v1";
        assertEquals("wss://dashscope.aliyuncs.com/api-ws/v1/realtime?model=qwen3.8-omni-flash-realtime",
                urlSupport.websocket(Kind.REALTIME, "qwen3.8-omni-flash-realtime", shared).toString());

        // LIVE requires a workspace-dedicated domain
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, assertThrows(AliyunProviderException.class,
                () -> urlSupport.websocket(Kind.LIVE, "qwen-audio-3.1-live", shared)).getKind());
        // custom hosts are refused rather than guessed (both websocket and webrtc)
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, assertThrows(AliyunProviderException.class,
                () -> urlSupport.websocket(Kind.REALTIME, "m", "https://gateway.example.com/api/v1")).getKind());
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, assertThrows(AliyunProviderException.class,
                () -> urlSupport.webrtc("m", "https://gateway.example.com/api/v1")).getKind());
        assertEquals("https://dashscope.aliyuncs.com/api/v1/webrtc/realtime?model=m",
                urlSupport.webrtc("m", shared).toString());
    }

    @Test
    void urlSupportAppliesExplicitTemplatesAndWorkspacePlaceholder() {
        properties.setWsUrl("wss://{workspaceId}.cn-beijing.maas.aliyuncs.com/api-ws/v1/inference");
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, assertThrows(AliyunProviderException.class,
                () -> urlSupport.websocket(Kind.INFERENCE, "m", null)).getKind());
        properties.setWorkspaceId("ws-xyz");
        assertEquals("wss://ws-xyz.cn-beijing.maas.aliyuncs.com/api-ws/v1/inference",
                urlSupport.websocket(Kind.INFERENCE, "m", null).toString());
        properties.setWsUrl("http://insecure.example.com/x");
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, assertThrows(AliyunProviderException.class,
                () -> urlSupport.websocket(Kind.REALTIME, "m", null)).getKind());
    }

    @Test
    void modelAllowListDeniesEmptyAndUnlisted() {
        assertFalse(urlSupport.isModelAllowed(null));
        assertFalse(urlSupport.isModelAllowed(""));
        assertFalse(urlSupport.isModelAllowed("random-model"));
        assertTrue(urlSupport.isModelAllowed("qwen3.8-omni-flash-realtime"));
    }

    // ────────────────────────────── connection ledger ──────────────────────────────

    @Test
    void ledgerEnforcesPerUserAndTotalLimitsAndReleasesSlots() {
        properties.setMaxConcurrentPerUser(2);
        properties.setMaxConcurrentTotal(3);
        AliyunRealtimeConnectionLedger ledger = new AliyunRealtimeConnectionLedger(properties);

        assertNotNull(ledger.tryAcquire("s1", "u1", "org-a", "m"));
        assertNotNull(ledger.tryAcquire("s2", "u1", "org-a", "m"));
        assertNull(ledger.tryAcquire("s3", "u1", "org-a", "m"), "per-user limit");
        assertNotNull(ledger.tryAcquire("s4", "u2", "org-a", "m"));
        assertNull(ledger.tryAcquire("s5", "u3", "org-a", "m"), "total limit");

        ledger.release("s1");
        assertNotNull(ledger.tryAcquire("s6", "u1", "org-a", "m"), "released slot can be reused");
        assertEquals(3, ledger.size());
    }

    @Test
    void ledgerDetectsIdleAndAbsoluteExpiry() throws Exception {
        properties.setIdleTimeoutSeconds(0);
        properties.setMaxSessionDurationSeconds(0);
        AliyunRealtimeConnectionLedger ledger = new AliyunRealtimeConnectionLedger(properties);
        ledger.tryAcquire("s1", "u1", "org-a", "m");
        assertFalse(ledger.isExpired("s1"));

        properties.setIdleTimeoutSeconds(1);
        Thread.sleep(1100);
        assertTrue(ledger.isExpired("s1"), "idle timeout");
        ledger.touch("s1");
        assertFalse(ledger.isExpired("s1"), "touch resets the idle timer");
        assertTrue(ledger.isExpired("unknown"));
    }

    private ServerHttpRequest handshakeRequest(String ticket, String model) {
        return serverHttpRequest("http://localhost/ws/aliyun/realtime?kind=realtime&model=" + model,
                "Origin", "https://admin.example.com",
                "Sec-WebSocket-Protocol", "aliyun-ticket." + ticket);
    }

    /** Build a servlet-based ServerHttpRequest with optional header pairs. */
    private static ServerHttpRequest serverHttpRequest(String url, String... headers) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", url);
        for (int i = 0; i + 1 < headers.length; i += 2) {
            servletRequest.addHeader(headers[i], headers[i + 1]);
        }
        return new ServletServerHttpRequest(servletRequest);
    }

}
