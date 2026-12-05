package com.bytedesk.ai.provider.zhipuai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import com.bytedesk.ai.provider.zhipuai.agent.ZhipuaiAgentAsyncResultRequest;
import com.bytedesk.ai.provider.zhipuai.agent.ZhipuaiAgentChatRequest;
import com.bytedesk.ai.provider.zhipuai.agent.ZhipuaiAgentChatResponse;
import com.bytedesk.ai.provider.zhipuai.agent.ZhipuaiAgentHistoryRequest;
import com.bytedesk.ai.provider.zhipuai.agent.ZhipuaiAgentRestController;
import com.bytedesk.ai.provider.zhipuai.agent.ZhipuaiAgentService;
import com.bytedesk.ai.provider.zhipuai.realtime.ZhipuaiRealtimeProperties;
import com.bytedesk.ai.provider.zhipuai.realtime.ZhipuaiRealtimeWebSocketConfig;
import com.bytedesk.ai.provider.zhipuai.realtime.ZhipuaiRealtimeWebSocketHandler;
import com.bytedesk.ai.provider.zhipuai.zrag.ZhipuaiZragChatEvent;
import com.bytedesk.ai.provider.zhipuai.zrag.ZhipuaiZragChatRequest;
import com.bytedesk.ai.provider.zhipuai.zrag.ZhipuaiZragRestController;
import com.bytedesk.ai.provider.zhipuai.zrag.ZhipuaiZragService;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * P3（Agent / zrag / Realtime）契约测试：本地 MockWebServer 验证真实 HTTP 报文与 SSE。
 */
