package com.bytedesk.ai.provider.aliyun.openai.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.bytedesk.core.enums.LevelEnum;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiResponseUrlUtils;

/**
 * {@link AliyunOpenaiResponseService} 单元测试：通过 OkHttp MockWebServer 验证真实 RestClient
 * 发出的请求（路径 / 鉴权头 / 查询参数 / 请求体）以及 provider 感知的凭据解析。
 */
class AliyunOpenaiResponseServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String RETRIEVE_JSON = """
            {"id":"resp_1","object":"response","status":"completed","model":"qwen3.8-flash",
             "created_at":1778676418,"completed_at":1778676420,"store":true,
             "output":[{"id":"msg_1","type":"message","role":"assistant","status":"completed",
               "content":[{"type":"output_text","text":"你好！","annotations":[]}]}],
             "usage":{"input_tokens":45,"output_tokens":63,"total_tokens":108,
               "output_tokens_details":{"reasoning_tokens":0}}}
            """;

    private MockWebServer server;

    private LlmProviderRestService llmProviderRestService;

    private AliyunOpenaiResponseService service;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        llmProviderRestService = mock(LlmProviderRestService.class);
        service = newService(server.url("/").toString(), "sk-global");
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    // ────────────────────────────── baseUrl 规范化 ──────────────────────────────

    @Test
    void normalizeBaseUrlShouldKeepCompatibleModeAndTrimTrailingSlash() {
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1",
                AliyunOpenaiResponseUrlUtils.normalizeBaseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1/"));
        assertEquals("https://ws.cn-beijing.maas.aliyuncs.com/compatible-mode/v1",
                AliyunOpenaiResponseUrlUtils.normalizeBaseUrl("https://ws.cn-beijing.maas.aliyuncs.com/compatible-mode/v1"));
        assertEquals("https://proxy.example.com/v1",
                AliyunOpenaiResponseUrlUtils.normalizeBaseUrl("https://proxy.example.com/v1/"));
    }

    @Test
    void normalizeBaseUrlShouldAppendCompatibleModeToBareHostAndNativeApi() {
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1",
                AliyunOpenaiResponseUrlUtils.normalizeBaseUrl("https://dashscope.aliyuncs.com"));
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1",
                AliyunOpenaiResponseUrlUtils.normalizeBaseUrl("https://dashscope.aliyuncs.com/api/v1"));
    }

    @Test
    void normalizeBaseUrlShouldRewriteLegacyAndFullEndpointUrls() {
        // 已停止维护的旧版路径
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1",
                AliyunOpenaiResponseUrlUtils.normalizeBaseUrl(
                        "https://dashscope.aliyuncs.com/api/v2/apps/protocols/compatible-mode/v1"));
        // 用户直接复制了完整端点
        assertEquals("https://ws.cn-beijing.maas.aliyuncs.com/compatible-mode/v1",
                AliyunOpenaiResponseUrlUtils.normalizeBaseUrl(
                        "https://ws.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/responses"));
    }

    @Test
    void normalizeBaseUrlShouldReturnNullForBlank() {
        assertNull(AliyunOpenaiResponseUrlUtils.normalizeBaseUrl(null));
        assertNull(AliyunOpenaiResponseUrlUtils.normalizeBaseUrl("  "));
        assertNull(AliyunOpenaiResponseUrlUtils.normalizeBaseUrl("/"));
    }

    // ────────────────────────────── 校验 ──────────────────────────────

    @Test
    void validateShouldAcceptTextInput() {
        AliyunOpenaiResponseService.validate(textRequest("hello"));
    }

    @Test
    void validateShouldAcceptInputItems() {
        AliyunOpenaiResponseCreateRequest request = new AliyunOpenaiResponseCreateRequest();
        request.setInputItems(List.of(
                AliyunOpenaiResponseCreateRequest.userMessage("北京今天天气怎么样？"),
                AliyunOpenaiResponseCreateRequest.functionCall("get_weather", "call_1", "{\"city\":\"北京\"}"),
                AliyunOpenaiResponseCreateRequest.functionCallOutput("call_1", "{\"weather\":\"晴\"}")));
        AliyunOpenaiResponseService.validate(request);
    }

    @Test
    void validateShouldRejectBlankModelOrInput() {
        AliyunOpenaiResponseCreateRequest blankModel = new AliyunOpenaiResponseCreateRequest();
        blankModel.setModel(" ");
        blankModel.setInputText("hello");
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(blankModel));

        AliyunOpenaiResponseCreateRequest nullInput = new AliyunOpenaiResponseCreateRequest();
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(nullInput));

        AliyunOpenaiResponseCreateRequest blankInput = new AliyunOpenaiResponseCreateRequest();
        blankInput.setInputText("  ");
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(blankInput));

        AliyunOpenaiResponseCreateRequest emptyItems = new AliyunOpenaiResponseCreateRequest();
        emptyItems.setInputItems(List.of());
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(emptyItems));
    }

    @Test
    void validateShouldRejectUnknownInputItemTypeAndToolType() {
        AliyunOpenaiResponseCreateRequest badInput = new AliyunOpenaiResponseCreateRequest();
        badInput.setInputItems(List.of(Map.of("type", "unknown", "text", "x")));
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(badInput));

        AliyunOpenaiResponseCreateRequest badTool = textRequest("hello");
        badTool.setTools(List.of(Map.of("type", "not_a_tool")));
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(badTool));
    }

    @Test
    void validateShouldRejectOutOfRangeNumbers() {
        AliyunOpenaiResponseCreateRequest request = textRequest("hello");

        // temperature 取值范围 [0, 2)，开区间
        request.setTemperature(2.0);
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(request));
        request.setTemperature(1.9);
        AliyunOpenaiResponseService.validate(request);
        request.setTemperature(null);

        // top_p 取值范围 (0, 1.0]
        request.setTopP(0.0);
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(request));
        request.setTopP(1.0);
        AliyunOpenaiResponseService.validate(request);
        request.setTopP(null);

        request.setMaxOutputTokens(15);
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(request));
        request.setMaxOutputTokens(16);
        AliyunOpenaiResponseService.validate(request);
    }

    @Test
    void validateShouldAcceptObjectToolChoiceAndRejectUnknownString() {
        AliyunOpenaiResponseCreateRequest objectChoice = textRequest("hello");
        objectChoice.setToolChoice(Map.of("type", "allowed_tools", "mode", "auto",
                "tools", List.of(Map.of("type", "function", "name", "get_weather"))));
        AliyunOpenaiResponseService.validate(objectChoice);

        AliyunOpenaiResponseCreateRequest badChoice = textRequest("hello");
        badChoice.setToolChoice("sometimes");
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(badChoice));
    }

    @Test
    void validateShouldRejectPreviousResponseIdWithConversation() {
        AliyunOpenaiResponseCreateRequest request = textRequest("hello");
        request.setPreviousResponseId("resp_prev");
        request.setConversation("conv_1");
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(request));

        request.setConversation(null);
        AliyunOpenaiResponseService.validate(request);
    }

    @Test
    void validateShouldRejectUnknownReasoningEffortAndTextFormat() {
        AliyunOpenaiResponseCreateRequest request = textRequest("hello");
        request.setReasoning(AliyunOpenaiResponseCreateRequest.reasoning("ultra"));
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(request));

        request.setReasoning(AliyunOpenaiResponseCreateRequest.reasoning("xhigh"));
        request.setText(AliyunOpenaiResponseCreateRequest.textFormat("yaml"));
        assertThrows(IllegalArgumentException.class, () -> AliyunOpenaiResponseService.validate(request));

        request.setText(AliyunOpenaiResponseCreateRequest.textFormat("json_schema"));
        AliyunOpenaiResponseService.validate(request);
    }

    // ────────────────────────────── 创建 ──────────────────────────────

    @Test
    void createShouldPostToResponsesWithBearerAndForceStreamFalse() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(RETRIEVE_JSON)
                .build());

        AliyunOpenaiResponseCreateRequest request = textRequest("你好");
        request.setStream(true);
        AliyunOpenaiResponse response = service.create(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("POST", recorded.getMethod());
        assertEquals("/compatible-mode/v1/responses", pathOf(recorded));
        assertEquals("Bearer sk-global", recorded.getHeaders().get(HttpHeaders.AUTHORIZATION));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertFalse(body.get("stream").asBoolean(), "同步入口必须强制 stream=false");
        assertTrue(body.get("store").asBoolean(), "百炼 store 默认 true");
        assertEquals("你好", body.get("input").asText());

        assertEquals("resp_1", response.getId());
        assertEquals("你好！", response.getOutputText());
        assertEquals(108, response.getUsage().getTotalTokens());
        assertTrue(response.isCompleted());
    }

    @Test
    void createShouldUseProviderApiKeyAndBaseUrlOverGlobal() throws Exception {
        LlmProviderEntity provider = new LlmProviderEntity();
        provider.setUid("aliyun_ws_1");
        provider.setLevel(LevelEnum.ORGANIZATION.name());
        provider.setApiKey("sk-provider");
        provider.setBaseUrl(server.url("/").toString());
        when(llmProviderRestService.findByUid("aliyun_ws_1")).thenReturn(Optional.of(provider));

        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(RETRIEVE_JSON)
                .build());

        AliyunOpenaiResponseCreateRequest request = textRequest("hi");
        request.setProviderUid("aliyun_ws_1");
        service.create(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("Bearer sk-provider", recorded.getHeaders().get(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void createShouldAddSessionCacheHeaderWhenEnabled() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(RETRIEVE_JSON)
                .build());

        AliyunOpenaiResponseCreateRequest request = textRequest("hi");
        request.setSessionCache(true);
        service.create(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("enable", recorded.getHeaders().get("x-dashscope-session-cache"));
    }

    @Test
    void createShouldFailFastWhenApiKeyMissing() {
        AliyunOpenaiResponseService noKey = newService(server.url("/").toString(), "");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> noKey.create(textRequest("hi")));
        assertTrue(error.getMessage().contains("apiKey is not configured"));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void organizationProviderWithoutKeyShouldNotFallbackToGlobal() {
        LlmProviderEntity provider = new LlmProviderEntity();
        provider.setUid("org_no_key");
        provider.setLevel(LevelEnum.ORGANIZATION.name());
        provider.setApiKey(null);
        when(llmProviderRestService.findByUid("org_no_key")).thenReturn(Optional.of(provider));

        AliyunOpenaiResponseCreateRequest request = textRequest("hi");
        request.setProviderUid("org_no_key");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.create(request));
        assertTrue(error.getMessage().contains("org_no_key"));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void platformProviderWithoutKeyShouldFallbackToGlobal() throws Exception {
        LlmProviderEntity provider = new LlmProviderEntity();
        provider.setUid("platform_no_key");
        provider.setLevel(LevelEnum.PLATFORM.name());
        provider.setApiKey("sk-xxx");
        provider.setBaseUrl(server.url("/").toString());
        when(llmProviderRestService.findByUid("platform_no_key")).thenReturn(Optional.of(provider));

        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(RETRIEVE_JSON)
                .build());

        AliyunOpenaiResponseCreateRequest request = textRequest("hi");
        request.setProviderUid("platform_no_key");
        service.create(request);

        assertEquals("Bearer sk-global", server.takeRequest().getHeaders().get(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void unknownProviderUidShouldFallbackToGlobalConfig() throws Exception {
        when(llmProviderRestService.findByUid(anyString())).thenReturn(Optional.empty());
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(RETRIEVE_JSON)
                .build());

        AliyunOpenaiResponseCreateRequest request = textRequest("hi");
        request.setProviderUid("missing");
        service.create(request);

        assertEquals("Bearer sk-global", server.takeRequest().getHeaders().get(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void isAvailableShouldReflectGlobalAndProviderCredentials() {
        assertTrue(service.isAvailable());
        assertFalse(newService(server.url("/").toString(), "").isAvailable());

        // 组织级 provider 缺 Key 时不得回退全局 Key
        LlmProviderEntity orgWithoutKey = new LlmProviderEntity();
        orgWithoutKey.setUid("org_without_key");
        orgWithoutKey.setLevel(LevelEnum.ORGANIZATION.name());
        orgWithoutKey.setApiKey(null);
        when(llmProviderRestService.findByUid("org_without_key")).thenReturn(Optional.of(orgWithoutKey));
        assertFalse(service.isAvailable("org_without_key"), "组织级 provider 缺 Key 时应判定不可用");

        LlmProviderEntity org = new LlmProviderEntity();
        org.setUid("org_1");
        org.setLevel(LevelEnum.ORGANIZATION.name());
        org.setApiKey("sk-org");
        when(llmProviderRestService.findByUid("org_1")).thenReturn(Optional.of(org));
        assertTrue(service.isAvailable("org_1"));
    }

    @Test
    void resolveEndpointShouldRespectProviderBaseUrl() {
        assertEquals(server.url("/compatible-mode/v1").toString(), service.resolveEndpoint(null));
        LlmProviderEntity provider = new LlmProviderEntity();
        provider.setUid("p");
        provider.setBaseUrl(server.url("/").toString());
        when(llmProviderRestService.findByUid("p")).thenReturn(Optional.of(provider));
        assertEquals(server.url("/compatible-mode/v1").toString(), service.resolveEndpoint("p"));
    }

    // ────────────────────────────── 检索 / 列表 / 删除 ──────────────────────────────

    @Test
    void retrieveShouldGetResponsesById() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(RETRIEVE_JSON)
                .build());

        AliyunOpenaiResponse response = service.retrieve("resp_1", null);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("GET", recorded.getMethod());
        assertEquals("/compatible-mode/v1/responses/resp_1", pathOf(recorded));
        assertEquals("Bearer sk-global", recorded.getHeaders().get(HttpHeaders.AUTHORIZATION));
        assertEquals("resp_1", response.getId());
        assertEquals(Long.valueOf(1778676420), response.getCompletedAt());
    }

    @Test
    void listInputItemsShouldPassQueryParamsAndParsePage() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body("""
                        {"id":"resp_1","model":"qwen3.8-max","created_at":1778674066000,
                         "data":[{"id":"msg_1","role":"user","type":"message","status":"completed",
                           "content":[{"type":"input_text","text":"你好"}]}],
                         "first_id":"msg_1","last_id":"msg_1","has_more":false}
                        """)
                .build());

        AliyunOpenaiResponseInputItemList page = service.listInputItems("resp_1", null, "asc", 50, "msg_0");

        RecordedRequest recorded = server.takeRequest();
        assertEquals("GET", recorded.getMethod());
        assertEquals("/compatible-mode/v1/responses/resp_1/input_items?order=asc&limit=50&after=msg_0",
                pathOf(recorded));
        assertEquals(1, page.getData().size());
        assertEquals("msg_1", page.getFirstId());
        assertEquals("qwen3.8-max", page.getModel());
        assertEquals(Long.valueOf(1778674066000L), page.getCreatedAt(), "input_items 的 created_at 为毫秒");
        assertFalse(page.hasMoreItems());
    }

    @Test
    void listInputItemsShouldOmitBlankParams() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body("{\"data\":[],\"has_more\":false}")
                .build());

        service.listInputItems("resp_1", null, null, null, "");

        assertEquals("/compatible-mode/v1/responses/resp_1/input_items", pathOf(server.takeRequest()));
    }

    @Test
    void listInputItemsShouldRejectInvalidOrderAndLimitBeforeHttpCall() {
        assertThrows(IllegalArgumentException.class,
                () -> service.listInputItems("resp_1", null, "sideways", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.listInputItems("resp_1", null, null, 101, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.listInputItems("resp_1", null, null, 0, null));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void deleteShouldDeleteResponsesById() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body("{\"deleted\":true,\"id\":\"resp_1\"}")
                .build());

        AliyunOpenaiResponseDeleted deleted = service.delete("resp_1", null);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("DELETE", recorded.getMethod());
        assertEquals("/compatible-mode/v1/responses/resp_1", pathOf(recorded));
        assertEquals("Bearer sk-global", recorded.getHeaders().get(HttpHeaders.AUTHORIZATION));
        assertTrue(deleted.isDeleted());
    }

    @Test
    void blankResponseIdShouldBeRejectedBeforeHttpCall() {
        assertThrows(IllegalArgumentException.class, () -> service.retrieve(" ", null));
        assertThrows(IllegalArgumentException.class, () -> service.listInputItems("", null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.delete(null, null));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void upstreamErrorShouldSurfaceAsException() {
        server.enqueue(new MockResponse.Builder()
                .code(404)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body("{\"error\":{\"message\":\"Response with id 'resp_x' not found.\",\"type\":\"InvalidParameter\"}}")
                .build());

        assertThrows(RuntimeException.class, () -> service.retrieve("resp_x", null));
    }

    // ────────────────────────────── 流式 ──────────────────────────────

    @Test
    void createStreamingShouldForceStreamTrueAndAggregateTerminalResponse() throws Exception {
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                String sse = """
                        event: response.created
                        data: {"type":"response.created","sequence_number":0,"response":{"id":"resp_9","status":"in_progress"}}

                        data: {"type":"response.output_text.delta","sequence_number":1,"delta":"你"}

                        data: {"type":"response.output_text.delta","sequence_number":2,"delta":"好"}

                        data: {"type":"response.completed","sequence_number":3,"response":%s}

                        """.formatted(RETRIEVE_JSON.replace("\n", " "));
                return new MockResponse.Builder()
                        .code(200)
                        .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_EVENT_STREAM_VALUE)
                        .body(sse)
                        .build();
            }
        });

        AliyunOpenaiResponseCreateRequest request = textRequest("你好");
        request.setStream(false);
        AliyunOpenaiResponse response = service.createStreaming(request);

        RecordedRequest recorded = server.takeRequest();
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertTrue(body.get("stream").asBoolean(), "流式入口必须强制 stream=true");
        assertEquals(MediaType.TEXT_EVENT_STREAM_VALUE,
                recorded.getHeaders().get(HttpHeaders.ACCEPT));

        assertNotNull(response);
        assertEquals("resp_1", response.getId(), "以终止事件携带的 response 为准");
        assertEquals("你好！", response.getOutputText());
    }

    @Test
    void createStreamShouldCallBackDeltasAndStopAtTerminalEvent() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_EVENT_STREAM_VALUE)
                .body("""
                        data: {"type":"response.output_text.delta","sequence_number":1,"delta":"A"}

                        data: {"type":"response.output_text.delta","sequence_number":2,"delta":"B"}

                        data: {"type":"response.failed","sequence_number":3,"response":{"id":"resp_f","status":"failed"}}

                        data: {"type":"response.output_text.delta","sequence_number":4,"delta":"NEVER"}
                        """)
                .build());

        List<AliyunOpenaiResponseStreamEvent> events = new java.util.concurrent.CopyOnWriteArrayList<>();
        AliyunOpenaiResponseService.EventStream stream = service.createStream(textRequest("x"), events::add, null);
        stream.await();

        assertEquals(3, events.size(), "读到终止事件后应停止，不再处理后续事件");
        assertTrue(events.get(0).isDelta());
        assertEquals("A", events.get(0).getDelta());
        assertTrue(events.get(2).isTerminal());
        assertEquals("resp_f", events.get(2).getResponse().getId());
        assertTrue(stream.isClosed());
    }

    @Test
    void createStreamToEmitterShouldCloseUpstreamOnClientDisconnect() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_EVENT_STREAM_VALUE)
                .body("data: {\"type\":\"response.output_text.delta\",\"sequence_number\":1,\"delta\":\"A\"}\n\n")
                .build());

        var emitter = service.createStreamToEmitter(textRequest("x"), 0L);
        assertNotNull(emitter);
        emitter.complete();

        // 等待上游处理完已排队的响应
        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(recorded);
        assertEquals("/compatible-mode/v1/responses", pathOf(recorded));
    }

    @Test
    void createStreamErrorEventShouldFailCreateStreaming() {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_EVENT_STREAM_VALUE)
                .body("data: {\"type\":\"error\",\"sequence_number\":1,\"error\":{\"message\":\"boom\"}}\n\n")
                .build());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.createStreaming(textRequest("x")));
        assertTrue(error.getMessage().contains("Response stream error"));
    }

    // ────────────────────────────── helpers ──────────────────────────────

    private AliyunOpenaiResponseService newService(String globalBaseUrl, String globalApiKey) {
        return new AliyunOpenaiResponseService(
                RestClient.builder(),
                new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()),
                new FixedProvider<>(llmProviderRestService),
                globalApiKey,
                globalBaseUrl);
    }

    private static AliyunOpenaiResponseCreateRequest textRequest(String input) {
        AliyunOpenaiResponseCreateRequest request = new AliyunOpenaiResponseCreateRequest();
        request.setInputText(input);
        return request;
    }

    /** mockwebserver3 5.x 的 {@link RecordedRequest} 仅暴露 {@code HttpUrl}，拼接回 path?query 形式以便断言。 */
    private static String pathOf(RecordedRequest recorded) {
        okhttp3.HttpUrl url = recorded.getUrl();
        String query = url.encodedQuery();
        return query == null ? url.encodedPath() : url.encodedPath() + "?" + query;
    }

    /** 最小 ObjectProvider 实现：固定返回给定实例。 */
    private record FixedProvider<T>(T instance) implements ObjectProvider<T> {
        @Override
        public T getObject(Object... args) {
            return instance;
        }

        @Override
        public T getObject() {
            return instance;
        }

        @Override
        public T getIfAvailable() {
            return instance;
        }

        @Override
        public T getIfUnique() {
            return instance;
        }
    }
}
