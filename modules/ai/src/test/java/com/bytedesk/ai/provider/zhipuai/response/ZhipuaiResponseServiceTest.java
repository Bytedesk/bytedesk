package com.bytedesk.ai.provider.zhipuai.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class ZhipuaiResponseServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // ────────────────────────────── base-url ──────────────────────────────

    @Test
    void normalizeBaseUrlShouldDefaultToApiV1() {
        assertEquals("https://open.bigmodel.cn/api/v1/", ZhipuaiResponseUrlUtils.normalizeBaseUrl(null));
        assertEquals("https://open.bigmodel.cn/api/v1/", ZhipuaiResponseUrlUtils.normalizeBaseUrl("  "));
        assertEquals("https://open.bigmodel.cn/api/v1/", ZhipuaiResponseUrlUtils.normalizeBaseUrl("/"));
    }

    @Test
    void normalizeBaseUrlShouldAppendV1AndTrailingSlash() {
        assertEquals("https://open.bigmodel.cn/api/v1/", ZhipuaiResponseUrlUtils.normalizeBaseUrl("https://open.bigmodel.cn/api"));
        assertEquals("https://open.bigmodel.cn/api/v1/", ZhipuaiResponseUrlUtils.normalizeBaseUrl("https://open.bigmodel.cn/api/v1"));
        assertEquals("https://open.bigmodel.cn/api/v1/", ZhipuaiResponseUrlUtils.normalizeBaseUrl("https://open.bigmodel.cn/api/v1/"));
        assertEquals("https://proxy.example.com/api/v1/", ZhipuaiResponseUrlUtils.normalizeBaseUrl("https://proxy.example.com/api/v1//"));
    }

    @Test
    void normalizeBaseUrlShouldRewriteMistakenPaasV4BaseUrl() {
        assertEquals("https://open.bigmodel.cn/api/v1/",
                ZhipuaiResponseUrlUtils.normalizeBaseUrl("https://open.bigmodel.cn/api/paas/v4"));
        assertEquals("https://open.bigmodel.cn/api/v1/",
                ZhipuaiResponseUrlUtils.normalizeBaseUrl("https://open.bigmodel.cn/api/paas/v4/"));
        assertEquals("https://open.bigmodel.cn/api/v1/",
                ZhipuaiResponseUrlUtils.normalizeBaseUrl("https://open.bigmodel.cn/api/paas"));
        assertEquals("https://proxy.example.com/api/v1/",
                ZhipuaiResponseUrlUtils.normalizeBaseUrl("https://proxy.example.com/api/paas/v4/"));
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldAcceptTextInput() {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputText("hello");
        ZhipuaiResponseService.validate(request);
    }

    @Test
    void validateShouldAcceptInputItems() {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputItems(List.of(
                ZhipuaiResponseCreateRequest.userMessage("北京今天天气怎么样？"),
                ZhipuaiResponseCreateRequest.functionCall("get_weather", "call_1", "{\"city\":\"北京\"}"),
                ZhipuaiResponseCreateRequest.functionCallOutput("call_1", "{\"weather\":\"晴\"}")));
        ZhipuaiResponseService.validate(request);
    }

    @Test
    void validateShouldRejectBlankModelOrInput() {
        ZhipuaiResponseCreateRequest blankModel = new ZhipuaiResponseCreateRequest();
        blankModel.setModel(" ");
        blankModel.setInputText("hello");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(blankModel));

        ZhipuaiResponseCreateRequest nullInput = new ZhipuaiResponseCreateRequest();
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(nullInput));

        ZhipuaiResponseCreateRequest blankInput = new ZhipuaiResponseCreateRequest();
        blankInput.setInputText("  ");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(blankInput));

        ZhipuaiResponseCreateRequest emptyItems = new ZhipuaiResponseCreateRequest();
        emptyItems.setInputItems(List.of());
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(emptyItems));
    }

    @Test
    void validateShouldRejectUnknownInputItemType() {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputItems(List.of(Map.of("type", "unknown", "text", "x")));
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
    }

    @Test
    void validateShouldRejectTemperatureAndTopPTogether() {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputText("hello");
        request.setTemperature(0.5);
        request.setTopP(0.9);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));

        request.setTopP(null);
        ZhipuaiResponseService.validate(request);
    }

    @Test
    void validateShouldRejectOutOfRangeNumbers() {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputText("hello");

        request.setTemperature(1.5);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
        request.setTemperature(null);

        request.setTopP(0.001);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
        request.setTopP(null);

        request.setMaxOutputTokens(ZhipuaiResponseCreateRequest.MAX_OUTPUT_TOKENS_LIMIT + 1);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
        request.setMaxOutputTokens(0);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
    }

    @Test
    void validateShouldRejectInvalidEnums() {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputText("hello");

        request.setToolChoice("required");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
        request.setToolChoice(null);

        request.setTools(List.of(Map.of("type", "no_such_tool", "name", "x")));
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
        request.setTools(null);

        request.setReasoning(ZhipuaiResponseCreateRequest.reasoning("ultra"));
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
        request.setReasoning(null);

        request.setText(ZhipuaiResponseCreateRequest.textFormat("xml"));
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
        request.setText(null);

        request.setPreviousResponseId("resp_xxx");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiResponseService.validate(request));
        request.setStore(true);
        ZhipuaiResponseService.validate(request);
    }

    @Test
    void listInputItemsShouldValidateResponseIdOrderAndLimit() {
        ZhipuaiResponseService service = newService("https://open.bigmodel.cn/api/v1");
        assertTrue(service.isAvailable());

        assertThrows(IllegalArgumentException.class, () -> service.listInputItems(" ", "asc", 20, null));
        assertThrows(IllegalArgumentException.class, () -> service.listInputItems("resp_1", "ASC", 20, null));
        assertThrows(IllegalArgumentException.class, () -> service.listInputItems("resp_1", "asc", 0, null));
        assertThrows(IllegalArgumentException.class, () -> service.listInputItems("resp_1", "asc", 101, null));
        assertThrows(IllegalArgumentException.class, () -> service.retrieve(""));
        assertThrows(IllegalArgumentException.class, () -> service.delete(null));
    }

    @Test
    void createShouldRequireApiKey() {
        ZhipuaiResponseService service = newService("https://open.bigmodel.cn/api/v1", "  ");
        assertFalse(service.isAvailable());
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputText("hello");
        assertThrows(IllegalStateException.class, () -> service.create(request));
    }

    private static ZhipuaiResponseService newService(String baseUrl) {
        return newService(baseUrl, "sk-test");
    }

    private static ZhipuaiResponseService newService(String baseUrl, String apiKey) {
        org.springframework.web.client.RestClient.Builder builder = org.springframework.web.client.RestClient.builder();
        com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer customizer =
                new com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer(
                        new org.springframework.mock.env.MockEnvironment());
        return new ZhipuaiResponseService(builder, customizer, baseUrl, apiKey);
    }

    // ────────────────────────────── serialization ──────────────────────────────

    @Test
    void requestShouldSerializeSnakeCaseAndOmitNulls() throws Exception {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputText("hello");
        request.setInstructions("be brief");
        request.setMaxOutputTokens(1024);
        request.setTopP(0.9);
        request.setPreviousResponseId("resp_prev");
        request.setStore(true);
        request.setTools(List.of(ZhipuaiResponseCreateRequest.webSearchTool()));
        request.setReasoning(ZhipuaiResponseCreateRequest.reasoning(ZhipuaiResponseCreateRequest.REASONING_EFFORT_HIGH));

        JsonNode node = MAPPER.readTree(MAPPER.writeValueAsString(request));

        assertEquals("glm-5.3", node.get("model").asText());
        assertEquals("hello", node.get("input").asText());
        assertEquals("be brief", node.get("instructions").asText());
        assertEquals(1024, node.get("max_output_tokens").asInt());
        assertEquals(0.9, node.get("top_p").asDouble(), 1e-9);
        assertEquals("resp_prev", node.get("previous_response_id").asText());
        assertTrue(node.get("store").asBoolean());
        assertEquals(false, node.get("stream").asBoolean());
        assertEquals("web_search", node.get("tools").get(0).get("type").asText());
        assertEquals("high", node.get("reasoning").get("effort").asText());
        assertFalse(node.has("temperature"));
        assertFalse(node.has("tool_choice"));
        assertFalse(node.has("stop"));
        assertFalse(node.has("prompt_cache_key"));
        assertFalse(node.has("text"));
    }

    @Test
    void requestShouldSerializeInputItemsArrayWithOrderedKeys() throws Exception {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputItems(List.of(ZhipuaiResponseCreateRequest.message("user", List.of(
                ZhipuaiResponseCreateRequest.inputText("描述这张图片"),
                ZhipuaiResponseCreateRequest.inputImage("https://example.com/a.png")))));

        JsonNode input = MAPPER.readTree(MAPPER.writeValueAsString(request)).get("input");
        assertTrue(input.isArray());
        JsonNode message = input.get(0);
        assertEquals("message", message.get("type").asText());
        assertEquals("user", message.get("role").asText());
        assertEquals("input_text", message.get("content").get(0).get("type").asText());
        assertEquals("input_image", message.get("content").get(1).get("type").asText());
        assertEquals("https://example.com/a.png", message.get("content").get(1).get("image_url").asText());
    }

    @Test
    void inputFileShouldOmitAbsentSource() throws Exception {
        JsonNode node = MAPPER.readTree(MAPPER.writeValueAsString(ZhipuaiResponseCreateRequest.inputFile(null, "https://e.com/f.pdf")));
        assertEquals("input_file", node.get("type").asText());
        assertEquals("https://e.com/f.pdf", node.get("file_url").asText());
        assertFalse(node.has("file_data"));
    }

    // ────────────────────────────── deserialization ──────────────────────────────

    @Test
    void responseShouldParseCompletedObjectWithContentArray() throws Exception {
        String json = """
                {
                  "id": "resp_1",
                  "object": "response",
                  "created_at": 1764585600,
                  "model": "glm-5.3",
                  "status": "completed",
                  "temperature": 1.0,
                  "top_p": 0.95,
                  "max_output_tokens": 65536,
                  "output": [
                    {"type": "reasoning", "id": "rs_1", "content": {"type": "reasoning_text", "text": "thinking..."}},
                    {"type": "message", "role": "assistant", "status": "completed", "id": "msg_1",
                     "content": [{"type": "output_text", "text": "你好"}, {"type": "output_text", "text": "，世界"}]},
                    {"type": "function_call", "id": "fc_1", "call_id": "call_1", "name": "get_weather", "arguments": "{\\"city\\":\\"北京\\"}"},
                    {"type": "web_search_call", "id": "ws_1", "status": "completed",
                     "action": {"type": "search", "queries": ["北京 天气"], "source": ["web"]},
                     "result": [{"title": "t", "url": "https://e.com"}]}
                  ],
                  "usage": {"input_tokens": 12, "input_tokens_details": {"cached_tokens": 4},
                            "output_tokens": 34, "output_tokens_details": {"reasoning_tokens": 10}}
                }
                """;

        ZhipuaiResponse response = MAPPER.readValue(json, ZhipuaiResponse.class);

        assertEquals("resp_1", response.getId());
        assertEquals(1764585600L, response.getCreatedAt());
        assertEquals("glm-5.3", response.getModel());
        assertTrue(response.isCompleted());
        assertFalse(response.isFailed());
        assertEquals(4, response.getOutput().size());
        assertEquals("你好\n，世界", response.getOutputText());

        assertEquals(1, response.getFunctionCalls().size());
        assertEquals("call_1", response.getFunctionCalls().get(0).getCallId());
        assertEquals("get_weather", response.getFunctionCalls().get(0).getName());

        assertEquals("search", response.getOutput().get(3).getAction().getType());
        assertEquals("北京 天气", response.getOutput().get(3).getAction().getQueries().get(0));
        assertEquals("https://e.com", response.getOutput().get(3).getResult().get(0).get("url"));

        assertEquals(12, response.getUsage().getInputTokens());
        assertEquals(4, response.getUsage().getInputTokensDetails().getCachedTokens());
        assertEquals(34, response.getUsage().getOutputTokens());
        assertEquals(10, response.getUsage().getOutputTokensDetails().getReasoningTokens());
    }

    @Test
    void responseShouldAcceptSingleContentObject() throws Exception {
        String json = """
                {"id": "resp_2", "object": "response", "status": "completed",
                 "output": [{"type": "message", "role": "assistant", "content": {"type": "output_text", "text": "single"}}]}
                """;
        ZhipuaiResponse response = MAPPER.readValue(json, ZhipuaiResponse.class);
        assertEquals("single", response.getOutputText());
    }

    @Test
    void responseShouldParseFailedWithErrorAndIncompleteDetails() throws Exception {
        String json = """
                {"id": "resp_3", "object": "response", "status": "failed",
                 "error": {"code": "content_filter", "message": "blocked"},
                 "incomplete_details": {"reason": "max_output_tokens"}}
                """;
        ZhipuaiResponse response = MAPPER.readValue(json, ZhipuaiResponse.class);
        assertTrue(response.isFailed());
        assertEquals("content_filter", response.getError().getCode());
        assertEquals("max_output_tokens", response.getIncompleteDetails().getReason());
        assertEquals("", response.getOutputText());
        assertTrue(response.getFunctionCalls().isEmpty());
    }

    @Test
    void responseShouldIgnoreUnknownFields() throws Exception {
        String json = """
                {"id": "resp_4", "object": "response", "status": "in_progress", "some_future_field": {"x": 1}, "output": []}
                """;
        ZhipuaiResponse response = MAPPER.readValue(json, ZhipuaiResponse.class);
        assertEquals("in_progress", response.getStatus());
        assertEquals("", response.getOutputText());
    }

    @Test
    void inputItemListShouldParsePaginationFields() throws Exception {
        String json = """
                {"data": [{"type": "message", "role": "user", "content": "hi"},
                          {"type": "function_call_output", "call_id": "call_1", "output": "{}"}],
                 "first_id": "item_1", "last_id": "item_2", "has_more": true}
                """;
        ZhipuaiResponseInputItemList page = MAPPER.readValue(json, ZhipuaiResponseInputItemList.class);
        assertEquals(2, page.getData().size());
        assertEquals("user", page.getData().get(0).get("role"));
        assertEquals("call_1", page.getData().get(1).get("call_id"));
        assertEquals("item_1", page.getFirstId());
        assertEquals("item_2", page.getLastId());
        assertTrue(page.hasMoreItems());

        ZhipuaiResponseInputItemList empty = MAPPER.readValue("{\"data\": [], \"first_id\": null, \"last_id\": null, \"has_more\": false}",
                ZhipuaiResponseInputItemList.class);
        assertFalse(empty.hasMoreItems());
    }

    @Test
    void deletedShouldParseConfirmation() throws Exception {
        ZhipuaiResponseDeleted deleted = MAPPER.readValue(
                "{\"id\": \"resp_1\", \"object\": \"response\", \"deleted\": true}", ZhipuaiResponseDeleted.class);
        assertTrue(deleted.isDeleted());
        assertEquals("resp_1", deleted.getId());

        ZhipuaiResponseDeleted notDeleted = MAPPER.readValue("{\"id\": \"resp_1\", \"deleted\": false}", ZhipuaiResponseDeleted.class);
        assertFalse(notDeleted.isDeleted());
    }

    @Test
    void streamEventShouldParseDeltaAndTerminalEvents() throws Exception {
        ZhipuaiResponseStreamEvent delta = MAPPER.readValue("""
                {"type": "response.output_text.delta", "sequence_number": 7, "output_index": 1,
                 "content_index": 0, "item_id": "msg_1", "delta": "你好"}
                """, ZhipuaiResponseStreamEvent.class);
        assertTrue(delta.isOutputTextDelta());
        assertTrue(delta.isDelta());
        assertFalse(delta.isTerminal());
        assertEquals("你好", delta.getDelta());
        assertEquals(7L, delta.getSequenceNumber());
        assertEquals(1, delta.getOutputIndex());
        assertEquals("msg_1", delta.getItemId());

        ZhipuaiResponseStreamEvent reasoning = MAPPER.readValue(
                "{\"type\": \"response.reasoning_text.delta\", \"delta\": \"think\"}", ZhipuaiResponseStreamEvent.class);
        assertTrue(reasoning.isReasoningTextDelta());

        ZhipuaiResponseStreamEvent completed = MAPPER.readValue("""
                {"type": "response.completed", "sequence_number": 20,
                 "response": {"id": "resp_1", "object": "response", "status": "completed",
                              "output": [{"type": "message", "content": [{"type": "output_text", "text": "done"}]}]}}
                """, ZhipuaiResponseStreamEvent.class);
        assertTrue(completed.isTerminal());
        assertEquals("done", completed.getResponse().getOutputText());

        ZhipuaiResponseStreamEvent itemAdded = MAPPER.readValue("""
                {"type": "response.output_item.added", "sequence_number": 2, "output_index": 0,
                 "item": {"type": "message", "role": "assistant", "content": []}}
                """, ZhipuaiResponseStreamEvent.class);
        assertEquals("message", itemAdded.getItem().getType());

        ZhipuaiResponseStreamEvent error = MAPPER.readValue(
                "{\"type\": \"error\", \"error\": {\"code\": \"rate_limit_exceeded\", \"message\": \"slow down\"}}",
                ZhipuaiResponseStreamEvent.class);
        assertTrue(error.isTerminal());
        assertEquals("slow down", error.getError().get("message"));
    }
}