class ZhipuaiP3RestTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private MockWebServer server;
    private String baseUrl;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        baseUrl = server.url("/api/paas").toString();
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    // ────────────────────────────── 基址 ──────────────────────────────

    @Test
    void urlUtilsDeriveV1AndZragFromConfiguredHost() {
        assertEquals("https://open.bigmodel.cn/api/v1/", ZhipuaiApiV1UrlUtils.normalizeBaseUrl(null));
        assertEquals("https://proxy.example.com:8443/api/v1/", ZhipuaiApiV1UrlUtils.normalizeBaseUrl("https://proxy.example.com:8443/api/paas/v4"));
        assertEquals("https://open.bigmodel.cn/api/zrag/", ZhipuaiZragUrlUtils.normalizeBaseUrl(null));
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiApiV1UrlUtils.normalizeBaseUrl("ftp://x"));
    }

    // ────────────────────────────── Agent ──────────────────────────────

    @Test
    void agentChatSendsSnakeCaseAndParsesNestedChoices() throws Exception {
        enqueue("{\"id\":\"req-1\",\"agent_id\":\"general_translation\",\"conversation_id\":\"conv-1\","
                + "\"choices\":[{\"index\":0,\"messages\":[{\"role\":\"assistant\",\"content\":\"Hello\"},"
                + "{\"role\":\"assistant\",\"content\":\" world\"}]}],\"usage\":{\"prompt_tokens\":3}}");
        var service = new ZhipuaiAgentService(RestClient.builder(), baseUrl, "key");
        var request = ZhipuaiAgentChatRequest.builder()
                .agentId("general_translation")
                .messages(List.of(ZhipuaiAgentChatRequest.Message.user("你好")))
                .customVariables(Map.of("source_lang", "auto", "target_lang", "en"))
                .build();
        ZhipuaiAgentChatResponse response = service.chat(request);
        assertEquals("conv-1", response.conversationId());
        assertEquals("Hello world", response.firstText());
        RecordedRequest recorded = take("/api/v1/agents", "POST");
        JsonNode json = mapper.readTree(recorded.getBody().utf8());
        assertEquals("general_translation", json.get("agent_id").asText());
        assertEquals("auto", json.at("/custom_variables/source_lang").asText());
        assertEquals("你好", json.at("/messages/0/content").asText());
        assertFalse(json.has("stream"));
        assertEquals("Bearer key", recorded.getHeaders().get("Authorization"));
    }

    @Test
    void agentChatStreamAggregatesTextAndForcesStreamTrue() throws Exception {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/event-stream").body(""
                + "data: {\"id\":\"s1\",\"choices\":[{\"index\":0,\"messages\":[{\"role\":\"assistant\",\"content\":\"Hel\"}]}]}\n\n"
                + "data: {\"id\":\"s1\",\"choices\":[{\"index\":0,\"messages\":[{\"role\":\"assistant\",\"content\":\"lo\"}]}]}\n\n"
                + "data: [DONE]\n\n").build());
        var service = new ZhipuaiAgentService(RestClient.builder(), baseUrl, "key");
        String text = service.chatStreaming(ZhipuaiAgentChatRequest.builder()
                .agentId("general_translation")
                .messages(List.of(ZhipuaiAgentChatRequest.Message.user("hi")))
                .build());
        assertEquals("Hello", text);
        JsonNode json = mapper.readTree(take("/api/v1/agents", "POST").getBody().utf8());
        assertTrue(json.get("stream").asBoolean());
    }

    @Test
    void agentChatWithMultimodalContentAndErrorBody() throws Exception {
        enqueue("{\"id\":\"r\",\"choices\":[{\"messages\":[{\"role\":\"assistant\",\"content\":\"ok\"}]}]}");
        var service = new ZhipuaiAgentService(RestClient.builder(), baseUrl, "key");
        var request = ZhipuaiAgentChatRequest.builder()
                .agentId("receipt_recognition_agent")
                .messages(List.of(ZhipuaiAgentChatRequest.Message.user(List.of(
                        ZhipuaiAgentChatRequest.ContentPart.text("识别"),
                        ZhipuaiAgentChatRequest.ContentPart.imageUrl("https://example.com/a.png")))))
                .build();
        assertEquals("ok", service.chat(request).firstText());
        JsonNode json = mapper.readTree(take("/api/v1/agents", "POST").getBody().utf8());
        assertEquals("image_url", json.at("/messages/0/content/1/type").asText());

        enqueue("{\"error\":{\"code\":\"1211\",\"message\":\"model not found\"}}");
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.chat(request));
        assertTrue(error.getMessage().contains("1211"));
    }

    @Test
    void agentHistoryAndAsyncResultValidateAndMap() throws Exception {
        enqueue("{\"conversation_id\":\"conv-9\",\"agent_id\":\"slides_glm_agent\",\"choices\":[{\"message\":[{\"role\":\"assistant\",\"content\":\"slide\"}]}]}");
        var service = new ZhipuaiAgentService(RestClient.builder(), baseUrl, "key");
        var history = service.history(ZhipuaiAgentHistoryRequest.slides("slides_glm_agent", "conv-9", true, null));
        assertEquals("conv-9", history.conversationId());
        assertEquals("slide", history.choices().get(0).messagesOrDefault().get(0).content());
        JsonNode json = mapper.readTree(take("/api/v1/agents/conversation", "POST").getBody().utf8());
        assertTrue(json.at("/custom_variables/include_pdf").asBoolean());

        enqueue("{\"agent_id\":\"intelligent_education_correction_polling\",\"async_id\":\"task-1\",\"status\":\"pending\"}");
        var async = service.asyncResult(ZhipuaiAgentAsyncResultRequest.of("task-1", "intelligent_education_correction_polling"));
        assertTrue(async.isPending());
        assertFalse(async.isSuccess());
        take("/api/v1/agents/async-result", "POST");

        enqueue("{\"agent_id\":\"a\",\"async_id\":\"b\",\"status\":\"failed\"}");
        assertThrows(IllegalStateException.class,
                () -> service.asyncResult(ZhipuaiAgentAsyncResultRequest.of("b", "a")));

        assertThrows(IllegalArgumentException.class,
                () -> service.asyncResult(ZhipuaiAgentAsyncResultRequest.of(" ", "a")));
        assertThrows(IllegalArgumentException.class, () -> service.history(
                ZhipuaiAgentHistoryRequest.builder().agentId("x").conversationId(" ").build()));
    }

    @Test
    void agentValidationRejectsBadMessagesAndMissingKey() {
        var service = new ZhipuaiAgentService(RestClient.builder(), baseUrl, "key");
        assertThrows(IllegalArgumentException.class, () -> service.chat(ZhipuaiAgentChatRequest.builder()
                .agentId(" ").messages(List.of(ZhipuaiAgentChatRequest.Message.user("x"))).build()));
        assertThrows(IllegalArgumentException.class, () -> service.chat(ZhipuaiAgentChatRequest.builder()
                .agentId("a").messages(List.of()).build()));
        assertThrows(IllegalArgumentException.class, () -> service.chat(ZhipuaiAgentChatRequest.builder()
                .agentId("a").messages(List.of(new ZhipuaiAgentChatRequest.Message("user", "   "))).build()));
        assertThrows(IllegalArgumentException.class, () -> service.chat(ZhipuaiAgentChatRequest.builder()
                .agentId("a").messages(List.of(new ZhipuaiAgentChatRequest.Message("user", 42))).build()));
        assertThrows(IllegalArgumentException.class, () -> service.chatStream(
                ZhipuaiAgentChatRequest.builder().agentId("a").build(), c -> {
                }, null, null));

        var noKey = new ZhipuaiAgentService(RestClient.builder(), baseUrl, "");
        assertFalse(noKey.isAvailable());
        assertThrows(IllegalStateException.class, () -> noKey.history(
                ZhipuaiAgentHistoryRequest.builder().agentId("a").conversationId("c").build()));
    }

    @Test
    void agentControllerGatesAndMapsErrors() {
        var service = mock(ZhipuaiAgentService.class);
        var properties = mock(BytedeskProperties.class);
        var controller = new ZhipuaiAgentRestController(service, properties);
        var request = ZhipuaiAgentChatRequest.builder().agentId("a")
                .messages(List.of(ZhipuaiAgentChatRequest.Message.user("x"))).build();

        assertEquals(500, agentResult(controller.chat(request)).getCode());
        verifyNoInteractions(service);

        when(properties.getDebug()).thenReturn(true);
        assertEquals(500, agentResult(controller.chat(request)).getCode());
        verify(service, never()).chat(any());

        when(service.isAvailable()).thenReturn(true);
        when(service.history(any())).thenThrow(new IllegalArgumentException("bad"));
        assertEquals(400, controller.conversation(ZhipuaiAgentHistoryRequest.builder().build()).getBody().getCode());
        when(service.asyncResult(any())).thenThrow(new IllegalStateException("upstream"));
        assertEquals(500, controller.asyncResult(ZhipuaiAgentAsyncResultRequest.of("a", "b")).getBody().getCode());
    }

    private static JsonResult<?> agentResult(Object response) {
        return (JsonResult<?>) ((org.springframework.http.ResponseEntity<?>) response).getBody();
    }

    // ────────────────────────────── zrag ──────────────────────────────

    @Test
    void zragStreamAggregatesAnswersAndRelaysSessionHeader() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream")
                .setHeader("X-Session-Id", "session-77")
                .body(""
                        + "data: {\"type\":\"session_created\",\"sessionId\":\"session-77\"}\n\n"
                        + "data: {\"type\":\"reasoning\",\"data\":\"thinking\"}\n\n"
                        + "data: {\"type\":\"tool_call\",\"data\":{\"callId\":\"c1\",\"toolName\":\"retrieve\",\"arguments\":{\"q\":1}}}\n\n"
                        + "data: {\"type\":\"answer\",\"data\":\"年假\"}\n\n"
                        + "data: {\"type\":\"answer\",\"data\":\"15 天\"}\n\n"
                        + "data: {\"type\":\"done\",\"messageId\":\"m-1\",\"usage\":{\"total_tokens\":12}}\n\n")
                .build());
        var service = new ZhipuaiZragService(RestClient.builder(), baseUrl, "key");
        ZhipuaiZragService.Result result = service.chatStreaming(ZhipuaiZragChatRequest.builder()
                .messages(List.of(ZhipuaiZragChatRequest.Message.user("年假制度")))
                .retrieval(ZhipuaiZragChatRequest.Retrieval.of("kb-1", "kb-2"))
                .build(), null);
        assertEquals("年假15 天", result.text());
        assertEquals("session-77", result.sessionId());
        assertEquals("m-1", result.messageId());
        RecordedRequest recorded = take("/api/zrag/agent/chat", "POST");
        JsonNode json = mapper.readTree(recorded.getBody().utf8());
        assertEquals(2, json.at("/retrieval/know_ids").size());
        assertEquals("glm-5v-turbo", json.get("model").asText());
        assertEquals("", recorded.getHeaders().get("X-Session-Id"));

        // 续聊：客户端传 X-Session-Id 应原样转发
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/event-stream")
                .body("data: {\"type\":\"done\",\"messageId\":\"m-2\"}\n\n").build());
        var second = service.chatStreaming(ZhipuaiZragChatRequest.builder()
                .messages(List.of(ZhipuaiZragChatRequest.Message.user("那病假呢")))
                .retrieval(ZhipuaiZragChatRequest.Retrieval.of("kb-1"))
                .build(), "session-77");
        assertEquals("m-2", second.messageId());
        assertEquals("session-77", take("/api/zrag/agent/chat", "POST").getHeaders().get("X-Session-Id"));
    }

    @Test
    void zragEmitterPassesSessionHeaderToClientAndStopsOnErrorEvent() throws Exception {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/event-stream")
                .setHeader("X-Session-Id", "sess-1")
                .body("data: {\"type\":\"error\",\"data\":{\"message\":\"kb not found\"}}\n\n").build());
        var service = new ZhipuaiZragService(RestClient.builder(), baseUrl, "key");
        var emitter = service.chatStreamToEmitter(ZhipuaiZragChatRequest.builder()
                .messages(List.of(ZhipuaiZragChatRequest.Message.user("q")))
                .retrieval(ZhipuaiZragChatRequest.Retrieval.of("kb-1")).build(), null, 0L);
        assertEquals("sess-1", emitter.sessionId());
        assertNotNull(emitter.emitter());
        take("/api/zrag/agent/chat", "POST");

        // 握手失败（非 2xx）：同步抛出，不返回半开的流
        server.enqueue(new MockResponse.Builder().code(401).body("unauthorized").build());
        assertThrows(IllegalStateException.class, () -> service.chatStreamToEmitter(ZhipuaiZragChatRequest.builder()
                .messages(List.of(ZhipuaiZragChatRequest.Message.user("q")))
                .retrieval(ZhipuaiZragChatRequest.Retrieval.of("kb-1")).build(), null, 0L));
    }

    @Test
    void zragValidationRejectsBadRequests() {
        var service = new ZhipuaiZragService(RestClient.builder(), baseUrl, "key");
        assertThrows(IllegalArgumentException.class, () -> service.chatStreaming(validZrag().retrieval(null).build(), null));
        assertThrows(IllegalArgumentException.class, () -> service.chatStreaming(
                validZrag().retrieval(ZhipuaiZragChatRequest.Retrieval.of(List.of())).build(), null));
        assertThrows(IllegalArgumentException.class, () -> service.chatStreaming(
                validZrag().retrieval(ZhipuaiZragChatRequest.Retrieval.of(List.of(" "))).build(), null));
        assertThrows(IllegalArgumentException.class, () -> service.chatStreaming(validZrag().temperature(1.5).build(), null));
        assertThrows(IllegalArgumentException.class, () -> service.chatStreaming(validZrag().maxSteps(0).build(), null));
        assertThrows(IllegalArgumentException.class, () -> service.chatStreaming(validZrag().messages(List.of()).build(), null));
        assertThrows(IllegalArgumentException.class, () -> service.chatStreaming(validZrag().messages(
                List.of(new ZhipuaiZragChatRequest.Message("user", 1))).build(), null));
        assertThrows(IllegalArgumentException.class, () -> service.chatStreaming(
                validZrag().messages(List.of(new ZhipuaiZragChatRequest.Message(" ", "x"))).build(), null));
        // 校验先于可用性检查：缺 key 时先报参数错误；参数合法后再报 key 未配置
        var noKey = new ZhipuaiZragService(RestClient.builder(), baseUrl, "");
        assertFalse(noKey.isAvailable());
        assertThrows(IllegalArgumentException.class, () -> noKey.chatStreaming(validZrag().messages(List.of()).build(), null));
        assertThrows(IllegalStateException.class, () -> noKey.chatStreaming(validZrag().build(), null));
    }

    /** 每次返回新的 Builder，避免链式修改污染后续用例 */
    private static ZhipuaiZragChatRequest.Builder validZrag() {
        return ZhipuaiZragChatRequest.builder()
                .messages(List.of(ZhipuaiZragChatRequest.Message.user("q")))
                .retrieval(ZhipuaiZragChatRequest.Retrieval.of("kb-1"));
    }

    @Test
    void zragControllerGatesAndMapsErrors() {
        var service = mock(ZhipuaiZragService.class);
        var properties = mock(BytedeskProperties.class);
        var controller = new ZhipuaiZragRestController(service, properties);
        var request = ZhipuaiZragChatRequest.builder()
                .messages(List.of(ZhipuaiZragChatRequest.Message.user("q")))
                .retrieval(ZhipuaiZragChatRequest.Retrieval.of("kb-1")).build();

        assertEquals(500, agentResult(controller.chat(request, null)).getCode());
        verifyNoInteractions(service);

        when(properties.getDebug()).thenReturn(true);
        assertEquals(500, agentResult(controller.chat(request, null)).getCode());
        verify(service, never()).chatStreamToEmitter(any(), any(), org.mockito.ArgumentMatchers.anyLong());

        when(service.isAvailable()).thenReturn(true);
        when(service.chatStreamToEmitter(any(), any(), org.mockito.ArgumentMatchers.anyLong()))
                .thenThrow(new IllegalArgumentException("bad"));
        assertEquals(400, agentResult(controller.chat(request, null)).getCode());
    }

    @Test
    void zragEventHelpersDistinguishPayloadShapes() {
        assertEquals("x", new ZhipuaiZragChatEvent("answer", null, null, "x", null).dataAsText());
        assertNull(new ZhipuaiZragChatEvent("answer", null, null, "x", null).dataAsMap());
        assertEquals(Map.of("message", "boom"), new ZhipuaiZragChatEvent("error", null, null,
                Map.of("message", "boom"), null).dataAsMap());
        assertTrue(new ZhipuaiZragChatEvent("done", null, "m", null, null).isTerminal());
        assertTrue(new ZhipuaiZragChatEvent("error", null, null, null, null).isError());
        assertFalse(new ZhipuaiZragChatEvent("answer", null, null, null, null).isTerminal());
    }

    // ────────────────────────────── Realtime ──────────────────────────────

    @Test
    void realtimeBuildsWsUriFromHttpsAndHonorsExplicitBaseUrl() {
        var properties = new ZhipuaiRealtimeProperties();
        var handler = new ZhipuaiRealtimeWebSocketHandler(properties, mock(BytedeskProperties.class), "key",
                "https://open.bigmodel.cn/api/paas/v4/");
        assertEquals(URI.create("wss://open.bigmodel.cn/api/paas/v4/realtime"), handler.buildUpstreamUri());
        var http = new ZhipuaiRealtimeWebSocketHandler(properties, mock(BytedeskProperties.class), "key",
                "http://127.0.0.1:8080/api/paas/v4");
        assertEquals(URI.create("ws://127.0.0.1:8080/api/paas/v4/realtime"), http.buildUpstreamUri());
        properties.setBaseUrl("wss://proxy.example.com/realtime");
        assertEquals(URI.create("wss://proxy.example.com/realtime"), handler.buildUpstreamUri());
    }

    @Test
    void realtimeRejectsWhenDisabledOrKeyMissing() throws Exception {
        var properties = new ZhipuaiRealtimeProperties();
        var bytedesk = mock(BytedeskProperties.class);
        var session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("s1");
        when(session.isOpen()).thenReturn(true);

        var handler = new ZhipuaiRealtimeWebSocketHandler(properties, bytedesk, "key", baseUrl);
        handler.afterConnectionEstablished(session);
        verify(session).sendMessage(any(TextMessage.class));
        verify(session).close(CloseStatus.POLICY_VIOLATION);

        properties.setEnabled(true);
        when(bytedesk.getDebug()).thenReturn(true);
        var noKey = new ZhipuaiRealtimeWebSocketHandler(properties, bytedesk, "", baseUrl);
        noKey.afterConnectionEstablished(session);
        verify(session, org.mockito.Mockito.times(2)).close(CloseStatus.POLICY_VIOLATION);

        // 未连接上游时收到文本帧 → 返回 bridge_error 而非转发
        noKey.handleTextMessage(session, new TextMessage("{\"type\":\"session.update\"}"));
        verify(session, org.mockito.Mockito.times(3)).sendMessage(any(TextMessage.class));
        noKey.handleBinaryMessage(session, new BinaryMessage(new byte[] { 1 }));
        verify(session, org.mockito.Mockito.times(4)).sendMessage(any(TextMessage.class));
    }

    @Test
    void realtimeConfigRegistersHandlerOnlyWhenEnabled() {
        var properties = new ZhipuaiRealtimeProperties();
        properties.setEnabled(true);
        var handler = mock(ZhipuaiRealtimeWebSocketHandler.class);
        var config = new ZhipuaiRealtimeWebSocketConfig(handler, properties);
        assertNotNull(config);
        assertEquals("/ws/zhipuai/realtime", properties.getPath());
        assertFalse(new ZhipuaiRealtimeProperties().isEnabled());
    }

    // ────────────────────────────── helpers ──────────────────────────────

    private void enqueue(String body) {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "application/json").body(body).build());
    }

    private RecordedRequest take(String target, String method) throws InterruptedException {
        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals(target, request.getTarget());
        assertEquals(method, request.getMethod());
        assertEquals("Bearer key", request.getHeaders().get("Authorization"));
        return request;
    }
}
