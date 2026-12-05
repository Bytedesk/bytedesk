/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 11:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 * 联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderApiStyleEnum;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.openai.OpenAiResponsesModelFactory;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotProtobuf;
import com.bytedesk.ai.service.TokenUsageHelper;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.bytedesk.ai.tool.utils.RobotToolCallbackResolver;
import com.bytedesk.core.message.MessageProtobuf;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.observation.ObservationRegistry;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * {@link SpringAIDeepseekService} 的 Responses 链路端到端回归（同包：需调用 protected 的
 * {@code processPromptSync}）。
 *
 * <p>2026-12-05 真实 DeepSeek Responses 报 {@code 400: Tool names must be unique}。根因：Responses 分支
 * 把同一份含 toolCallbacks 的 options 既当 model 默认 options 又当 prompt 运行时 options，Spring AI 合并
 * ChatOptions 时对 {@code toolCallbacks} 是 {@code addAll} 拼接，同一工具被发送两份。DeepSeek 对此严格校验
 * （智谱宽容，所以智谱先通过掩盖了问题）。Chat Completions 链路早已用 {@code createModelOnlyOptions} 规避
 * 同一问题，Responses 分支漏掉了该规则。</p>
 *
 * <p>走真实同步链路 + MockWebServer 拦截 SDK 序列化后的请求体，断言工具名唯一、路径为 DeepSeek 根路径。</p>
 */
class SpringAIDeepseekServiceResponsesTest {

    private static final String UID = "prov_deepseek_resp_001";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private LlmProviderRestService llmProviderRestService;

    private SpringAIDeepseekService service;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        llmProviderRestService = mock(LlmProviderRestService.class);
        // 真实 helper 对无 usage 的响应返回零用量实例，mock 同样返回非 null 以贴近真实行为
        TokenUsageHelper tokenUsageHelper = mock(TokenUsageHelper.class);
        when(tokenUsageHelper.extractTokenUsage(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new com.bytedesk.ai.service.ChatTokenUsage(0, 0, 0));
        OpenAiResponsesModelFactory factory = new OpenAiResponsesModelFactory(
                new FixedProvider<>(ToolCallingManager.builder().build()),
                new FixedProvider<>(ObservationRegistry.NOOP),
                new FixedProvider<>(null));
        service = new SpringAIDeepseekService(llmProviderRestService, new FixedProvider<>(null),
                tokenUsageHelper, RestClient.builder(),
                new AcceptEncodingIdentityRestClientCustomizer(
                        new org.springframework.mock.env.MockEnvironment()),
                factory);
        ReflectionTestUtils.setField(service, "promptHelper",
                new com.bytedesk.ai.service.PromptHelper(
                        mock(com.bytedesk.core.message.MessageRestService.class)));
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    @Test
    void responsesWithToolsDeclaresEachToolExactlyOnceAtRootPath() throws Exception {
        enqueueCompletedResponse("ok");
        // 已保存的 baseUrl 带 /v1（Spring AI / 文档常见写法）：Responses 须剥掉，回到根路径
        stub(provider(server.url("/v1").toString(), LlmProviderApiStyleEnum.RESPONSES.name()));
        ReflectionTestUtils.setField(service, "robotToolCallbackResolver",
                (RobotToolCallbackResolver) requested -> List.of(new StubToolCallback("lookup_order")));

        String reply = invokeProcessPromptSync(new Prompt("你好"), robot(true));

        assertEquals("ok", reply);
        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(recorded, "request must reach the Responses endpoint");
        assertEquals("/responses", recorded.getUrl().encodedPath(),
                "deepseek Responses endpoint lives at the root path; /v1 must be stripped");
        assertEquals("Bearer sk-test", recorded.getHeaders().get("Authorization"));
        JsonNode body = MAPPER.readTree(recorded.getBody().string(java.nio.charset.StandardCharsets.UTF_8));
        Set<String> toolNames = new HashSet<>();
        for (JsonNode tool : body.get("tools")) {
            assertTrue(toolNames.add(tool.path("name").asText()),
                    "tool names must be unique in the Responses request, got: " + body.get("tools"));
        }
        assertEquals(Set.of("lookup_order"), toolNames, "exactly one tool must be declared");
        // Responses 请求形状：store=false（Spring AI 2.1.0 显式写入），而非 chat.completions 的 messages 顶层字段
        assertTrue(body.has("store"), "Responses request must carry the store flag");
        assertEquals(false, body.get("store").asBoolean());
    }

    /** 机器人未绑定工具时不得携带 tools 字段（避免 model 默认 options 残留空数组或重复项）。 */
    @Test
    void responsesWithoutToolsSendsNoToolsField() throws Exception {
        enqueueCompletedResponse("ok");
        stub(provider(server.url("/v1").toString(), LlmProviderApiStyleEnum.RESPONSES.name()));
        ReflectionTestUtils.setField(service, "robotToolCallbackResolver",
                (RobotToolCallbackResolver) requested -> List.of());

        invokeProcessPromptSync(new Prompt("你好"), robot(false));

        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(recorded);
        JsonNode body = MAPPER.readTree(recorded.getBody().string(java.nio.charset.StandardCharsets.UTF_8));
        assertTrue(!body.has("tools") || body.get("tools").isEmpty(),
                "no tools must be declared when the robot binds none, got: " + body.get("tools"));
    }

    /** 回归保护：apiStyle=CHAT_COMPLETIONS 时仍走 DeepSeek 原生 /chat/completions，不受 Responses 分支影响。 */
    @Test
    void chatCompletionsStillUsesNativeEndpoint() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body("""
                        {"id":"chatcmpl-1","object":"chat.completion","created":1700000000,"model":"deepseek-chat",
                         "choices":[{"index":0,"message":{"role":"assistant","content":"hello"},"finish_reason":"stop"}],
                         "usage":{"prompt_tokens":1,"completion_tokens":1,"total_tokens":2}}
                        """)
                .build());
        stub(provider(server.url("").toString(), LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name()));

