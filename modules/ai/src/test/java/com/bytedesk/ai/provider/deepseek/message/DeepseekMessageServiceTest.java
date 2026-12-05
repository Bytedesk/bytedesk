package com.bytedesk.ai.provider.deepseek.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
 * {@link DeepseekMessageService} 单元测试：覆盖 model/messages 校验、anthropic-* 请求头透传、
 * Anthropic 错误体解析，以及 Messages 流特有的语义：{@code ping} 事件透传、{@code message_stop} 终止、
 * <b>无名 error 帧</b>以错误结束而非静默完成、提前关闭视为不完整。
 */
class DeepseekMessageServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final MediaType EVENT_STREAM = MediaType.TEXT_EVENT_STREAM;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekMessageService service;

    private RestClient restClient;

    @BeforeEach
    void setUp() {
        DeepseekProperties properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        DeepseekRestClientFactory factory = new DeepseekRestClientFactory(builder,
                new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()));
        service = new DeepseekMessageService(factory,
                new DeepseekCredentialsResolver(properties, org.mockito.Mockito.mock(LlmProviderRestService.class)));
        restClient = factory.create(new DeepseekCredentialsResolver.DeepseekCredentials(
                "https://api.deepseek.com", "sk-test"));
    }

    private static ObjectNode json(String raw) throws Exception {
        return (ObjectNode) MAPPER.readTree(raw);
    }

    private static DeepseekSseForwarder.TerminalPredicate terminal() {
        return DeepseekSseForwarder.TerminalPredicate.named(DeepseekMessageService.TERMINAL_EVENTS,
                event -> event.isUnnamedError());
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldRequireModelAndNonEmptyMessages() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekMessageService.validate(new DeepseekMessageRequest(json("{\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]}"))));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekMessageService.validate(new DeepseekMessageRequest(json("{\"model\":\"m\",\"messages\":[]}"))));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekMessageService.validate(new DeepseekMessageRequest(json("{\"model\":\"m\"}"))));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekMessageService.validate(new DeepseekMessageRequest(json("{\"model\":\"m\",\"messages\":\"x\"}"))));
        DeepseekMessageService.validate(DeepseekMessageRequest.ofUserText("deepseek-flash", "hi"));
    }

    @Test
    void ofUserTextShouldBuildAnthropicShape() throws Exception {
        DeepseekMessageRequest request = DeepseekMessageRequest.ofUserText("deepseek-flash", "Hello!");
        assertEquals("deepseek-flash", request.getModel());
        assertEquals("user", request.getBody().get("messages").get(0).get("role").asText());
        assertEquals("Hello!", request.getBody().get("messages").get(0).get("content").asText());
        assertFalse(request.isStream());
        request.setStream(true);
        assertTrue(request.isStream());
    }

    // ────────────────────────────── headers ──────────────────────────────

    @Test
    void anthropicHeadersShouldOnlyIncludeProvidedValues() {
        assertTrue(DeepseekMessageService.anthropicHeaders(null, null).isEmpty());
        assertEquals("2023-06-01", DeepseekMessageService.anthropicHeaders("2023-06-01", null).get("anthropic-version"));
        assertEquals("files-api-2025-04-14",
                DeepseekMessageService.anthropicHeaders(null, "files-api-2025-04-14").get("anthropic-beta"));
        assertTrue(DeepseekMessageService.anthropicHeaders(" ", " ").isEmpty());
    }

    // ────────────────────────────── sync ──────────────────────────────

    @Test
    void createShouldPostToAnthropicPathWithHeadersAndReturnJsonTree() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/anthropic/v1/messages"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(header("anthropic-version", "2023-06-01"))
                .andExpect(header("anthropic-beta", "files-api-2025-04-14"))
                .andExpect(content().json(
                        "{\"model\":\"deepseek-flash\",\"max_tokens\":1024,\"messages\":[{\"role\":\"user\",\"content\":\"Hello!\"}]}"))
                .andRespond(withSuccess("""
                        {"id":"msg_1","type":"message","role":"assistant","content":[{"type":"text","text":"Hello!"}],
                         "stop_reason":"end_turn","usage":{"input_tokens":12,"output_tokens":3}}
                        """, MediaType.APPLICATION_JSON));

        ObjectNode body = json("""
                {"model":"deepseek-flash","max_tokens":1024,"messages":[{"role":"user","content":"Hello!"}]}
                """);
        var response = service.create(new DeepseekMessageRequest(body), "2023-06-01", "files-api-2025-04-14", null);

        assertEquals("msg_1", response.get("id").asText());
        assertEquals("Hello!", response.get("content").get(0).get("text").asText());
        assertEquals(12, response.get("usage").get("input_tokens").asInt());
        server.verify();
    }

    @Test
    void createShouldNotSendAnthropicHeadersWhenAbsent() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/anthropic/v1/messages"))
                .andExpect(request -> {
                    assertNotNull(request.getHeaders());
                    assertFalse(request.getHeaders().containsHeader("anthropic-version"));
                    assertFalse(request.getHeaders().containsHeader("anthropic-beta"));
                })
                .andRespond(withSuccess("{\"id\":\"m\"}", MediaType.APPLICATION_JSON));

        service.create(DeepseekMessageRequest.ofUserText("deepseek-flash", "hi"), null, null, null);
        server.verify();
    }

    @Test
    void createShouldParseAnthropicErrorBody() {
        server.expect(requestTo("https://api.deepseek.com/anthropic/v1/messages"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"messages: at least one message is required\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.BAD_REQUEST));

        // 上游错误体为 Anthropic 格式 {type:"error", error:{...}}，与 OpenAI 的 {error:{...}} 同形，工厂可直接解析
        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> service.create(DeepseekMessageRequest.ofUserText("deepseek-flash", "hi"), null, null, null));

        assertEquals(400, e.getStatus());
        assertEquals("messages: at least one message is required", e.getMessage());
        assertEquals("invalid_request_error", e.getType());
    }

    // ────────────────────────────── streaming ──────────────────────────────

    @Test
    void streamShouldForwardEventsIncludingPingAndStopAtMessageStop() throws Exception {
        String sse = """
                event: message_start
                data: {"type":"message_start","message":{"id":"msg_1","usage":{"input_tokens":12}}}

                event: content_block_start
                data: {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}

                : keep-alive

                event: ping
                data: {"type":"ping"}

                event: content_block_delta
                data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hello!"}}

                event: message_delta
                data: {"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":3}}

                event: message_stop
                data: {"type":"message_stop"}

                event: never
                data: {"type":"never"}
                """;
        server.expect(requestTo("https://api.deepseek.com/anthropic/v1/messages"))
                .andExpect(header("anthropic-version", "2023-06-01"))
                .andRespond(withSuccess(sse.getBytes(StandardCharsets.UTF_8), EVENT_STREAM));

        List<SseEvent> events = new CopyOnWriteArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        List<Throwable> terminalErrors = new CopyOnWriteArrayList<>();
        DeepseekSseForwarder.EventStream stream = DeepseekSseForwarder.open(restClient,
                DeepseekMessageService.MESSAGES_PATH, "{\"model\":\"m\",\"messages\":[],\"stream\":true}",
                DeepseekMessageService.anthropicHeaders("2023-06-01", null), terminal(),
                events::add, errors::add, null, terminalErrors::add);

        assertTrue(stream.awaitConnected(2, TimeUnit.SECONDS));
        stream.await();

        assertEquals(6, events.size(), "keep-alive dropped, ping forwarded, events after message_stop ignored");
        assertEquals("message_start", events.get(0).getName());
        assertEquals("ping", events.get(2).getName());
        assertEquals("message_delta", events.get(4).getName());
        assertEquals("message_stop", events.get(5).getName());
        assertTrue(stream.isTerminal());
        assertTrue(stream.isClosed());
        assertTrue(errors.isEmpty(), "normal termination must not error: " + errors);
        assertTrue(terminalErrors.isEmpty(), "message_stop is a normal terminal");
    }

    @Test
    void streamShouldEndWithErrorOnUnnamedErrorFrame() throws Exception {
        String sse = """
                event: message_start
                data: {"type":"message_start","message":{"id":"msg_1"}}

                data: {"error":{"message":"Wait for the first response chunk timed out"}}

                """;
        server.expect(requestTo("https://api.deepseek.com/anthropic/v1/messages"))
                .andRespond(withSuccess(sse.getBytes(StandardCharsets.UTF_8), EVENT_STREAM));

        List<SseEvent> events = new ArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        List<Throwable> terminalErrors = new CopyOnWriteArrayList<>();
        DeepseekSseForwarder.EventStream stream = DeepseekSseForwarder.open(restClient,
                DeepseekMessageService.MESSAGES_PATH, "{\"model\":\"m\",\"stream\":true}", null, terminal(),
                events::add, errors::add, null, terminalErrors::add);

        assertTrue(stream.awaitConnected(2, TimeUnit.SECONDS));
        stream.await();

        // 错误帧先被透传给客户端（保留原始 data），再以错误结束
        assertEquals(2, events.size());
        assertEquals("message_start", events.get(0).getName());
        assertEquals(null, events.get(1).getName(), "error frame has no event name");
        assertTrue(events.get(1).isUnnamedError());
        assertEquals(1, terminalErrors.size(), "unnamed error frame must terminate with an error");
        DeepseekApiException e = (DeepseekApiException) terminalErrors.get(0);
        assertEquals(500, e.getStatus());
        assertEquals("Wait for the first response chunk timed out", e.getMessage());
        assertTrue(stream.isTerminal());
        assertTrue(errors.isEmpty(), "error frame is routed to onTerminalError, not onError");
    }

    @Test
    void streamShouldReportIncompleteWhenClosedBeforeMessageStop() throws Exception {
        String sse = """
                event: message_start
                data: {"type":"message_start"}

                event: content_block_delta
                data: {"type":"content_block_delta","delta":{"text":"Hel"}}
                """;
        server.expect(requestTo("https://api.deepseek.com/anthropic/v1/messages"))
                .andRespond(withSuccess(sse.getBytes(StandardCharsets.UTF_8), EVENT_STREAM));

        List<SseEvent> events = new ArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        DeepseekSseForwarder.EventStream stream = DeepseekSseForwarder.open(restClient,
                DeepseekMessageService.MESSAGES_PATH, "{\"model\":\"m\",\"stream\":true}", null, terminal(),
                events::add, errors::add);

        assertTrue(stream.awaitConnected(2, TimeUnit.SECONDS));
        stream.await();

        assertEquals(2, events.size());
        assertEquals(1, errors.size(), "premature close must surface as error");
        assertTrue(errors.get(0).getMessage().contains("before terminal"));
    }

    @Test
    void extractErrorMessageShouldHandleShapes() {
        assertEquals("boom", DeepseekSseForwarder.extractErrorMessage("{\"error\":{\"message\":\"boom\"}}"));
        assertEquals("{\"error\":{}}", DeepseekSseForwarder.extractErrorMessage("{\"error\":{}}"));
        assertEquals("not json", DeepseekSseForwarder.extractErrorMessage("not json"));
        assertTrue(DeepseekSseForwarder.extractErrorMessage(null).contains("error frame"));
    }
}
