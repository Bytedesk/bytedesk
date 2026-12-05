package com.bytedesk.ai.provider.zhipuai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiApi;
import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiChatCompletionRequest;
import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiChatMessage;
import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiChatModel;
import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiChatOptions;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;

class ZhipuaiHttpClientFactoryTest {

    private MockWebServer server;
    private ZhipuaiHttpClientFactory factory;
    private ZhipuaiApi api;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        ZhipuaiConfig config = new ZhipuaiConfig();
        config.setConnectionTimeout(1);
        config.setReadTimeout(1);
        config.setWriteTimeout(1);
        config.setRequestTimeout(0);
        config.setMaxIdleConnections(2);
        config.setKeepAliveDuration(10);
        factory = new ZhipuaiHttpClientFactory(config, RestClient.builder(),
                new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()));
        String baseUrl = server.url("/api/paas").toString();
        api = ZhipuaiApi.builder().baseUrl(baseUrl).apiKey("test")
                .restClientBuilder(factory.builder(baseUrl)).cancelRequest(factory::cancel).build();
    }

    @AfterEach
    void tearDown() throws Exception {
        factory.close();
        server.close();
    }

    @Test
    void sendsRequestsThroughSharedTransport() throws Exception {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "application/json")
                .body("{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}").build());
        assertEquals("ok", api.chatCompletion(request(false)).firstText());
        var recorded = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(recorded);
        assertEquals("/api/paas/v4/chat/completions", recorded.getTarget());
        assertEquals("Bearer test", recorded.getHeaders().get("Authorization"));
        assertEquals("identity", recorded.getHeaders().get("Accept-Encoding"));
    }

    @Test
    void embeddingBeanIsAvailableWhenChatIsDisabled() {
        new ApplicationContextRunner()
                .withUserConfiguration(ZhipuaiConfig.class, ZhipuaiHttpClientFactory.class)
                .withBean(RestClient.Builder.class, RestClient::builder)
                .withBean(AcceptEncodingIdentityRestClientCustomizer.class,
                        () -> new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()))
                .withPropertyValues("spring.ai.zhipuai.api-key=test",
                        "spring.ai.zhipuai.chat.enabled=false",
                        "spring.ai.model.embedding=zhipuai",
                        "spring.ai.zhipuai.embedding.enabled=true")
                .run(context -> {
                    org.junit.jupiter.api.Assertions.assertNull(context.getStartupFailure());
                    org.junit.jupiter.api.Assertions.assertTrue(context.containsBean("zhiPuAiEmbeddingModel"));
                    org.junit.jupiter.api.Assertions.assertFalse(context.containsBean("zhipuaiApi"));
                });
    }

    @Test
    void appliesConfiguredReadTimeout() {
        server.enqueue(new MockResponse.Builder().headersDelay(4, TimeUnit.SECONDS).body("{}").build());
        assertTimeoutPreemptively(Duration.ofSeconds(3),
                () -> assertThrows(RuntimeException.class, () -> api.chatCompletion(request(false))));
    }

    @Test
    void cancelsStreamWhileWaitingForHeaders() throws Exception {
        server.enqueue(new MockResponse.Builder().headersDelay(4, TimeUnit.SECONDS).body("").build());
        AtomicReference<Throwable> error = new AtomicReference<>();
        ZhipuaiApi.ChatStream stream = api.chatCompletionStream(request(true), chunk -> { }, error::set);
        assertNotNull(server.takeRequest(2, TimeUnit.SECONDS));
        stream.close();
        assertTimeoutPreemptively(Duration.ofSeconds(2), stream::await);
        assertEquals(null, error.get());
    }

    @Test
    void cancelsStreamWhileWaitingForBody() throws Exception {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/event-stream")
                .bodyDelay(4, TimeUnit.SECONDS).body("data: [DONE]\n\n").build());
        AtomicReference<Throwable> error = new AtomicReference<>();
        ZhipuaiApi.ChatStream stream = api.chatCompletionStream(request(true), chunk -> { }, error::set);
        assertNotNull(server.takeRequest(2, TimeUnit.SECONDS));
        org.junit.jupiter.api.Assertions.assertTrue(stream.awaitConnected(2, TimeUnit.SECONDS));
        stream.close();
        assertTimeoutPreemptively(Duration.ofSeconds(2), stream::await);
        assertEquals(null, error.get());
    }

    @Test
    void toolAdvisorExecutesCallbackAndReturnsResultToModel() throws Exception {
        MockResponse toolResponse = new MockResponse.Builder().setHeader("Content-Type", "application/json")
                .body("{\"choices\":[{\"index\":0,\"finish_reason\":\"tool_calls\",\"message\":{\"role\":\"assistant\","
                        + "\"tool_calls\":[{\"id\":\"call-1\",\"type\":\"function\","
                        + "\"function\":{\"name\":\"weather\",\"arguments\":\"{\\\"city\\\":\\\"Paris\\\"}\"}}]}}]}")
                .build();
        server.enqueue(toolResponse);
        server.enqueue(toolResponse);
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "application/json")
                .body("{\"choices\":[{\"index\":0,\"finish_reason\":\"stop\","
                        + "\"message\":{\"role\":\"assistant\",\"content\":\"sunny\"}}]}").build());
        AtomicReference<String> input = new AtomicReference<>();
        ToolCallback callback = new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder().name("weather").description("Weather lookup")
                        .inputSchema("{\"type\":\"object\",\"properties\":{\"city\":{\"type\":\"string\"}}}").build();
            }

            @Override
            public String call(String toolInput) {
                input.set(toolInput);
                return "sunny";
            }
        };
        ZhipuaiChatModel model = new ZhipuaiChatModel(api, ChatOptions.builder().model("glm-4.5-flash").build());
        org.junit.jupiter.api.Assertions.assertTrue(model.call(new Prompt("weather?"))
                .hasToolCalls(), "HTTP JSON tool_calls must be mapped");
        server.takeRequest(2, TimeUnit.SECONDS);
        String answer = ChatClient.builder(model).defaultAdvisors(ToolCallingAdvisor.builder().build())
                .defaultOptions(ZhipuaiChatOptions.builder().model("glm-4.5-flash"))
                .build().prompt(new Prompt("weather?",
                        ZhipuaiChatOptions.builder().model("glm-4.5-flash").toolCallbacks(callback).build()))
                .call().content();
        assertEquals("sunny", answer);
        assertEquals("Paris", new ObjectMapper().readTree(input.get()).get("city").asText());
        var first = server.takeRequest(2, TimeUnit.SECONDS);
        var second = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(first);
        assertNotNull(second);
        var mapper = new ObjectMapper();
        var firstBody = mapper.readTree(first.getBody().utf8());
        assertEquals("weather", firstBody.at("/tools/0/function/name").asText());
        var messages = mapper.readTree(second.getBody().utf8()).get("messages");
        var assistant = messages.get(messages.size() - 2);
        var tool = messages.get(messages.size() - 1);
        assertEquals("call-1", assistant.at("/tool_calls/0/id").asText());
        assertEquals("call-1", tool.get("tool_call_id").asText());
        assertEquals("sunny", tool.get("content").asText());
    }

    private ZhipuaiChatCompletionRequest request(boolean stream) {
        return ZhipuaiChatCompletionRequest.builder().model("glm-4.5-flash")
                .messages(List.of(ZhipuaiChatMessage.user("hello"))).stream(stream).build();
    }
}