        String reply = invokeProcessPromptSync(new Prompt("hi"), robot(false));

        assertEquals("hello", reply);
        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(recorded);
        assertEquals("/chat/completions", recorded.getUrl().encodedPath());
    }

    // ---------- helpers ----------

    /**
     * 调用 protected 的 {@code processPromptSync(Prompt, RobotProtobuf, MessageProtobuf)}（三参重载：
     * 带 messageProtobufQuery 的工具上下文路径，等价 sendSyncMessage 的入口）。
     */
    private String invokeProcessPromptSync(Prompt prompt, RobotProtobuf robot) {
        return ReflectionTestUtils.invokeMethod(service, "processPromptSync",
                prompt, robot, (MessageProtobuf) null);
    }

    private void enqueueCompletedResponse(String text) {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body("""
                        {"id":"resp_1","object":"response","created_at":1700000000,"model":"deepseek-chat",
                         "status":"completed","output_text":"%s",
                         "output":[{"type":"message","id":"msg_1","status":"completed","role":"assistant",
                           "content":[{"type":"output_text","text":"%s","annotations":[]}]}],
                         "usage":{"input_tokens":1,"output_tokens":1,"total_tokens":2}}
                        """.formatted(text, text))
                .build());
    }

    private void stub(LlmProviderEntity entity) {
        when(llmProviderRestService.findByUid(UID)).thenReturn(Optional.of(entity));
    }

    private static LlmProviderEntity provider(String baseUrl, String apiStyle) {
        return LlmProviderEntity.builder()
                .uid(UID)
                .type("deepseek")
                .baseUrl(baseUrl)
                .apiKey("sk-test")
                .apiStyle(apiStyle)
                .build();
    }

    private static RobotProtobuf robot(boolean withTool) {
        return RobotProtobuf.builder()
                .uid("rt_001")
                .orgUid("df_org_uid")
                .llm(RobotLlm.builder()
                        .textProvider("deepseek")
                        .textProviderUid(UID)
                        .textModel("deepseek-chat")
                        .enabled(true)
                        .tools(withTool ? List.of("lookup_order") : List.of())
                        .build())
                .build();
    }

    /** 最小 ToolCallback：只用于让 options 携带 toolCallbacks，不会被本用例真正调用。 */
    private record StubToolCallback(String name) implements ToolCallback {
        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder().name(name).description("stub").inputSchema("{}").build();
        }

        @Override
        public String call(String toolInput) {
            return "{}";
        }
    }

    /** 最小 ObjectProvider 实现：固定返回给定实例（可为 null）。 */
    private record FixedProvider<T>(T instance) implements ObjectProvider<T> {
        @Override
        public T getObject(Object... args) {
            if (instance == null) {
                throw new IllegalStateException("no instance");
            }
            return instance;
        }

        @Override
        public T getObject() {
            return getObject(new Object[0]);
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
