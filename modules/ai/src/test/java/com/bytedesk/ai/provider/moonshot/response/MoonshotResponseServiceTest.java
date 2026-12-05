package com.bytedesk.ai.provider.moonshot.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.moonshot.MoonshotUrlUtils;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

class MoonshotResponseServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private String baseUrl;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        baseUrl = server.url("/").toString();
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    // ────────────────────────────── url utils ──────────────────────────────

    @Test
    void normalizeBaseUrlShouldAppendV1AndTrailingSlash() {
        assertEquals("https://api.moonshot.cn/v1/", MoonshotUrlUtils.normalizeBaseUrl(null));
        assertEquals("https://api.moonshot.cn/v1/", MoonshotUrlUtils.normalizeBaseUrl("  "));
        assertEquals("https://api.moonshot.cn/v1/", MoonshotUrlUtils.normalizeBaseUrl("https://api.moonshot.cn"));
        assertEquals("https://api.moonshot.cn/v1/", MoonshotUrlUtils.normalizeBaseUrl("https://api.moonshot.cn/v1"));
        assertEquals("https://api.moonshot.cn/v1/", MoonshotUrlUtils.normalizeBaseUrl("https://api.moonshot.cn/v1/"));
        assertEquals("https://proxy.example.com/v1/", MoonshotUrlUtils.normalizeBaseUrl("https://proxy.example.com//"));
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldAcceptTextInputAndInputItems() {
        MoonshotResponseCreateRequest text = new MoonshotResponseCreateRequest();
        text.setInputText("hello");
        MoonshotResponseService.validate(text);

        MoonshotResponseCreateRequest items = new MoonshotResponseCreateRequest();
        items.setInputItems(List.of(
                MoonshotResponseCreateRequest.userMessage("北京今天天气怎么样？"),
                MoonshotResponseCreateRequest.functionCall("call_1", "get_weather", "{\"city\":\"北京\"}"),
                MoonshotResponseCreateRequest.functionCallOutput("call_1", "晴")));
        MoonshotResponseService.validate(items);

        // 省略 type 时按 message 处理
        MoonshotResponseCreateRequest implicit = new MoonshotResponseCreateRequest();
        implicit.setInputItems(List.of(Map.of("role", "user", "content", "hi")));
        MoonshotResponseService.validate(implicit);
    }

    @Test
    void validateShouldRejectBlankModelOrInputAndUnknownTypes() {
        MoonshotResponseCreateRequest blankModel = new MoonshotResponseCreateRequest();
        blankModel.setModel(" ");
        blankModel.setInputText("hello");
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(blankModel));

        MoonshotResponseCreateRequest nullInput = new MoonshotResponseCreateRequest();
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(nullInput));

        MoonshotResponseCreateRequest blankInput = new MoonshotResponseCreateRequest();
        blankInput.setInputText("  ");
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(blankInput));

        MoonshotResponseCreateRequest emptyItems = new MoonshotResponseCreateRequest();
        emptyItems.setInputItems(List.of());
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(emptyItems));

        MoonshotResponseCreateRequest unknownItem = new MoonshotResponseCreateRequest();
        unknownItem.setInputItems(List.of(Map.of("type", "unknown", "text", "x")));
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(unknownItem));

        MoonshotResponseCreateRequest unknownTool = new MoonshotResponseCreateRequest();
        unknownTool.setInputText("hello");
        unknownTool.setTools(List.of(Map.of("type", "no_such_tool")));
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(unknownTool));
    }

    @Test
    void validateShouldRejectSecondWebSearchAndBadEnums() {
        MoonshotResponseCreateRequest twoWebSearch = new MoonshotResponseCreateRequest();
        twoWebSearch.setInputText("hello");
        twoWebSearch.setTools(List.of(
                MoonshotResponseCreateRequest.webSearchTool(), MoonshotResponseCreateRequest.webSearchTool()));
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(twoWebSearch));

        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setInputText("hello");

        request.setMaxOutputTokens(MoonshotResponseCreateRequest.MAX_OUTPUT_TOKENS_LIMIT + 1);
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(request));
        request.setMaxOutputTokens(null);

        request.setToolChoice("required");
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(request));
        request.setToolChoice(null);

        request.setInclude(List.of("web_search_call.unknown"));
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(request));
        request.setInclude(null);

        request.setReasoning(MoonshotResponseCreateRequest.reasoning("medium"));
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(request));
        request.setReasoning(null);

        request.setText(MoonshotResponseCreateRequest.textFormat("out", null, null));
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(request));
        request.setText(null);

        request.setPromptCacheOptions(new MoonshotResponseCreateRequest.PromptCacheOptions());
        request.getPromptCacheOptions().setTtl("10m");
        assertThrows(IllegalArgumentException.class, () -> MoonshotResponseService.validate(request));
    }

    @Test
    void createShouldRequireApiKey() {
        MoonshotResponseService service = newService("https://api.moonshot.cn/v1", "  ");
        assertFalse(service.isAvailable());
        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setInputText("hello");
        assertThrows(IllegalStateException.class, () -> service.create(request));
    }

    // ────────────────────────────── http ──────────────────────────────

    @Test
    void createShouldForceStreamFalseAndParseResponse() throws Exception {
        enqueue("""
                {"id":"resp_1","object":"response","created_at":1764585600,"completed_at":1764585601,
                 "model":"kimi-k3.1-pro","status":"completed","store":false,"previous_response_id":null,
                 "output":[{"type":"reasoning","id":"rs_1","summary":[{"type":"summary_text","text":"thinking"}]},
                           {"type":"message","role":"assistant","status":"completed","id":"msg_1",
                            "content":[{"type":"output_text","text":"你好"},{"type":"output_text","text":"，世界"}]}],
                 "usage":{"input_tokens":12,"input_tokens_details":{"cached_tokens":4,"cache_write_tokens":2},
                          "output_tokens":34,"output_tokens_details":{"reasoning_tokens":10},"total_tokens":46}}
                """);
        MoonshotResponseService service = newService(baseUrl, "sk-test");
        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setInputText("hello");
        request.setStream(Boolean.TRUE);
        MoonshotResponse response = service.create(request);

        assertEquals("resp_1", response.getId());
        assertTrue(response.isCompleted());
        assertEquals("你好\n，世界", response.getOutputText());
        assertEquals("thinking", response.getReasoningText());
        assertEquals(12, response.getUsage().getInputTokens());
        assertEquals(4, response.getUsage().getInputTokensDetails().getCachedTokens());
        assertEquals(2, response.getUsage().getInputTokensDetails().getCacheWriteTokens());
        assertEquals(46, response.getUsage().getTotalTokens());

        RecordedRequest recorded = take("/v1/responses", "POST");
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertFalse(body.get("stream").asBoolean());
        assertEquals("Bearer sk-test", recorded.getHeaders().get("Authorization"));
    }

    @Test
    void createStreamShouldParseEventsUntilTerminal() throws Exception {
        enqueueSse("""
                event: response.created
                data: {"type":"response.created","sequence_number":0,"response":{"id":"resp_2","status":"in_progress"}}

                event: response.output_text.delta
                data: {"type":"response.output_text.delta","sequence_number":3,"output_index":1,"content_index":0,"item_id":"msg_1","delta":"你"}

                : hb

                event: response.output_text.delta
                data: {"type":"response.output_text.delta","sequence_number":4,"output_index":1,"content_index":0,"item_id":"msg_1","delta":"好"}

                event: response.completed
                data: {"type":"response.completed","sequence_number":9,"response":{"id":"resp_2","status":"completed","output":[{"type":"message","content":[{"type":"output_text","text":"你好"}]}]}}
                """);
        MoonshotResponseService service = newService(baseUrl, "sk-test");
        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setInputText("hi");

        StringBuilder text = new StringBuilder();
        MoonshotResponse[] terminal = new MoonshotResponse[1];
        MoonshotResponseService.EventStream stream = service.createStream(request, event -> {
            if (event.isOutputTextDelta()) {
                text.append(event.getDelta());
            }
            if (event.isTerminal()) {
                terminal[0] = event.getResponse();
            }
        }, null);
        assertTrue(stream.awaitConnected(5, TimeUnit.SECONDS));
        stream.await();

        assertEquals("你好", text.toString());
        assertEquals("resp_2", terminal[0].getId());
        assertEquals("你好", terminal[0].getOutputText());

        RecordedRequest recorded = take("/v1/responses", "POST");
        assertTrue(MAPPER.readTree(recorded.getBody().utf8()).get("stream").asBoolean());
        assertEquals("text/event-stream", recorded.getHeaders().get("Accept"));
    }

    @Test
    void createStreamingShouldAggregateTerminalResponse() throws Exception {
        enqueueSse("""
                data: {"type":"response.incomplete","sequence_number":2,"response":{"id":"resp_3","status":"incomplete","incomplete_details":{"reason":"max_output_tokens"}}}
                """);
        MoonshotResponseService service = newService(baseUrl, "sk-test");
        MoonshotResponse response = service.createStreaming(new MoonshotResponseCreateRequest().setInputText("hi"));
        assertTrue(response.isIncomplete());
        assertEquals("max_output_tokens", response.getIncompleteDetails().getReason());
        take("/v1/responses", "POST");
    }

    // ────────────────────────────── serialization ──────────────────────────────

    @Test
    void requestShouldSerializeSnakeCaseAndOmitNulls() throws Exception {
        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setInputText("hello");
        request.setInstructions("be brief");
        request.setMaxOutputTokens(1024);
        request.setPromptCacheKey("cache-1");
        request.setTools(List.of(MoonshotResponseCreateRequest.webSearchTool(List.of("moonshot.cn"))));
        request.setInclude(List.of(MoonshotResponseCreateRequest.INCLUDE_WEB_SEARCH_ACTION_SOURCES));
        request.setReasoning(MoonshotResponseCreateRequest.reasoning(MoonshotResponseCreateRequest.REASONING_EFFORT_HIGH));
        request.setPromptCacheOptions(MoonshotResponseCreateRequest.promptCacheOptions(MoonshotResponseCreateRequest.PROMPT_CACHE_TTL_1H));

        JsonNode node = MAPPER.readTree(MAPPER.writeValueAsString(request));

        assertEquals("kimi-k3.1-pro", node.get("model").asText());
        assertEquals("hello", node.get("input").asText());
        assertEquals("be brief", node.get("instructions").asText());
        assertEquals(1024, node.get("max_output_tokens").asInt());
        assertEquals("cache-1", node.get("prompt_cache_key").asText());
        assertEquals(false, node.get("stream").asBoolean());
        assertEquals("web_search", node.get("tools").get(0).get("type").asText());
        assertEquals("moonshot.cn", node.get("tools").get(0).at("/filters/allowed_domains/0").asText());
        assertEquals("web_search_call.action.sources", node.get("include").get(0).asText());
        assertEquals("high", node.get("reasoning").get("effort").asText());
        assertEquals("implicit", node.get("prompt_cache_options").get("mode").asText());
        assertEquals("1h", node.get("prompt_cache_options").get("ttl").asText());
        assertFalse(node.has("tool_choice"));
        assertFalse(node.has("text"));
        assertFalse(node.has("safety_identifier"));
    }

    @Test
    void functionToolShouldSerializeFlatSchema() throws Exception {
        Map<String, Object> tool = MoonshotResponseCreateRequest.functionTool("get_weather", "获取天气",
                Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string"))), true);
        JsonNode node = MAPPER.readTree(MAPPER.writeValueAsString(tool));
        assertEquals("function", node.get("type").asText());
        assertEquals("get_weather", node.get("name").asText());
        assertEquals("object", node.get("parameters").get("type").asText());
        assertTrue(node.get("strict").asBoolean());
    }

    // ────────────────────────────── deserialization ──────────────────────────────

    @Test
    void responseShouldParseFunctionCallsAndWebSearchSources() throws Exception {
        MoonshotResponse response = MAPPER.readValue("""
                {"id":"resp_1","object":"response","status":"completed",
                 "output":[
                   {"type":"web_search_call","id":"ws_1","status":"completed",
                    "action":{"type":"search","query":"北京 天气","sources":[{"type":"url","url":"https://e.com","title":"t"}]}},
                   {"type":"function_call","id":"fc_1","call_id":"call_1","name":"get_weather","arguments":"{\\"city\\":\\"北京\\"}"},
                   {"type":"custom_tool_call","id":"ctc_1","call_id":"call_2","name":"apply_patch","input":"*** Begin Patch"},
                   {"type":"message","role":"assistant","content":{"type":"output_text","text":"single"}}
                 ]}
                """, MoonshotResponse.class);
        assertEquals(1, response.getFunctionCalls().size());
        assertEquals("call_1", response.getFunctionCalls().get(0).getCallId());
        assertEquals(1, response.getCustomToolCalls().size());
        assertEquals("apply_patch", response.getCustomToolCalls().get(0).getName());
        assertEquals(1, response.getWebSearchCalls().size());
        assertEquals("北京 天气", response.getWebSearchCalls().get(0).getAction().getQuery());
        assertEquals("https://e.com", response.getWebSearchCalls().get(0).getAction().getSources().get(0).getUrl());
        assertEquals("single", response.getOutputText());
    }

    @Test
    void responseShouldParseFailedWithErrorAndIgnoreUnknownFields() throws Exception {
        MoonshotResponse failed = MAPPER.readValue("""
                {"id":"resp_3","object":"response","status":"failed",
                 "error":{"code":"invalid_request","message":"blocked"},"some_future_field":1}
                """, MoonshotResponse.class);
        assertTrue(failed.isFailed());
        assertEquals("invalid_request", failed.getError().getCode());
        assertEquals("", failed.getOutputText());
        assertTrue(failed.getFunctionCalls().isEmpty());
    }

    @Test
    void streamEventShouldParseDeltasAndTerminal() throws Exception {
        MoonshotResponseStreamEvent delta = MAPPER.readValue("""
                {"type":"response.output_text.delta","sequence_number":7,"output_index":1,"content_index":0,"item_id":"msg_1","delta":"你好"}
                """, MoonshotResponseStreamEvent.class);
        assertTrue(delta.isOutputTextDelta());
        assertTrue(delta.isDelta());
        assertFalse(delta.isTerminal());
        assertEquals("你好", delta.getDelta());
        assertEquals(7L, delta.getSequenceNumber());

        MoonshotResponseStreamEvent reasoning = MAPPER.readValue(
                "{\"type\":\"response.reasoning_summary_text.delta\",\"delta\":\"think\"}", MoonshotResponseStreamEvent.class);
        assertTrue(reasoning.isReasoningSummaryTextDelta());

        MoonshotResponseStreamEvent error = MAPPER.readValue(
                "{\"type\":\"error\",\"error\":{\"message\":\"slow down\"}}", MoonshotResponseStreamEvent.class);
        assertTrue(error.isTerminal());
        assertEquals("slow down", error.getError().get("message"));
    }

    // ────────────────────────────── controller ──────────────────────────────

    @Test
    void controllerShouldRejectWhenDebugDisabled() {
        MoonshotResponseService service = mock(MoonshotResponseService.class);
        BytedeskProperties properties = mock(BytedeskProperties.class);
        MoonshotResponseRestController controller = new MoonshotResponseRestController(service, properties);

        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setInputText("hello");

        @SuppressWarnings("unchecked")
        ResponseEntity<JsonResult<Object>> response = (ResponseEntity<JsonResult<Object>>) controller.create(request);
        assertEquals(500, response.getBody().getCode());
        verifyNoInteractions(service);
    }

    @Test
    void controllerShouldReturnBadRequestForInvalidRequest() {
        MoonshotResponseService service = mock(MoonshotResponseService.class);
        BytedeskProperties properties = mock(BytedeskProperties.class);
        when(properties.getDebug()).thenReturn(true);
        when(service.isAvailable()).thenReturn(true);
        MoonshotResponseRestController controller = new MoonshotResponseRestController(service, properties);

        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setInputText("hello");
        request.setToolChoice("required");
        when(service.create(request)).thenThrow(new IllegalArgumentException("tool_choice must be one of [auto]"));

        @SuppressWarnings("unchecked")
        ResponseEntity<JsonResult<Object>> response = (ResponseEntity<JsonResult<Object>>) controller.create(request);
        assertEquals(400, response.getBody().getCode());
    }

    private static MoonshotResponseService newService(String baseUrl, String apiKey) {
        return new MoonshotResponseService(
                RestClient.builder(),
                new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()),
                baseUrl, apiKey);
    }

    private void enqueue(String body) {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "application/json").body(body).build());
    }

    private void enqueueSse(String body) {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", MediaType.TEXT_EVENT_STREAM_VALUE)
                .body(body).build());
    }

    private RecordedRequest take(String target, String method) throws InterruptedException {
        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertTrue(request != null, "expected a request to " + target);
        assertEquals(target, request.getTarget());
        assertEquals(method, request.getMethod());
        return request;
    }
}
