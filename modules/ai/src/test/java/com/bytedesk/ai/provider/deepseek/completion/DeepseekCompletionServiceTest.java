package com.bytedesk.ai.provider.deepseek.completion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import org.springframework.test.json.JsonCompareMode;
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

/**
 * {@link DeepseekCompletionService} 单元测试：覆盖官方约束校验（echo 互斥、logprobs / stop 范围、
 * stream_options 依赖 stream）、同步响应解析，以及 FIM 流式语义：纯 data 帧、以 {@code [DONE]} 终止。
 */
class DeepseekCompletionServiceTest {

    private static final MediaType EVENT_STREAM = MediaType.TEXT_EVENT_STREAM;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekCompletionService service;

    private RestClient restClient;

    @BeforeEach
    void setUp() {
        DeepseekProperties properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        DeepseekRestClientFactory factory = new DeepseekRestClientFactory(builder,
                new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()));
        service = new DeepseekCompletionService(factory,
                new DeepseekCredentialsResolver(properties, org.mockito.Mockito.mock(LlmProviderRestService.class)));
        restClient = factory.create(new DeepseekCredentialsResolver.DeepseekCredentials(
                "https://api.deepseek.com", "sk-test"));
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldRequireModelAndPrompt() {
        assertThrows(IllegalArgumentException.class, () -> DeepseekCompletionService.validate(null));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekCompletionService.validate(DeepseekCompletionRequest.of(" ", "p")));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekCompletionService.validate(DeepseekCompletionRequest.of("m", null)));
        assertDoesNotThrow(() -> DeepseekCompletionService.validate(DeepseekCompletionRequest.of("m", "p")));
        // prompt 允许为空字符串（官方 nullable:false 但未要求非空）
        assertDoesNotThrow(() -> DeepseekCompletionService.validate(DeepseekCompletionRequest.of("m", "")));
    }

    @Test
    void validateShouldEnforceEchoExclusivity() {
        DeepseekCompletionRequest withSuffix = DeepseekCompletionRequest.fim("m", "p", "s");
        withSuffix.setEcho(true);
        assertThrows(IllegalArgumentException.class, () -> DeepseekCompletionService.validate(withSuffix));

        DeepseekCompletionRequest withLogprobs = DeepseekCompletionRequest.of("m", "p");
        withLogprobs.setEcho(true);
        withLogprobs.setLogprobs(5);
        assertThrows(IllegalArgumentException.class, () -> DeepseekCompletionService.validate(withLogprobs));

        DeepseekCompletionRequest echoOnly = DeepseekCompletionRequest.of("m", "p");
        echoOnly.setEcho(true);
        assertDoesNotThrow(() -> DeepseekCompletionService.validate(echoOnly));
    }

    @Test
    void validateShouldEnforceRanges() {
        DeepseekCompletionRequest r = DeepseekCompletionRequest.of("m", "p");
        r.setLogprobs(20);
        r.setMaxTokens(1024);
        r.setTemperature(2.0);
        r.setTopP(1.0);
        assertDoesNotThrow(() -> DeepseekCompletionService.validate(r));

        r.setLogprobs(21);
        assertThrows(IllegalArgumentException.class, () -> DeepseekCompletionService.validate(r));
        r.setLogprobs(0);
        r.setMaxTokens(-1);
        assertThrows(IllegalArgumentException.class, () -> DeepseekCompletionService.validate(r));
        r.setMaxTokens(1);
        r.setTemperature(2.01);
        assertThrows(IllegalArgumentException.class, () -> DeepseekCompletionService.validate(r));
        r.setTemperature(1.0);
        r.setTopP(0.0);
        assertThrows(IllegalArgumentException.class, () -> DeepseekCompletionService.validate(r));
    }

    @Test
    void validateShouldEnforceStopShapeAndStreamOptions() {
        DeepseekCompletionRequest r = DeepseekCompletionRequest.of("m", "p");
        r.setStop("\n\n");
        assertDoesNotThrow(() -> DeepseekCompletionService.validate(r));
        assertEquals(List.of("\n\n"), r.stopList());

        List<String> many = new ArrayList<>();
        for (int i = 0; i < 17; i++) {
            many.add("s" + i);
        }
        r.setStop(many);
        IllegalArgumentException tooMany = assertThrows(IllegalArgumentException.class,
                () -> DeepseekCompletionService.validate(r));
        assertTrue(tooMany.getMessage().contains("at most 16"));

        List<String> withBlank = new ArrayList<>(java.util.Collections.nCopies(16, "ok"));
        withBlank.set(15, " ");
        r.setStop(withBlank);
        // 纯空白是合法停止符（与 "\n\n" 同理），不应被拒绝
        assertDoesNotThrow(() -> DeepseekCompletionService.validate(r));

        List<String> withEmpty = new ArrayList<>(java.util.Collections.nCopies(16, "ok"));
        withEmpty.set(15, "");
        r.setStop(withEmpty);
        IllegalArgumentException blank = assertThrows(IllegalArgumentException.class,
                () -> DeepseekCompletionService.validate(r));
        assertTrue(blank.getMessage().contains("must not be empty"));

        DeepseekCompletionRequest so = DeepseekCompletionRequest.of("m", "p");
        so.setStreamOptions(java.util.Map.of("include_usage", true));
        // 同步请求携带 stream_options 必须被拦截
        assertThrows(IllegalArgumentException.class, () -> DeepseekCompletionService.validate(so));
        so.setStream(true);
        assertDoesNotThrow(() -> DeepseekCompletionService.validate(so));
    }

    // ────────────────────────────── sync ──────────────────────────────

    @Test
    void completeShouldPostToBetaPathAndParseTextCompletion() {
        server.expect(requestTo("https://api.deepseek.com/beta/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(content().json(
                        "{\"model\":\"deepseek-flash\",\"prompt\":\"def add(a, b):\\n    \",\"suffix\":\"\\n    return a + b\"}"))
                .andRespond(withSuccess("""
                        {"id":"60f16544-b4f2-4149-9326-79ccc6610d67",
                         "choices":[{"text":"return a + b","index":0,"logprobs":null,"finish_reason":"stop"}],
                         "created":1793084841,"model":"deepseek-flash",
                         "system_fingerprint":"e72d3c7f66d3d3e1383b00b3884cb4501","object":"text_completion",
                         "usage":{"prompt_tokens":12,"completion_tokens":4,"total_tokens":16,
                                  "prompt_tokens_details":{"cached_tokens":0},
                                  "prompt_cache_hit_tokens":0,"prompt_cache_miss_tokens":12}}
                        """, MediaType.APPLICATION_JSON));

        DeepseekCompletionResponse response = service.complete(
                DeepseekCompletionRequest.fim("deepseek-flash", "def add(a, b):\n    ", "\n    return a + b"), null);

        assertEquals("60f16544-b4f2-4149-9326-79ccc6610d67", response.getId());
        assertEquals(1, response.getChoices().size());
        assertEquals("return a + b", response.getText());
        assertEquals("return a + b", response.getChoices().get(0).getText());
        assertEquals("stop", response.getChoices().get(0).getFinishReason());
        assertNull(response.getChoices().get(0).getLogprobs());
        assertEquals("text_completion", response.getObject());
        assertEquals(1793084841L, response.getCreated());
        assertEquals(12L, response.getUsage().getPromptTokens());
        assertEquals(0L, response.getUsage().getPromptCacheHitTokens());
        assertEquals(12L, response.getUsage().getPromptCacheMissTokens());
        server.verify();
    }

    @Test
    void completeShouldOmitNullFieldsAndParseLogprobs() {
        server.expect(requestTo("https://api.deepseek.com/beta/completions"))
                .andExpect(content().json("{\"model\":\"m\",\"prompt\":\"p\",\"logprobs\":5}", JsonCompareMode.STRICT))
                .andRespond(withSuccess("""
                        {"id":"x","choices":[{"text":"a","index":0,"finish_reason":"length",
                          "logprobs":{"tokens":["a","b"],"token_logprobs":[-0.1,-0.2],"text_offset":[0,1],
                                      "top_logprobs":[{"a":-0.1},{"b":-0.2}]}}],
                         "created":1,"model":"m","object":"text_completion"}
                        """, MediaType.APPLICATION_JSON));

        DeepseekCompletionRequest request = DeepseekCompletionRequest.of("m", "p");
        request.setLogprobs(5);
        DeepseekCompletionResponse response = service.complete(request, null);

        DeepseekCompletionResponse.Logprobs lp = response.getChoices().get(0).getLogprobs();
        assertEquals(List.of("a", "b"), lp.getTokens());
        assertEquals(-0.1, lp.getTokenLogprobs().get(0));
        assertEquals(List.of(0, 1), lp.getTextOffset());
        assertEquals("length", response.getChoices().get(0).getFinishReason());
        assertNull(response.getUsage());
        server.verify();
    }

    @Test
    void completeShouldPropagateUpstreamError() {
        server.expect(requestTo("https://api.deepseek.com/beta/completions"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Model not found\",\"type\":\"invalid_request_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.NOT_FOUND));

        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> service.complete(DeepseekCompletionRequest.of("nope", "p"), null));

        assertEquals(404, e.getStatus());
        assertEquals("Model not found", e.getMessage());
    }

    // ────────────────────────────── streaming ──────────────────────────────

    @Test
    void isDoneShouldMatchOnlyTheLiteralDoneMarker() {
        assertTrue(DeepseekCompletionService.isDone(new SseEvent(null, "[DONE]")));
        assertTrue(DeepseekCompletionService.isDone(new SseEvent(null, " [DONE] ")));
        assertFalse(DeepseekCompletionService.isDone(new SseEvent(null, "{\"text\":\"[DONE]\"}")));
        assertFalse(DeepseekCompletionService.isDone(new SseEvent(null, null)));
    }

    @Test
    void streamShouldForwardDataFramesAndStopAtDone() throws Exception {
        String sse = """
                data: {"id":"79323126","choices":[{"text":"","index":0,"logprobs":null,"finish_reason":null}],"created":1793084906,"model":"deepseek-flash","object":"text_completion"}

                data: {"id":"79323126","choices":[{"text":"return","index":0,"logprobs":null,"finish_reason":null}],"created":1793084906,"model":"deepseek-flash","object":"text_completion"}

                data: {"id":"79323126","choices":[{"text":" a","index":0,"logprobs":null,"finish_reason":null}],"created":1793084906,"model":"deepseek-flash","object":"text_completion"}

                data: {"id":"79323126","choices":[{"text":"","index":0,"logprobs":null,"finish_reason":"stop"}],"created":1793084906,"model":"deepseek-flash","object":"text_completion","usage":{"prompt_tokens":12,"completion_tokens":4,"total_tokens":16}}

                data: [DONE]

                data: {"never":"sent"}
                """;
        server.expect(requestTo("https://api.deepseek.com/beta/completions"))
                .andExpect(content().json("{\"model\":\"deepseek-flash\",\"prompt\":\"p\",\"stream\":true}"))
                .andRespond(withSuccess(sse.getBytes(StandardCharsets.UTF_8), EVENT_STREAM));

        List<SseEvent> events = new CopyOnWriteArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        DeepseekSseForwarder.EventStream stream = DeepseekSseForwarder.open(restClient,
                DeepseekCompletionService.COMPLETIONS_PATH, "{\"model\":\"deepseek-flash\",\"prompt\":\"p\",\"stream\":true}",
                null, DeepseekCompletionService::isDone, events::add, errors::add);

        assertTrue(stream.awaitConnected(2, TimeUnit.SECONDS));
        stream.await();

        // 4 个内容块 + [DONE] 本身被透传；[DONE] 之后的事件忽略
        assertEquals(5, events.size());
        assertNull(events.get(0).getName(), "FIM stream has no event: names");
        assertTrue(events.get(3).getData().contains("\"usage\""), "last content chunk carries usage");
        assertEquals("[DONE]", events.get(4).getData());
        assertTrue(stream.isTerminal());
        assertTrue(stream.isClosed());
        assertTrue(errors.isEmpty(), "normal [DONE] termination must not error: " + errors);
    }

    @Test
    void streamShouldReportIncompleteWhenClosedBeforeDone() throws Exception {
        String sse = """
                data: {"id":"x","choices":[{"text":"partial","index":0}],"object":"text_completion"}
                """;
        server.expect(requestTo("https://api.deepseek.com/beta/completions"))
                .andRespond(withSuccess(sse.getBytes(StandardCharsets.UTF_8), EVENT_STREAM));

        List<SseEvent> events = new ArrayList<>();
        List<Throwable> errors = new CopyOnWriteArrayList<>();
        DeepseekSseForwarder.EventStream stream = DeepseekSseForwarder.open(restClient,
                DeepseekCompletionService.COMPLETIONS_PATH, "{\"model\":\"m\",\"prompt\":\"p\",\"stream\":true}",
                null, DeepseekCompletionService::isDone, events::add, errors::add);

        assertTrue(stream.awaitConnected(2, TimeUnit.SECONDS));
        stream.await();

        assertEquals(1, events.size());
        assertEquals(1, errors.size(), "premature close must surface as error");
        assertTrue(errors.get(0).getMessage().contains("before terminal"));
    }
}
