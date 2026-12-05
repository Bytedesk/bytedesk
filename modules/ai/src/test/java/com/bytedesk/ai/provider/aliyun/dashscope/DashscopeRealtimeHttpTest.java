/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:25:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeHttpService;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeModels.AoqTokenRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeModels.AoqTokenResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeModels.WsTicketRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeModels.WsTicketResponse;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeProperties;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeTicketStore;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeUrlSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * P3 Realtime HTTP 侧：票据签发、WebRTC SDP 转发、AOQ 凭证（请求形态与透传）。
 */
class DashscopeRealtimeHttpTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private AliyunRestClientSupport support;

    private AliyunRealtimeProperties properties;

    private DashscopeRealtimeHttpService service;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        support = support(providers(), authServiceFor(user("org-a", false), false),
                server.url("/api/v1").toString(), "");
        properties = new AliyunRealtimeProperties();
        properties.setEnabled(true);
        properties.setAllowedOrigins(List.of("https://admin.example.com"));
        properties.setAllowedModels(List.of("qwen3.8-omni-flash-realtime", "qwen-audio-3.1-tts-flash"));
        // The mock server is not a DashScope host; point the webrtc endpoint at it explicitly.
        properties.setWebrtcUrl(server.url("/api/v1/webrtc/realtime").toString());
        AliyunRealtimeUrlSupport urlSupport = new AliyunRealtimeUrlSupport(properties);
        service = new DashscopeRealtimeHttpService(support, properties, urlSupport, new AliyunRealtimeTicketStore(properties));
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    @Test
    void wsTicketBindsCallerProviderKindAndModel() {
        WsTicketRequest request = new WsTicketRequest();
        request.setKind("realtime");
        request.setModel("qwen3.8-omni-flash-realtime");

        WsTicketResponse response = service.issueWsTicket(request);

        assertTrue(response.getTicket().length() >= 40, "ticket must be a strong random value");
        assertEquals("aliyun-ticket." + response.getTicket(), response.getProtocol());
        assertEquals("/ws/aliyun/realtime?kind=realtime&model=qwen3.8-omni-flash-realtime", response.getPath());
        assertEquals("qwen3.8-omni-flash-realtime", response.getModel());
        assertEquals("realtime", response.getKind());
        assertTrue(response.getExpiresAt().isAfter(java.time.Instant.now()));
        assertEquals(0, server.getRequestCount(), "ticket issuance must not call the upstream");
    }

    @Test
    void wsTicketRejectsDisallowedModelBadKindAndDisabledBridge() {
        WsTicketRequest badModel = new WsTicketRequest();
        badModel.setKind("realtime");
        badModel.setModel("not-allowed");
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class, () -> service.issueWsTicket(badModel)).getKind());

        WsTicketRequest badKind = new WsTicketRequest();
        badKind.setKind("other");
        badKind.setModel("qwen3.8-omni-flash-realtime");
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.issueWsTicket(badKind)).getKind());

        properties.setEnabled(false);
        WsTicketRequest ok = new WsTicketRequest();
        ok.setKind("realtime");
        ok.setModel("qwen3.8-omni-flash-realtime");
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED,
                assertThrows(AliyunProviderException.class, () -> service.issueWsTicket(ok)).getKind());
    }

    @Test
    void sdpExchangeForwardsOfferWithSdpContentTypeAndReturnsAnswerVerbatim() throws Exception {
        String answer = "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\ns=answer\r\n";
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/sdp").body(answer).build());
        String offer = "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\ns=offer\r\n";

        String result = service.exchangeSdp("qwen3.8-omni-flash-realtime", offer, null);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("POST", recorded.getMethod());
        assertEquals("/api/v1/webrtc/realtime?model=qwen3.8-omni-flash-realtime", recorded.getUrl().encodedPath() + "?"
                + recorded.getUrl().query());
        assertEquals("application/sdp", recorded.getHeaders().get("Content-Type"));
        assertEquals(offer, recorded.getBody().utf8());
        assertEquals("Bearer sk-dashscope-global", recorded.getHeaders().get("Authorization"));
        assertNull(recorded.getHeaders().get("x-dashscope-rtc-transport"), "SDP exchange must not request AOQ");
        assertEquals(answer, result);
    }

    @Test
    void sdpExchangeRejectsBlankOfferAndDisallowedModelWithoutCallingUpstream() {
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class,
                        () -> service.exchangeSdp("qwen3.8-omni-flash-realtime", "  ", null)).getKind());
        assertEquals(AliyunProviderException.Kind.FORBIDDEN,
                assertThrows(AliyunProviderException.class,
                        () -> service.exchangeSdp("other-model", "v=0", null)).getKind());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void aoqTokenUsesMoqTransportHeaderAndNeverForwardsCallerIp() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"sid":"sid-1","aoqTokenForClient":"tok-1",
                         "clientRelayEndpoints":[{"endpoint":"121.199.1.1","port":8443,"route_index":0}],
                         "clientRelayCertFingerprint":"sha256/abc","extraInfo":{"workspaceIdHash":"h1"},
                         "sidExpiresInSecs":120}
                        """).build());
        AoqTokenRequest request = new AoqTokenRequest();
        request.setModel("qwen3.8-omni-flash-realtime");
        request.setTokenExpiresInSecs(120);

        AoqTokenResponse response = service.requestAoqToken(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("moq", recorded.getHeaders().get("x-dashscope-rtc-transport"));
        assertEquals("application/json", recorded.getHeaders().get("Content-Type"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals(120, body.path("tokenExpiresInSecs").asInt());
        assertTrue(body.get("clientIp") == null, "clientIp must not be taken from the caller");

        assertEquals("sid-1", response.getSid());
        assertEquals("tok-1", response.getAoqTokenForClient());
        assertEquals(1, response.getClientRelayEndpoints().size());
        assertEquals(8443, response.getClientRelayEndpoints().get(0).get("port"));
        assertEquals("sha256/abc", response.getClientRelayCertFingerprint());
        assertEquals("h1", response.getExtraInfo().get("workspaceIdHash"));
        assertEquals(120, response.getSidExpiresInSecs());
    }

    @Test
    void aoqTokenIsRateLimitedPerUser() {
        properties.setAoqMaxPerMinutePerUser(1);
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("{\"sid\":\"s\"}").build());
        AoqTokenRequest request = new AoqTokenRequest();
        request.setModel("qwen3.8-omni-flash-realtime");
        service.requestAoqToken(request);

        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.requestAoqToken(request)).getKind());
    }
}
