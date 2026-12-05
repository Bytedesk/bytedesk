/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:25:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.intent;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * P1 意图理解：官方 prompt 拼装、三种响应形态解析、非法输出显式报错、多轮 history 透传。
 */
class AliyunOpenaiIntentTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private AliyunRestClientSupport support;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        support = support(providers(), authServiceFor(user("org-a", false), false), "",
                server.url("/compatible-mode/v1").toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    @Test
    void intentModeBuildsOfficialPromptAndReturnsChosenTag() throws Exception {
        server.enqueue(chatCompletion("alarm_set"));
        AliyunOpenaiIntentRequest request = intentRequest();

        AliyunOpenaiIntentResponse response = new AliyunOpenaiIntentService(support).detect(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/compatible-mode/v1/chat/completions", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("tongyi-intent-detect-v3", body.path("model").asText());
        assertEquals(2, body.path("messages").size());
        String system = body.path("messages").get(0).path("content").asText();
        assertTrue(system.contains("You should choose one tag from the tag list:"));
        assertTrue(system.contains("just reply with the chosen tag."));
        // non-ASCII must not be escaped (json.dumps(ensure_ascii=False) equivalent)
        assertTrue(system.contains("设置闹钟"), "Chinese intent descriptions must stay readable");
        assertFalse(system.contains("\\u"), "non-ASCII must not be escaped");
        assertEquals("user", body.path("messages").get(1).path("role").asText());
        assertEquals("星期五早上九点叫醒我", body.path("messages").get(1).path("content").asText());

        assertEquals("intent", response.getMode());
        assertEquals("alarm_set", response.getIntent());
        assertFalse(response.isParseError());
        assertEquals("req-1", response.getRequestId());
        assertNull(response.getContent());
    }

    @Test
    void toolCallModeUsesNormalModeAndParsesSingleObjectToolCall() throws Exception {
        server.enqueue(chatCompletion("<tool_call>\n{\"name\": \"get_current_weather\", \"arguments\": {\"location\": \"杭州市\"}}\n</tool_call>"));
        AliyunOpenaiIntentRequest request = toolRequest();

        AliyunOpenaiIntentResponse response = new AliyunOpenaiIntentService(support).detect(request);

        JsonNode body = MAPPER.readTree(server.takeRequest().getBody().utf8());
        String system = body.path("messages").get(0).path("content").asText();
        assertTrue(system.contains("Response in NORMAL_MODE."));
        assertTrue(system.contains("get_current_weather"));
        assertTrue(system.contains("城市或县区"), "tool descriptions keep Chinese characters");

        assertFalse(response.isParseError());
        assertNull(response.getIntent());
        assertEquals(1, response.getToolCalls().size());
        assertEquals("get_current_weather", response.getToolCalls().get(0).getName());
        assertEquals("杭州市", response.getToolCalls().get(0).getArguments().get("location"));
    }

    @Test
    void intentAndToolCallModeParsesTagsArrayAndEmptyContent() throws Exception {
        server.enqueue(chatCompletion("""
                <tags>
                [function call, json response]
                </tags><tool_call>
                [{"name": "get_current_weather", "arguments": {"location": "杭州市"}}]
                </tool_call><content>

                </content>
                """));
        AliyunOpenaiIntentRequest request = mixedRequest();

        AliyunOpenaiIntentResponse response = new AliyunOpenaiIntentService(support).detect(request);

        JsonNode body = MAPPER.readTree(server.takeRequest().getBody().utf8());
        assertTrue(body.path("messages").get(0).path("content").asText().contains("Response in INTENT_MODE."));

        assertFalse(response.isParseError());
        assertEquals("[function call, json response]", response.getIntent());
        assertEquals(1, response.getToolCalls().size());
        assertEquals("杭州市", response.getToolCalls().get(0).getArguments().get("location"));
        assertEquals("", response.getContent());
    }

    @Test
    void clarifyingQuestionInMixedModeYieldsContentWithoutToolCalls() {
        server.enqueue(chatCompletion("""
                <tags>
                [weather inquiry]
                </tags><tool_call>
                []
                </tool_call><content>
                好的，请问您想查询哪个城市的天气呢？
                </content>
                """));
        AliyunOpenaiIntentResponse response = new AliyunOpenaiIntentService(support).detect(mixedRequest());

        assertFalse(response.isParseError());
        assertEquals("[weather inquiry]", response.getIntent());
        assertTrue(response.getToolCalls().isEmpty());
        assertEquals("好的，请问您想查询哪个城市的天气呢？", response.getContent());
    }

    @Test
    void malformedToolCallJsonIsReportedAsParseErrorWithRaw() {
        String raw = "<tags>[x]</tags><tool_call>{not json</tool_call><content></content>";
        server.enqueue(chatCompletion(raw));
        AliyunOpenaiIntentResponse response = new AliyunOpenaiIntentService(support).detect(mixedRequest());

        assertTrue(response.isParseError());
        assertTrue(response.getToolCalls().isEmpty());
        assertEquals(raw, response.getRaw());
        assertEquals("[x]", response.getIntent());
    }

    @Test
    void missingToolCallTagIsReportedAsParseError() {
        server.enqueue(chatCompletion("I cannot help with that."));
        AliyunOpenaiIntentResponse response = new AliyunOpenaiIntentService(support).detect(toolRequest());

        assertTrue(response.isParseError());
        assertTrue(response.getToolCalls().isEmpty());
        assertEquals("I cannot help with that.", response.getRaw());
    }

    @Test
    void blankIntentOutputIsReportedAsParseError() {
        server.enqueue(chatCompletion("   "));
        AliyunOpenaiIntentResponse response = new AliyunOpenaiIntentService(support).detect(intentRequest());

        assertTrue(response.isParseError());
        assertNull(response.getIntent());
    }

    @Test
    void historyIsForwardedBeforeCurrentTurnAndMaxTokensIsSent() throws Exception {
        server.enqueue(chatCompletion("alarm_set"));
        AliyunOpenaiIntentRequest request = intentRequest();
        request.setHistory(List.of(
                new AliyunOpenaiIntentRequest.Message("user", "我想查天气"),
                new AliyunOpenaiIntentRequest.Message("assistant", "好的，请问您想查询哪个城市的天气呢？")));
        request.setMaxTokens(64);
        request.setModel("tongyi-intent-detect-v3-custom");

        new AliyunOpenaiIntentService(support).detect(request);

        JsonNode body = MAPPER.readTree(server.takeRequest().getBody().utf8());
        assertEquals(4, body.path("messages").size());
        assertEquals("assistant", body.path("messages").get(2).path("role").asText());
        assertEquals("我想查天气", body.path("messages").get(1).path("content").asText());
        assertEquals("user", body.path("messages").get(3).path("role").asText());
        assertEquals(64, body.path("max_tokens").asInt());
        assertEquals("tongyi-intent-detect-v3-custom", body.path("model").asText());
    }

    @Test
    void systemPromptOverrideBypassesTemplate() throws Exception {
        server.enqueue(chatCompletion("alarm_set"));
        AliyunOpenaiIntentRequest request = intentRequest();
        request.setSystemPromptOverride("Custom instructions");

        new AliyunOpenaiIntentService(support).detect(request);

        JsonNode body = MAPPER.readTree(server.takeRequest().getBody().utf8());
        assertEquals("Custom instructions", body.path("messages").get(0).path("content").asText());
    }

    @Test
    void validationRejectsInvalidModeAndMissingInputs() {
        AliyunOpenaiIntentService service = new AliyunOpenaiIntentService(support);

        AliyunOpenaiIntentRequest badMode = intentRequest();
        badMode.setMode("other");
        assertKind(AliyunProviderException.Kind.INVALID_ARGUMENT, () -> service.detect(badMode));

        AliyunOpenaiIntentRequest noText = intentRequest();
        noText.setText(" ");
        assertKind(AliyunProviderException.Kind.INVALID_ARGUMENT, () -> service.detect(noText));

        AliyunOpenaiIntentRequest noIntents = intentRequest();
        noIntents.setIntents(Map.of());
        assertKind(AliyunProviderException.Kind.INVALID_ARGUMENT, () -> service.detect(noIntents));

        AliyunOpenaiIntentRequest noTools = toolRequest();
        noTools.setTools(List.of());
        assertKind(AliyunProviderException.Kind.INVALID_ARGUMENT, () -> service.detect(noTools));

        AliyunOpenaiIntentRequest badHistory = intentRequest();
        badHistory.setHistory(List.of(new AliyunOpenaiIntentRequest.Message("system", "x")));
        assertKind(AliyunProviderException.Kind.INVALID_ARGUMENT, () -> service.detect(badHistory));

        assertEquals(0, server.getRequestCount());
    }

    @Test
    void upstreamErrorIsPropagated() {
        server.enqueue(new MockResponse.Builder().code(401).addHeader("Content-Type", "application/json")
                .body("{\"error\":{\"code\":\"InvalidApiKey\",\"message\":\"invalid api key\",\"request_id\":\"req-e\"}}")
                .build());
        AliyunProviderException exception = assertThrows(AliyunProviderException.class,
                () -> new AliyunOpenaiIntentService(support).detect(intentRequest()));
        assertEquals(AliyunProviderException.Kind.UPSTREAM_CLIENT, exception.getKind());
        assertEquals(401, exception.getStatus());
        assertEquals("InvalidApiKey", exception.getCode());
    }

    @Test
    void disabledSupportRejectsBeforeCallingUpstream() {
        AliyunOpenaiIntentRequest request = intentRequest();
        AliyunProviderException exception = assertThrows(AliyunProviderException.class,
                () -> new AliyunOpenaiIntentService(com.bytedesk.ai.provider.aliyun.AliyunTestSupport.disabledSupport())
                        .detect(request));
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, exception.getKind());
        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── fixtures ──────────────────────────────

    private static MockResponse chatCompletion(String content) {
        try {
            String escaped = MAPPER.writeValueAsString(content);
            return new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                    .body("{\"id\":\"chatcmpl-1\",\"object\":\"chat.completion\",\"model\":\"tongyi-intent-detect-v3\","
                            + "\"choices\":[{\"index\":0,\"finish_reason\":\"stop\",\"message\":{\"role\":\"assistant\",\"content\":"
                            + escaped + "}}],\"usage\":{\"total_tokens\":3},\"request_id\":\"req-1\"}")
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static AliyunOpenaiIntentRequest intentRequest() {
        AliyunOpenaiIntentRequest request = new AliyunOpenaiIntentRequest();
        request.setMode("intent");
        request.setText("星期五早上九点叫醒我");
        Map<String, String> intents = new LinkedHashMap<>();
        intents.put("alarm_set", "设置闹钟");
        intents.put("play_radio", "播放广播");
        request.setIntents(intents);
        return request;
    }

    private static AliyunOpenaiIntentRequest toolRequest() {
        AliyunOpenaiIntentRequest request = new AliyunOpenaiIntentRequest();
        request.setMode("tool_call");
        request.setText("杭州天气");
        request.setTools(List.of(
                Map.of("name", "get_current_time", "description", "当你想知道现在的时间时非常有用。", "parameters", Map.of()),
                Map.of("name", "get_current_weather", "description", "当你想查询指定城市的天气时非常有用。", "parameters",
                        Map.of("type", "object", "properties", Map.of("location",
                                Map.of("type", "string", "description", "城市或县区，比如北京市、杭州市、余杭区等。")),
                                "required", List.of("location")))));
        return request;
    }

    private static AliyunOpenaiIntentRequest mixedRequest() {
        AliyunOpenaiIntentRequest request = toolRequest();
        request.setMode("intent_and_tool_call");
        return request;
    }

    private static void assertKind(AliyunProviderException.Kind kind, org.junit.jupiter.api.function.Executable executable) {
        assertEquals(kind, assertThrows(AliyunProviderException.class, executable).getKind());
    }
}
