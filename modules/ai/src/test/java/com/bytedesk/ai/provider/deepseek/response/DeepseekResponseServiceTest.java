package com.bytedesk.ai.provider.deepseek.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekProperties;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.provider.deepseek.DeepseekSseForwarder;
import com.bytedesk.ai.provider.deepseek.DeepseekSseForwarder.SseEvent;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@link DeepseekResponseService} + {@link DeepseekSseForwarder} 单元测试：
 * 覆盖 model 校验、请求体透传（stream 强制为 true）、同步响应解析，以及 SSE 透传的关键语义：
 * 保留 {@code event:} 名、丢弃保活注释、读到终止事件关闭上游、上游提前关闭视为不完整。
 */
class DeepseekResponseServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final MediaType EVENT_STREAM = MediaType.TEXT_EVENT_STREAM;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekResponseService service;

    private RestClient restClient;

    @BeforeEach
    void setUp() {
        DeepseekProperties properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        DeepseekRestClientFactory factory = new DeepseekRestClientFactory(builder,
                new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()));
        service = new DeepseekResponseService(factory,
                new DeepseekCredentialsResolver(properties, org.mockito.Mockito.mock(LlmProviderRestService.class)));
        restClient = factory.create(new DeepseekCredentialsResolver.DeepseekCredentials(
                "https://api.deepseek.com", "sk-test"));
    }

    private static ObjectNode body(String json) throws Exception {
        return (ObjectNode) MAPPER.readTree(json);
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldRequireModel() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekResponseService.validate(new DeepseekResponseCreateRequest(body("{\"input\":\"hi\"}"))));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekResponseService.validate(new DeepseekResponseCreateRequest(body("{\"model\":\" \"}"))));
        assertThrows(IllegalArgumentException.class, () -> DeepseekResponseService.validate(null));
        DeepseekResponseService.validate(DeepseekResponseCreateRequest.ofText("deepseek-flash", "hi"));
    }

    @Test
    void streamFlagShouldBeReadAndForced() throws Exception {
        DeepseekResponseCreateRequest plain = new DeepseekResponseCreateRequest(body("{\"model\":\"m\"}"));
        assertFalse(plain.isStream());
        plain.setStream(true);
        assertTrue(plain.isStream());
        assertEquals("m", plain.getModel());
        assertNull(DeepseekResponseCreateRequest.ofText(null, "x").getModel());
    }

    // ────────────────────────────── sync ──────────────────────────────

    @Test
    void createShouldPassBodyThroughAndReturnJsonTree() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/responses"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(content().json(
                        "{\"model\":\"deepseek-flash\",\"input\":\"hi\",\"reasoning\":{\"effort\":\"high\"},\"max_output_tokens\":64}"))
                .andRespond(withSuccess("""
                        {"id":"resp-1","object":"response","status":"completed","output":[],"usage":{"total_tokens":3}}
                        """, MediaType.APPLICATION_JSON));

        ObjectNode json = body("""
                {"model":"deepseek-flash","input":"hi","reasoning":{"effort":"high"},"max_output_tokens":64}
                """);
        var response = service.create(new DeepseekResponseCreateRequest(json), null);

        assertEquals("resp-1", response.get("id").asText());
        assertEquals("completed", response.get("status").asText());
        assertEquals(3, response.get("usage").get("total_tokens").asInt());
        server.verify();
    }

    @Test
    void createShouldPropagateUpstreamError() {
        server.expect(requestTo("https://api.deepseek.com/responses"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"input exceeds context window\",\"type\":\"invalid_request_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.BAD_REQUEST));

        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> service.create(DeepseekResponseCreateRequest.ofText("deepseek-flash", "hi"), null));

        assertEquals(400, e.getStatus());
        assertEquals("input exceeds context window", e.getMessage());
    }

    // ────────────────────────────── streaming ──────────────────────────────

    @Test
    void streamShouldForceStreamTrueAndForwardEventsWithNames() throws Exception {
        String sse = """
                event: response.created
                data: {"type":"response.created","sequence_number":0}

                : keep-alive

                event: response.output_text.delta
                data: {"type":"response.output_text.delta","delta":"Hel","sequence_number":4}

                event: response.output_text.delta
                data: {"type":"response.output_text.delta","delta":"lo","sequence_number":5}

                event: response.completed
                data: {"type":"response.completed","sequence_number":17,"response":{"id":"r1"}}

                event: response.should.not.arrive
                data: {"type":"response.should.not.arrive"}
                """;
        server.expect(requestTo("https://api.deepseek.com/responses"))
                .andExpect(content().json("{\"model\":\"deepseek-flash\",\"input\":\"hi\",\"stream\":true}"))
                .andRespond(withSuccess(sse.getBytes(StandardCharsets.UTF_8), EVENT_STREAM));

        List<SseEvent> events = new CopyOnWriteArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        DeepseekSseForwarder.EventStream stream = DeepseekSseForwarder.open(
                restClient, "/responses",
                        "{\"model\":\"deepseek-flash\",\"input\":\"hi\",\"stream\":true}", null,
                        DeepseekSseForwarder.TerminalPredicate.named(DeepseekResponseService.TERMINAL_EVENTS),
                events::add, errors::add);

        assertTrue(stream.awaitConnected(2, TimeUnit.SECONDS), "upstream should connect");
        stream.await();

        assertEquals(4, events.size(), "keep-alive comment must be dropped, events after terminal ignored");
        assertEquals("response.created", events.get(0).getName());
        assertEquals("response.output_text.delta", events.get(1).getName());
        assertTrue(events.get(1).getData().contains("\"delta\":\"Hel\""));
        assertEquals("response.completed", events.get(3).getName());
        assertTrue(stream.isTerminal());
        assertTrue(stream.isClosed(), "upstream must be closed after terminal event");
        assertTrue(errors.isEmpty(), "no error on normal termination: " + errors);
        server.verify();
    }

    @Test
    void streamShouldReportIncompleteWhenUpstreamClosesBeforeTerminal() throws Exception {
        String sse = """
                event: response.created
                data: {"type":"response.created","sequence_number":0}

                event: response.output_text.delta
                data: {"type":"response.output_text.delta","delta":"Hel"}
                """;
        server.expect(requestTo("https://api.deepseek.com/responses"))
                .andRespond(withSuccess(sse.getBytes(StandardCharsets.UTF_8), EVENT_STREAM));

        List<SseEvent> events = new ArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        DeepseekSseForwarder.EventStream stream = DeepseekSseForwarder.open(
                restClient, "/responses", "{\"model\":\"m\",\"stream\":true}", null,
                DeepseekSseForwarder.TerminalPredicate.named(DeepseekResponseService.TERMINAL_EVENTS),
                events::add, errors::add);

        assertTrue(stream.awaitConnected(2, TimeUnit.SECONDS));
        stream.await();

        assertEquals(2, events.size());
        assertEquals(1, errors.size(), "premature close must surface as error");
        assertTrue(errors.get(0).getMessage().contains("before terminal"));
        assertFalse(stream.isTerminal());
    }

    @Test
    void streamShouldSurfaceNon2xxAsApiExceptionBeforeAnyEvent() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/responses"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Insufficient Balance\",\"type\":\"quota_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.PAYMENT_REQUIRED));

        List<SseEvent> events = new ArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        DeepseekSseForwarder.EventStream stream = DeepseekSseForwarder.open(
                restClient, "/responses", "{\"model\":\"m\",\"stream\":true}", null,
                DeepseekSseForwarder.TerminalPredicate.named(DeepseekResponseService.TERMINAL_EVENTS),
                events::add, errors::add);

        stream.await();

        assertTrue(events.isEmpty());
        assertEquals(1, errors.size());
        DeepseekApiException e = (DeepseekApiException) errors.get(0);
        assertEquals(402, e.getStatus());
        assertEquals("Insufficient Balance", e.getMessage());
    }

    @Test
    void unnamedErrorFrameShouldBeDetected() {
        assertTrue(new SseEvent(null, "{\"error\":{\"message\":\"wait for generation timed out\"}}").isUnnamedError());
        assertFalse(new SseEvent("message_stop", "{\"type\":\"message_stop\"}").isUnnamedError());
        assertFalse(new SseEvent("error", "{\"error\":{\"message\":\"x\"}}").isUnnamedError());
        assertFalse(new SseEvent(null, "not json").isUnnamedError());
        assertFalse(new SseEvent(null, null).isUnnamedError());
    }

    @Test
    void terminalPredicateShouldFallBackToDataTypeWhenEventNameMissing() {
        var predicate = DeepseekSseForwarder.TerminalPredicate.named(DeepseekResponseService.TERMINAL_EVENTS);
        assertTrue(predicate.isTerminal(new SseEvent(null, "{\"type\":\"response.completed\"}")));
        assertTrue(predicate.isTerminal(new SseEvent("response.failed", "{\"type\":\"irrelevant\"}")));
        assertFalse(predicate.isTerminal(new SseEvent("ping", "{}")));
        assertNotNull(predicate);
    }

    @Test
    void createStreamToEmitterShouldReturnEmitter() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/responses"))
                .andExpect(content().json("{\"model\":\"deepseek-flash\",\"input\":\"hi\",\"stream\":true}"))
                .andRespond(withSuccess(("event: response.completed\n"
                        + "data: {\"type\":\"response.completed\"}\n\n").getBytes(StandardCharsets.UTF_8), EVENT_STREAM));

        org.springframework.web.servlet.mvc.method.annotation.SseEmitter emitter =
                service.createStreamToEmitter(DeepseekResponseCreateRequest.ofText("deepseek-flash", "hi"), null, 0L);

        assertNotNull(emitter);
        // 裸 SseEmitter 未经 MVC initialize()，complete() 不会触发 onCompletion 回调；
        // 终止事件后关闭上游、完成 emitter 的语义已由上面的 open() 测试覆盖，这里只验证请求体与返回类型。
        // 等待虚拟线程把请求真正发出后再校验，避免 verify 早于请求。
        long deadline = System.currentTimeMillis() + 2_000;
        while (System.currentTimeMillis() < deadline) {
            try {
                server.verify();
                return;
            } catch (AssertionError pending) {
                Thread.sleep(20);
            }
        }
        server.verify();
    }
}
