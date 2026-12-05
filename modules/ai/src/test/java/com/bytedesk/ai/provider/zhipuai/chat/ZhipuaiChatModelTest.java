package com.bytedesk.ai.provider.zhipuai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class ZhipuaiChatModelTest {

    private static final String URL = "https://example.com/api/paas/v4/chat/completions";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void assistantToolCallSerializationAndContentBlocks() throws Exception {
        ZhipuaiChatMessage message = ZhipuaiChatMessage.assistant(null,
                List.of(ZhipuaiChatMessage.ZhipuaiToolCall.of("call-1", "weather", "{\"city\":\"Paris\"}")));
        JsonNode json = MAPPER.valueToTree(message);
        assertFalse(json.has("toolCall"));
        assertEquals("{\"city\":\"Paris\"}", json.at("/tool_calls/0/function/arguments").asText());
        assertEquals("hello world", ZhipuaiContentParser.extractTextFromContent(List.of(
                Map.of("type", "text", "text", "hello "),
                Map.of("type", "image_url", "image_url", Map.of("url", "x")),
                Map.of("type", "text", "text", "world"))));
    }

    @Test
    void streamPreservesWhitespaceAndCombinesIndexedToolCalls() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String sse = """
                data: {"choices":[{"index":0,"delta":{"content":"Hello "}}]}

                data: {"choices":[{"index":0,"delta":{"tool_calls":[{"index":0,"id":"call-1","type":"function","function":{"name":"weather","arguments":"{\\"city\\":"}}]}}]}

                data: {"choices":[{"index":0,"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\\"Paris\\"}"}}]}}]}

                data: {"choices":[{"index":0,"delta":{},"finish_reason":"tool_calls"}],"usage":{"prompt_tokens":3,"completion_tokens":4,"total_tokens":7}}

                data: [DONE]

                """;
        server.expect(requestTo(URL)).andRespond(withSuccess(sse, MediaType.TEXT_EVENT_STREAM));
        ZhipuaiChatModel model = model(builder);

        List<ChatResponse> responses = model.stream(new Prompt("test")).collectList().block(Duration.ofSeconds(5));
        assertEquals("Hello ", responses.get(0).getResult().getOutput().getText());
        var call = responses.get(3).getResult().getOutput().getToolCalls().get(0);
        assertEquals("call-1", call.id());
        assertEquals("weather", call.name());
        assertEquals("{\"city\":\"Paris\"}", call.arguments());
        assertEquals(7, responses.get(3).getMetadata().getUsage().getTotalTokens());
        server.verify();
    }

    @Test
    void truncatedStreamAndEmbeddedErrorsAreNotSuccessful() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "data: {\"choices\":[{\"delta\":{\"content\":\"partial\"}}]}\n\n",
                MediaType.TEXT_EVENT_STREAM));
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"error\":{\"code\":\"bad\",\"message\":\"failed\"}}", MediaType.APPLICATION_JSON));
        ZhipuaiChatModel model = model(builder);
        assertThrows(RuntimeException.class,
                () -> model.stream(new Prompt("test")).collectList().block(Duration.ofSeconds(5)));
        assertThrows(IllegalStateException.class, () -> model.call(new Prompt("test")));
        server.verify();
    }

    private ZhipuaiChatModel model(RestClient.Builder builder) {
        return new ZhipuaiChatModel(ZhipuaiApi.builder().baseUrl("https://example.com/api/paas")
                .apiKey("test").restClientBuilder(builder).build(),
                ChatOptions.builder().model("glm-4.5-flash").build());
    }
}
