package com.bytedesk.ai.provider.openai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.llm_provider.LlmProviderApiStyleEnum;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.openai.SpringAIOpenaiService.OpenAiRequest;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotProtobuf;
import com.bytedesk.ai.service.SseMessageHelper;
import com.bytedesk.ai.service.TokenUsageHelper;
import com.bytedesk.core.llm.LlmProviderConstants;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.thread.ThreadProtobuf;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.observation.ObservationRegistry;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * {@link SpringAIOpenaiService} 的 apiStyle 分流测试（规划 §5）。
 *
 * <p>单元层：默认 apiStyle 走 Chat Completions；显式 RESPONSES 成对产出 Responses model/options；
 * 非 openai 类型记录配 RESPONSES 同样走 Responses（baseUrl 按类型归一化）；字段映射正确；reasoningEffort 转小写。</p>
 *
 * <p>运行时层（OkHttp MockWebServer 拦截真实 SDK 序列化请求，MockRestServiceServer 无法拦截 OkHttp）：
 * 同步与 SSE 两条链路送达 ChatModel 的 Prompt options 都与 Responses model 成对（防止
 * {@code ResponsesRequestBuilder} 对 {@code Prompt.getOptions()} 强转失败）；SSE 下访客归属键真正
 * 到达 ToolCallback；Responses usage 的 input/output tokens 精确落账，而非 total 的 30/70 估算。</p>
 */
class SpringAIOpenaiServiceResponsesTest {

    private static final String PROVIDER_UID = "prov_openai_001";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private LlmProviderRestService llmProviderRestService;

    private SpringAIOpenaiService service;

    private MockWebServer server;

    /** 捕获 TokenUsageHelper 发布的用量事件，用于断言精确计费。 */
    private final AtomicReference<com.bytedesk.ai.springai.event.LlmTokenUsageEvent> usageEvent =
            new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        llmProviderRestService = org.mockito.Mockito.mock(LlmProviderRestService.class);
        org.springframework.context.ApplicationEventPublisher publisher =
                mock(org.springframework.context.ApplicationEventPublisher.class);
        // publishEvent 有 (ApplicationEvent) 与 (Object) 两个重载，LlmTokenUsageEvent extends ApplicationEvent，
        // 实际命中 (ApplicationEvent) 重载；两个重载都打桩避免漏捕获
        org.mockito.Mockito.doAnswer(invocation -> captureUsage(invocation.getArgument(0)))
                .when(publisher).publishEvent(org.mockito.ArgumentMatchers.any(org.springframework.context.ApplicationEvent.class));
        org.mockito.Mockito.doAnswer(invocation -> captureUsage(invocation.getArgument(0)))
                .when(publisher).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
        // 默认 Chat Completions 模型：仅用于无 provider 的回落场景，用 mock 占位
        org.springframework.ai.openai.OpenAiChatModel defaultChatModel =
                org.mockito.Mockito.mock(org.springframework.ai.openai.OpenAiChatModel.class);
        service = new SpringAIOpenaiService(
                llmProviderRestService,
                new FixedProvider<>(defaultChatModel),
                new OpenAiResponsesModelFactory(
                        new FixedProvider<>(ToolCallingManager.builder().build()),
                        new FixedProvider<>(ObservationRegistry.NOOP),
                        new FixedProvider<>(null)),
                new TokenUsageHelper(publisher));
        // processPromptSync 依赖 promptHelper 提取回复文本：真实实现只做 ChatResponse 文本提取，
        // 不依赖其注入的 messageRestService，可直接实例化
        ReflectionTestUtils.setField(service, "promptHelper",
                new com.bytedesk.ai.service.PromptHelper(mock(com.bytedesk.core.message.MessageRestService.class)));
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    // ---------- routing ----------

    @Test
    void defaultApiStyleIsChatCompletions() {
        stubProvider(provider("openai", null));

        OpenAiRequest request = service.createOpenAiRequest(llm(), null, null);

        assertInstanceOf(org.springframework.ai.openai.OpenAiChatModel.class, request.model());
        assertInstanceOf(OpenAiChatOptions.class, request.options());
        assertEquals("gpt-4o", ((OpenAiChatOptions) request.options()).getModel());
    }

    @Test
    void explicitChatCompletionsApiStyleUsesChatCompletions() {
        stubProvider(provider("openai", LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name()));

        OpenAiRequest request = service.createOpenAiRequest(llm(), null, null);

        assertInstanceOf(org.springframework.ai.openai.OpenAiChatModel.class, request.model());
        assertInstanceOf(OpenAiChatOptions.class, request.options());
    }

    @Test
    void buildsResponsesRequestWhenOptedIn() {
        stubProvider(provider("openai", LlmProviderApiStyleEnum.RESPONSES.name()));

        OpenAiRequest request = service.createOpenAiRequest(llm(), null, null);

        // model 与 options 必须成对为 Responses 类型（防止 ResponsesRequestBuilder 强转失败）。
        // 工厂返回引用计数包装，其委托对象必须是 Responses 模型
        assertInstanceOf(OpenAiResponsesModelFactory.RefCountedChatModel.class, request.model());
        assertInstanceOf(org.springframework.ai.openai.responses.OpenAiResponsesChatModel.class,
                ((OpenAiResponsesModelFactory.RefCountedChatModel) request.model()).delegate());
        assertInstanceOf(OpenAiResponsesChatOptions.class, request.options());
        OpenAiResponsesChatOptions options = (OpenAiResponsesChatOptions) request.options();
        assertEquals("gpt-4o", options.getModel());
        // 连接信息已写入 options
        assertEquals("https://api.openai.com/v1", options.getBaseUrl());
        assertEquals("sk-test", options.getApiKey());
    }

    /**
     * 2026-12-05：RESPONSES 对所有 provider 类型开放。记录被路由到本服务（如 textProvider=openai 但 UID
     * 指向 deepseek 记录）时，按记录的 apiStyle 走 Responses，baseUrl 按记录类型归一化
     * （deepseek 根路径无版本段），而不是拒绝或静默改发 Chat Completions。
     */
    @Test
    void responsesRecordOfNonOpenAiTypeIsSentOverResponsesWithTypeAwareBaseUrl() {
        LlmProviderEntity p = provider("deepseek", LlmProviderApiStyleEnum.RESPONSES.name());
        p.setBaseUrl("https://api.deepseek.com/v1");
        stubProvider(p);

        OpenAiRequest request = service.createOpenAiRequest(llm(), null, null);

        assertInstanceOf(OpenAiResponsesModelFactory.RefCountedChatModel.class, request.model());
        OpenAiResponsesChatOptions options = (OpenAiResponsesChatOptions) request.options();
        assertEquals("https://api.deepseek.com", options.getBaseUrl(),
                "deepseek Responses endpoint is at the root path; /v1 must be stripped");
    }

    @Test
    void missingProviderFallsBackToDefaultModel() {
        org.mockito.Mockito.when(llmProviderRestService.findByUid(PROVIDER_UID)).thenReturn(Optional.empty());

        OpenAiRequest request = service.createOpenAiRequest(llm(), null, null);

        assertNotNull(request.model());
        assertNull(request.options());
    }

    @Test
    void blankApiKeyFallsBackToDefaultModelForChatCompletions() {
        LlmProviderEntity p = provider("openai", LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name());
        p.setApiKey("   ");
        stubProvider(p);

        OpenAiRequest request = service.createOpenAiRequest(llm(), null, null);

        assertNotNull(request.model());
        assertNull(request.options());
    }

    /**
     * 规划 2026-12-03 §3.2「缺省/缺失配置」：显式 RESPONSES 的供应商 API Key 为空时不得回退默认模型，
     * 否则会把该机器人的请求送往另一套连接配置。
     */
    @Test
    void blankApiKeyIsRejectedForResponsesInsteadOfFallingBack() {
        LlmProviderEntity p = provider("openai", LlmProviderApiStyleEnum.RESPONSES.name());
        p.setApiKey("   ");
        stubProvider(p);

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> service.createOpenAiRequest(llm(), null, null));

        assertTrue(e.getMessage().contains("apiStyle=RESPONSES"), e.getMessage());
        assertTrue(e.getMessage().contains("API key"), e.getMessage());
    }

    /** 库内非法 apiStyle 不能被当成"不是 RESPONSES"而按旧协议发送。 */
    @Test
    void invalidApiStyleInDatabaseIsRejected() {
        stubProvider(provider("openai", "PROMPT_COMPLETIONS"));

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> service.createOpenAiRequest(llm(), null, null));

        assertTrue(e.getMessage().contains("invalid apiStyle"), e.getMessage());
        assertTrue(e.getMessage().contains("PROMPT_COMPLETIONS"), e.getMessage());
    }

    /** 历史数据/列默认值：apiStyle 为空等价 CHAT_COMPLETIONS，继续走旧协议。 */
    @Test
    void blankApiStyleIsTreatedAsChatCompletions() {
        LlmProviderEntity p = provider("openai", null);
        p.setApiStyle(null);
        stubProvider(p);

        OpenAiRequest request = service.createOpenAiRequest(llm(), null, null);

        assertInstanceOf(org.springframework.ai.openai.OpenAiChatModel.class, request.model());
        assertInstanceOf(OpenAiChatOptions.class, request.options());
    }

    /**
     * 规划 2026-12-03 §3.2「type 与 textProviderUid 不一致」：{@code textProvider=openai} 但 UID 指向
     * 旧协议 deepseek 记录时，按记录发送 Chat Completions 并记录 warn；若记录本身是 RESPONSES 则已有异常路径。
     */
    @Test
    void mismatchedProviderRecordTypeStillUsesRecordProtocolWithWarning() {
        stubProvider(provider("deepseek", LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name()));

        OpenAiRequest request = service.createOpenAiRequest(llm(), null, null);

        assertInstanceOf(org.springframework.ai.openai.OpenAiChatModel.class, request.model());
        assertInstanceOf(OpenAiChatOptions.class, request.options());
    }

    // ---------- field mapping ----------

    @Test
    void createResponsesOptionsMapsChatCompletionsFieldsToResponsesNames() {
        RobotLlm llm = RobotLlm.builder()
                .textModel("gpt-4o")
                .maxTokens(256)
                .temperature(0.3)
                .topP(0.9)
                .stops(List.of("END", "STOP"))
                .reasoningEffort("HIGH")
                .build();

        OpenAiResponsesChatOptions options = service.createResponsesOptions(llm, null, null);

        assertNotNull(options);
        assertEquals("gpt-4o", options.getModel());
        assertEquals(256, options.getMaxOutputTokens(), "maxTokens must map to maxOutputTokens");
        assertEquals(0.3, options.getTemperature());
        assertEquals(0.9, options.getTopP());
        // gpt-4o 不支持 reasoning.effort：即使 RobotLlm 配置了 HIGH 也不发送（端点会拒绝）
        assertNull(options.getReasoningEffort(), "sampling-only model must not receive reasoning.effort");
        // OpenAI Responses API 不支持 stop 序列：Spring AI 2.1.0 对 stopSequences 仅告警并忽略，
        // 本服务刻意不调用该 setter，stops 配置在 Responses 链路下不生效
        assertNull(options.getStopSequences(), "stops must NOT be mapped (unsupported by Responses API)");
    }

    /**
     * 规划 2026-12-03 §3.3「模型参数」：推理模型只接受 {@code reasoning.effort}，拒绝
     * {@code temperature/top_p}；{@code RobotLlm} 默认 {@code temperature=0.0 / topP=0.7} 不得硬塞。
     */
    @Test
    void reasoningModelReceivesReasoningEffortButNoSampling() {
        RobotLlm llm = RobotLlm.builder()
                .textModel("gpt-5")
                .maxTokens(256)
                .temperature(0.0)
                .topP(0.7)
                .reasoningEffort("LOW")
                .build();

        OpenAiResponsesChatOptions options = service.createResponsesOptions(llm, null, null);

        assertNotNull(options);
        assertNull(options.getTemperature(), "reasoning model must not receive temperature (endpoint rejects it)");
        assertNull(options.getTopP(), "reasoning model must not receive top_p (endpoint rejects it)");
        assertEquals("low", options.getReasoningEffort());
        assertEquals(256, options.getMaxOutputTokens());
    }

    /** 日期/快照后缀不影响能力判定。 */
    @Test
    void modelCapabilityIgnoresDateSnapshotSuffix() {
        RobotLlm llm = RobotLlm.builder()
                .textModel("o3-mini-2025-01-31")
                .temperature(0.0)
                .topP(0.7)
                .reasoningEffort("HIGH")
                .build();

        OpenAiResponsesChatOptions options = service.createResponsesOptions(llm, null, null);

        assertNotNull(options);
        assertNull(options.getTemperature());
        assertNull(options.getTopP());
        assertEquals("high", options.getReasoningEffort());
    }

    /**
     * 无法确认兼容性的模型：<b>不</b>猜测、<b>不</b>做 HTTP 400 后静默删参重试；两者都不发送，
     * 记录 warn，由端点明确报错（规划 §3.3「明确提示而不是 HTTP 400 后静默重试删参」）。
     */
    @Test
    void unknownModelOmitsBothSamplingAndReasoningWithoutGuessing() {
        RobotLlm llm = RobotLlm.builder()
                .textModel("some-custom-deployment")
                .temperature(0.0)
                .topP(0.7)
                .reasoningEffort("LOW")
                .build();

        OpenAiResponsesChatOptions options = service.createResponsesOptions(llm, null, null);

        assertNotNull(options);
        assertNull(options.getTemperature());
        assertNull(options.getTopP());
        assertNull(options.getReasoningEffort());
        assertEquals(SpringAIOpenaiService.ModelCapability.UNKNOWN,
                SpringAIOpenaiService.ModelCapability.of("some-custom-deployment"));
    }

    @Test
    void modelCapabilityClassification() {
        assertEquals(SpringAIOpenaiService.ModelCapability.SAMPLING,
                SpringAIOpenaiService.ModelCapability.of("gpt-4o"));
        assertEquals(SpringAIOpenaiService.ModelCapability.SAMPLING,
                SpringAIOpenaiService.ModelCapability.of("gpt-4o-mini-2024-07-18"));
        assertEquals(SpringAIOpenaiService.ModelCapability.SAMPLING,
                SpringAIOpenaiService.ModelCapability.of("gpt-4.1"));
        assertEquals(SpringAIOpenaiService.ModelCapability.SAMPLING,
                SpringAIOpenaiService.ModelCapability.of("gpt-3.5-turbo"));
        assertEquals(SpringAIOpenaiService.ModelCapability.REASONING,
                SpringAIOpenaiService.ModelCapability.of("o1"));
        assertEquals(SpringAIOpenaiService.ModelCapability.REASONING,
                SpringAIOpenaiService.ModelCapability.of("o3-mini"));
        assertEquals(SpringAIOpenaiService.ModelCapability.REASONING,
                SpringAIOpenaiService.ModelCapability.of("o4-mini"));
        assertEquals(SpringAIOpenaiService.ModelCapability.REASONING,
                SpringAIOpenaiService.ModelCapability.of("gpt-5-mini"));
        assertEquals(SpringAIOpenaiService.ModelCapability.SAMPLING,
                SpringAIOpenaiService.ModelCapability.of("gpt-4o-mini-latest"));
        assertEquals(SpringAIOpenaiService.ModelCapability.UNKNOWN,
                SpringAIOpenaiService.ModelCapability.of("my-finetuned-deployment"));
        // 大小写不敏感
        assertEquals(SpringAIOpenaiService.ModelCapability.SAMPLING,
                SpringAIOpenaiService.ModelCapability.of("GPT-4O"));
        assertEquals(SpringAIOpenaiService.ModelCapability.REASONING,
                SpringAIOpenaiService.ModelCapability.of(" O3-Mini "));
        assertEquals(SpringAIOpenaiService.ModelCapability.UNKNOWN,
                SpringAIOpenaiService.ModelCapability.of(null));
        assertEquals(SpringAIOpenaiService.ModelCapability.UNKNOWN,
                SpringAIOpenaiService.ModelCapability.of("   "));
    }

    @Test
    void createResponsesOptionsOmitsUnknownReasoningEffort() {
        // 用推理模型，确保是"effort 值非法"而非"模型不支持 reasoning"导致被忽略
        RobotLlm llm = RobotLlm.builder()
                .textModel("gpt-5")
                .reasoningEffort("ULTRA")
                .build();

        OpenAiResponsesChatOptions options = service.createResponsesOptions(llm, null, null);

        assertNotNull(options);
        assertNull(options.getReasoningEffort());
    }

    @Test
    void toResponsesReasoningEffortHandlesAllRobotEnumValues() {
        assertEquals("low", SpringAIOpenaiService.toResponsesReasoningEffort("LOW"));
        assertEquals("high", SpringAIOpenaiService.toResponsesReasoningEffort("HIGH"));
        assertEquals("xhigh", SpringAIOpenaiService.toResponsesReasoningEffort("XHIGH"));
        assertEquals("max", SpringAIOpenaiService.toResponsesReasoningEffort("MAX"));
        assertNull(SpringAIOpenaiService.toResponsesReasoningEffort(null));
        assertNull(SpringAIOpenaiService.toResponsesReasoningEffort("  "));
        assertNull(SpringAIOpenaiService.toResponsesReasoningEffort("bogus"));
    }

    // ---------- runtime: real SDK over MockWebServer ----------

    /**
     * 同步链路：服务实际发出的请求打到 {@code /v1/responses}，且 {@code store=false}
     * （Spring AI 2.1.0 ResponsesRequestBuilder 显式写入，升级后若变化需评审）。
     */
    @Test
    void syncShouldPostToResponsesEndpointWithStoreFalse() throws Exception {
        enqueueCompletedResponse("hello");
        stubProvider(responsesProviderAtServer());

        String reply = service.processPromptSync(new Prompt("hi"), robot(null), null);

        assertEquals("hello", reply);
        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(recorded, "service must issue a real Responses request");
        assertEquals("POST", recorded.getMethod());
        assertEquals("/v1/responses", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().string(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("gpt-4o", body.get("model").asText());
        assertTrue(body.has("store"), "request must carry explicit store flag");
        assertEquals(false, body.get("store").asBoolean());
    }

    /**
     * 规划 §5 {@code syncAndStreamingUseResponsesOptions}：同步与 SSE 两条链路送达 ChatModel 的
     * Prompt options 都必须是 {@code OpenAiResponsesChatOptions}。
     *
     * <p>{@code ResponsesRequestBuilder.build} 会把 {@code Prompt.getOptions()} 强转为 Responses options，
     * 若任一链路仍传 Chat Completions options，会在运行时 ClassCastException。这里用 mock ChatModel
     * 分别捕获两条链路实际收到的 Prompt。</p>
     */
    @Test
    void syncAndStreamingShouldDeliverResponsesOptionsPairedWithResponsesModel() {
        // 用一个返回 Responses options 的 ChatModel 替身，捕获 service 真正传入的 Prompt
        AtomicReference<Prompt> syncPrompt = new AtomicReference<>();
        AtomicReference<Prompt> ssePrompt = new AtomicReference<>();
        OpenAiResponsesChatOptions modelDefaults = OpenAiResponsesChatOptions.builder().model("gpt-4o").build();
        ChatModel spyModel = mock(ChatModel.class);
        when(spyModel.getOptions()).thenReturn(modelDefaults);
        when(spyModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            syncPrompt.set(invocation.getArgument(0));
            return new ChatResponse(List.of(new Generation(new AssistantMessage("ok"))));
        });
        when(spyModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            ssePrompt.set(invocation.getArgument(0));
            return reactor.core.publisher.Flux.just(
                    new ChatResponse(List.of(new Generation(new AssistantMessage("ok")))));
        });
        ReflectionTestUtils.setField(service, "responsesModelFactory", spyFactory(spyModel));

        stubProvider(provider("openai", LlmProviderApiStyleEnum.RESPONSES.name()));

        // 同步链路
        service.processPromptSync(new Prompt("hi"), robot(null), null);
        assertThatResponsesOptions(syncPrompt.get());

        // SSE 链路
        SseMessageHelper sseHelper = mock(SseMessageHelper.class);
        doNothing().when(sseHelper).sendStreamStartMessage(any(), any(), any(), anyString());
        doNothing().when(sseHelper).sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(),
                any(), anyString(), anyString());
        ReflectionTestUtils.setField(service, "sseMessageHelper", sseHelper);
        service.processPromptSse(new Prompt("hi"), robot(null), visitorMessage(null),
                MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());
        assertThatResponsesOptions(ssePrompt.get());
    }

    /**
     * 规划 §5 {@code preservesToolContextForVisitorSse}：SSE 链路下访客归属键
     * （orgUid/robotUid/threadUid/messageUid/visitorUid）必须真正到达 ToolCallback 的 ToolContext，
     * 而不只是 options map 里有值。
     *
     * <p>端到端：MockWebServer 先返回一个 function_call，Spring AI 执行本地 ToolCallback 并回传结果，
     * 再返回最终文本；断言 callback 收到的 context。</p>
     */
    @Test
    void sseShouldPassVisitorOwnershipKeysToToolCallback() throws Exception {
        enqueueFunctionCallStreamThenTextStream("lookup_order", "{}", "您的订单已发货");
        stubProvider(responsesProviderAtServer());
        AtomicReference<org.springframework.ai.chat.model.ToolContext> callbackContext = new AtomicReference<>();
        ReflectionTestUtils.setField(service, "robotToolCallbackResolver",
                (com.bytedesk.ai.tool.utils.RobotToolCallbackResolver) requested ->
                        List.of(new CapturingToolCallback("lookup_order", callbackContext)));
        SseMessageHelper sseHelper = mock(SseMessageHelper.class);
        doNothing().when(sseHelper).sendStreamStartMessage(any(), any(), any(), anyString());
        doNothing().when(sseHelper).sendStreamMessage(any(), any(), any(), anyString(), any(), any());
        doNothing().when(sseHelper).sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(),
                any(), anyString(), anyString());
        ReflectionTestUtils.setField(service, "sseMessageHelper", sseHelper);

        MessageProtobuf query = visitorMessage("org/robot/rt_001/visitor_001");
        service.processPromptSse(new Prompt("我的订单到哪了"), robot(List.of("lookup_order")), query,
                MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());

        // SSE 是异步订阅：等待工具回调被触发（MockWebServer 两段响应）
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (callbackContext.get() == null && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        org.springframework.ai.chat.model.ToolContext context = callbackContext.get();
        assertNotNull(context, "tool callback must have been invoked with a ToolContext");
        Map<String, Object> map = context.getContext();
        assertEquals("df_org_uid", map.get("orgUid"));
        assertEquals("rt_001", map.get("robotUid"));
        assertEquals("th_001", map.get("threadUid"));
        assertEquals("msg_001", map.get("messageUid"));
        assertEquals("visitor_001", map.get("visitorUid"));
        // 工具调用链路应真实命中 Responses 端点两次（function_call → 结果回传）
        RecordedRequest first = server.takeRequest(5, TimeUnit.SECONDS);
        RecordedRequest second = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(first);
        assertNotNull(second);
        assertEquals("/v1/responses", first.getUrl().encodedPath());
        assertEquals("/v1/responses", second.getUrl().encodedPath());
        // 回归（2026-12-05 DeepSeek Responses 400 "Tool names must be unique"）：
        // model 默认 options 与 prompt 运行时 options 若各带一份 toolCallbacks，Spring AI 合并时 addAll 拼接，
        // 同一工具会被发送两份。断言真实序列化后的请求体里工具名唯一。
        JsonNode firstBody = MAPPER.readTree(first.getBody().string(java.nio.charset.StandardCharsets.UTF_8));
        java.util.Set<String> toolNames = new java.util.HashSet<>();
        if (firstBody.has("tools")) {
            for (JsonNode tool : firstBody.get("tools")) {
                assertTrue(toolNames.add(tool.path("name").asText()),
                        "tool names must be unique in the Responses request, got: " + firstBody.get("tools"));
            }
        }
        assertEquals(1, toolNames.size(), "exactly one tool must be declared: " + firstBody.get("tools"));
        JsonNode secondBody = MAPPER.readTree(second.getBody().string(java.nio.charset.StandardCharsets.UTF_8));
        // 第二次请求必须把 function_call_output 作为 input item 回传
        assertTrue(secondBody.toString().contains("function_call_output"),
                "second request must carry the function_call_output item");
    }

    /**
     * 规划 §5 {@code extractsResponseUsage}：Responses usage 的 input/output tokens 精确进入
     * {@link TokenUsageHelper} 发布的 {@code LlmTokenUsageEvent}，不得退化为 total 的 30/70 估算。
     *
     * <p>走真实同步链路：MockWebServer 返回带 usage 的 Responses 响应，service 提取用量并发布事件。</p>
     */
    @Test
    void shouldExtractExactInputAndOutputTokensFromResponsesUsage() throws Exception {
        enqueueCompletedResponseWithUsage("hello", 11, 7);
        stubProvider(responsesProviderAtServer());

        String reply = service.processPromptSync(new Prompt("hi"), robot(null), null);

        assertEquals("hello", reply);
        com.bytedesk.ai.springai.event.LlmTokenUsageEvent event = usageEvent.get();
        assertNotNull(event, "token usage event must be published for the sync path");
        assertEquals(11, event.getPromptTokens(), "input_tokens must map to promptTokens exactly");
        assertEquals(7, event.getCompletionTokens(), "output_tokens must map to completionTokens exactly");
        assertTrue(event.isSuccess());
        assertEquals(LlmProviderConstants.OPENAI, event.getAiProvider());
        assertEquals("gpt-4o", event.getAiModelType());
    }

    // ---------- SSE terminal state (规划 2026-12-03 §3.3「异步收尾」「终态与错误」) ----------

    /**
     * 上游 onError（HTTP 401 等）：走统一 SSE 错误链路，<b>不得</b>再发 END，用量以 success=false 记账一次。
     * 注册前 onError 不记账，且 onNext 内异常后 onComplete 仍会发 END。
     */
    @Test
    void sseUpstreamErrorRecordsUsageOnceAndNeverSendsEndAfterwards() throws Exception {
        server.enqueue(new MockResponse.Builder().code(401).build());
        stubProvider(responsesProviderAtServer());
        SseMessageHelper sseHelper = sseHelperSpy();
        TokenUsageHelper usageSpy = org.mockito.Mockito.spy(new TokenUsageHelper(
                mock(org.springframework.context.ApplicationEventPublisher.class)));
        ReflectionTestUtils.setField(service, "tokenUsageHelper", usageSpy);

        service.processPromptSse(new Prompt("hi"), robot(null), visitorMessage(null),
                MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());

        org.mockito.Mockito.verify(sseHelper, org.mockito.Mockito.timeout(5000).times(1))
                .handleSseError(any(Throwable.class), any(), any(), any());
        org.mockito.Mockito.verify(sseHelper, org.mockito.Mockito.never())
                .sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(), any(), anyString(), anyString());
        org.mockito.Mockito.verify(usageSpy, org.mockito.Mockito.timeout(5000).times(1))
                .recordAiTokenUsage(any(), anyString(), anyString(), anyLong(), anyLong(),
                        org.mockito.ArgumentMatchers.eq(false), anyLong());
    }

    /**
     * 多段 delta 在 {@code response.completed} 之前送达，且最终正文不被重复拼接：
     * END 之前应观察到 3 段增量，且 usage 只记一次、END 只发一次。
     */
    @Test
    void sseDeliversIncrementalDeltasBeforeCompletedAndFinalizesOnce() throws Exception {
        enqueueTextDeltaStreamThenCompleted("你", "好", "呀");
        stubProvider(responsesProviderAtServer());
        SseMessageHelper sseHelper = sseHelperSpy();
        List<String> streamed = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        org.mockito.Mockito.doAnswer(invocation -> {
            streamed.add(invocation.getArgument(3));
            return null;
        }).when(sseHelper).sendStreamMessage(any(), any(), any(), anyString(), any(), any());
        TokenUsageHelper usageSpy = org.mockito.Mockito.spy(new TokenUsageHelper(
                mock(org.springframework.context.ApplicationEventPublisher.class)));
        ReflectionTestUtils.setField(service, "tokenUsageHelper", usageSpy);

        service.processPromptSse(new Prompt("hi"), robot(null), visitorMessage(null),
                MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());

        org.mockito.Mockito.verify(sseHelper, org.mockito.Mockito.timeout(5000).times(1))
                .sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(), any(), anyString(), anyString());
        // Spring AI 的 ResponsesStreamAssembler 在 output_item.done / completed 时也会 emit 空文本 ChatResponse
        // （携带 usage/metadata）；SseMessageHelper.sendStreamMessage 对空 content 直接 return，不会到达前端。
        // 这里过滤空串后断言：三段增量在 END 前全部送达，拼接即完整正文，无重复。
        List<String> nonEmpty = streamed.stream().filter(t -> !t.isEmpty()).toList();
        assertEquals(List.of("你", "好", "呀"), nonEmpty, "each delta must be streamed before completion");
        assertEquals("你好呀", String.join("", nonEmpty), "concatenated deltas must equal the final text exactly once");
        org.mockito.Mockito.verify(usageSpy, org.mockito.Mockito.timeout(5000).times(1))
                .recordAiTokenUsage(any(), anyString(), anyString(), org.mockito.ArgumentMatchers.eq(5L),
                        org.mockito.ArgumentMatchers.eq(3L), org.mockito.ArgumentMatchers.eq(true), anyLong());
    }

    /** END 发送后 emitter 完成，上游订阅应被释放，不得再调用工具或发请求。 */
    @Test
    void sseCompletionDisposesUpstreamSubscription() throws Exception {
        enqueueTextDeltaStreamThenCompleted("a", "b");
        stubProvider(responsesProviderAtServer());
        SseMessageHelper sseHelper = sseHelperSpy();
        ReflectionTestUtils.setField(service, "sseMessageHelper", sseHelper);

        SseEmitter emitter = new SseEmitter();
        service.processPromptSse(new Prompt("hi"), robot(null), visitorMessage(null),
                MessageProtobuf.builder().uid("reply").build(), List.of(), emitter);

        org.mockito.Mockito.verify(sseHelper, org.mockito.Mockito.timeout(5000))
                .sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(), any(), anyString(), anyString());
        // 触发 emitter 生命周期回调（真实 END 会 complete()，这里 mock 了 helper，故手动触发）
        emitter.complete();
        RecordedRequest only = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(only);
        assertEquals(1, server.getRequestCount(), "no further upstream request after the stream is finalized");
    }

    // ---------- incomplete terminal status (规划 §3.3「终态与错误」：incomplete 不当作完整成功) ----------

    /**
     * {@code response.incomplete}（如 max_output_tokens 截断）：Spring AI 2.1.0 不抛异常、当普通完成交付，
     * 仅在 metadata 留 {@code openai.responses.status=incomplete}。期望：已流出文本保留、仍发 END、
     * <b>不</b>发 ERROR；用量以 success=false 落账。
     */
    @Test
    void sseIncompleteDeliversPartialTextAndEndButRecordsUnsuccessful() throws Exception {
        enqueueTextDeltaStreamThenIncomplete("截断的前半", "max_output_tokens");
        stubProvider(responsesProviderAtServer());
        SseMessageHelper sseHelper = sseHelperSpy();
        List<String> streamed = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        org.mockito.Mockito.doAnswer(invocation -> {
            streamed.add(invocation.getArgument(3));
            return null;
        }).when(sseHelper).sendStreamMessage(any(), any(), any(), anyString(), any(), any());
        TokenUsageHelper usageSpy = org.mockito.Mockito.spy(new TokenUsageHelper(
                mock(org.springframework.context.ApplicationEventPublisher.class)));
        ReflectionTestUtils.setField(service, "tokenUsageHelper", usageSpy);

        service.processPromptSse(new Prompt("hi"), robot(null), visitorMessage(null),
                MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());

        org.mockito.Mockito.verify(sseHelper, org.mockito.Mockito.timeout(5000).times(1))
                .sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(), any(), anyString(), anyString());
        org.mockito.Mockito.verify(sseHelper, org.mockito.Mockito.never())
                .handleSseError(any(), any(), any(), any());
        assertEquals(List.of("截断的前半"), streamed.stream().filter(t -> !t.isEmpty()).toList(),
                "partial text must still be delivered");
        org.mockito.Mockito.verify(usageSpy, org.mockito.Mockito.timeout(5000).times(1))
                .recordAiTokenUsage(any(), anyString(), anyString(), anyLong(), anyLong(),
                        org.mockito.ArgumentMatchers.eq(false), anyLong());
    }

    /** 同步链路：incomplete 返回已生成文本，但用量记为 unsuccessful。 */
    @Test
    void syncIncompleteReturnsPartialTextButRecordsUnsuccessful() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body("""
                        {"id":"resp_1","object":"response","created_at":1700000000,"model":"gpt-4o",
                         "status":"incomplete","incomplete_details":{"reason":"max_output_tokens"},
                         "output_text":"partial",
                         "output":[{"type":"message","id":"msg_1","status":"completed","role":"assistant",
                           "content":[{"type":"output_text","text":"partial","annotations":[]}]}],
                         "usage":{"input_tokens":3,"output_tokens":5,"total_tokens":8}}
                        """)
                .build());
        stubProvider(responsesProviderAtServer());
        TokenUsageHelper usageSpy = org.mockito.Mockito.spy(new TokenUsageHelper(
                mock(org.springframework.context.ApplicationEventPublisher.class)));
        ReflectionTestUtils.setField(service, "tokenUsageHelper", usageSpy);

        String reply = service.processPromptSync(new Prompt("hi"), robot(null), null);

        assertEquals("partial", reply);
        org.mockito.Mockito.verify(usageSpy, org.mockito.Mockito.times(1))
                .recordAiTokenUsage(any(), anyString(), anyString(), org.mockito.ArgumentMatchers.eq(3L),
                        org.mockito.ArgumentMatchers.eq(5L), org.mockito.ArgumentMatchers.eq(false), anyLong());
    }

    /** completed 与无 metadata 键（Chat Completions）都不得被误判为 incomplete。 */
    @Test
    void completedAndChatCompletionsResponsesAreNotIncomplete() {
        ChatResponse completed = new ChatResponse(List.of(new Generation(new AssistantMessage("x"))),
                org.springframework.ai.chat.metadata.ChatResponseMetadata.builder()
                        .keyValue(SpringAIOpenaiService.METADATA_RESPONSES_STATUS, "completed").build());
        ChatResponse noMetadata = new ChatResponse(List.of(new Generation(new AssistantMessage("x"))));
        ChatResponse incomplete = new ChatResponse(List.of(new Generation(new AssistantMessage("x"))),
                org.springframework.ai.chat.metadata.ChatResponseMetadata.builder()
                        .keyValue(SpringAIOpenaiService.METADATA_RESPONSES_STATUS, "incomplete")
                        .keyValue(SpringAIOpenaiService.METADATA_RESPONSES_INCOMPLETE_REASON, "max_output_tokens")
                        .build());

        assertTrue(SpringAIOpenaiService.isIncompleteResponse(incomplete));
        assertEquals("max_output_tokens", SpringAIOpenaiService.incompleteReason(incomplete));
        assertTrue(!SpringAIOpenaiService.isIncompleteResponse(completed));
        assertTrue(!SpringAIOpenaiService.isIncompleteResponse(noMetadata));
        assertTrue(!SpringAIOpenaiService.isIncompleteResponse(null));
        assertEquals(null, SpringAIOpenaiService.incompleteReason(completed));
    }

    /**
     * 规划 §3.3「用量与观测」：合法的零 usage 必须原样记 0，<b>不得</b>被文本长度估算覆盖
     * （CustomService 有估算兜底，Responses 链路明确不估算）。
     */
    @Test
    void zeroUsageIsRecordedAsZeroNotEstimated() throws Exception {
        enqueueCompletedResponseWithUsage("一段足够长的回答文本，若被估算会产生非零 token", 0, 0);
        stubProvider(responsesProviderAtServer());
        TokenUsageHelper usageSpy = org.mockito.Mockito.spy(new TokenUsageHelper(
                mock(org.springframework.context.ApplicationEventPublisher.class)));
        ReflectionTestUtils.setField(service, "tokenUsageHelper", usageSpy);

        String reply = service.processPromptSync(new Prompt("hi"), robot(null), null);

        assertTrue(reply.length() > 10);
        org.mockito.Mockito.verify(usageSpy, org.mockito.Mockito.times(1))
                .recordAiTokenUsage(any(), anyString(), anyString(), org.mockito.ArgumentMatchers.eq(0L),
                        org.mockito.ArgumentMatchers.eq(0L), org.mockito.ArgumentMatchers.eq(true), anyLong());
    }

    /** 多段 delta 后以 response.incomplete 结束。 */
    private void enqueueTextDeltaStreamThenIncomplete(String text, String reason) throws Exception {
        String events = sse(
                event("response.created",
                        "{\"type\":\"response.created\",\"response\":{\"id\":\"resp_i\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"in_progress\",\"output\":[]}}"),
                event("response.output_item.added",
                        "{\"type\":\"response.output_item.added\",\"output_index\":0,\"item\":{\"type\":\"message\",\"id\":\"msg_i\",\"status\":\"in_progress\",\"role\":\"assistant\",\"content\":[]}}"),
                event("response.output_text.delta",
                        "{\"type\":\"response.output_text.delta\",\"item_id\":\"msg_i\",\"output_index\":0,\"content_index\":0,\"delta\":%s}"
                                .formatted(new ObjectMapper().writeValueAsString(text))),
                event("response.output_item.done",
                        "{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":{\"type\":\"message\",\"id\":\"msg_i\",\"status\":\"incomplete\",\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":%s,\"annotations\":[]}]}}"
                                .formatted(new ObjectMapper().writeValueAsString(text))),
                event("response.incomplete",
                        "{\"type\":\"response.incomplete\",\"response\":{\"id\":\"resp_i\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"incomplete\",\"incomplete_details\":{\"reason\":\"%s\"},\"output\":[],\"usage\":{\"input_tokens\":4,\"output_tokens\":6,\"total_tokens\":10}}}"
                                .formatted(reason)));
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream").body(events).build());
    }

    // ---------- multi-round tool calls (规划 §3.3「工具副作用」) ----------

    /**
     * 两轮连续 function_call：模型先调 A、再调 B、最后给文本。验证 Responses 链路下
     * {@code function_call_output} 多次回传正确，每个工具恰好执行一次（无重复副作用），
     * 上游恰好三次请求，且第二/三次请求体携带前几轮的 output item。
     */
    @Test
    void sseHandlesTwoSequentialToolRoundsExecutingEachToolExactlyOnce() throws Exception {
        enqueueToolRound("call_a", "lookup_order", "{\"n\":1}");
        enqueueToolRound("call_b", "lookup_invoice", "{\"n\":2}");
        enqueueFinalTextStream("两轮工具后的最终答案");
        stubProvider(responsesProviderAtServer());
        java.util.Map<String, AtomicInteger> executions = new java.util.concurrent.ConcurrentHashMap<>();
        ReflectionTestUtils.setField(service, "robotToolCallbackResolver",
                (com.bytedesk.ai.tool.utils.RobotToolCallbackResolver) requested -> List.of(
                        countingCallback("lookup_order", executions),
                        countingCallback("lookup_invoice", executions)));
        SseMessageHelper sseHelper = sseHelperSpy();
        List<String> streamed = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        org.mockito.Mockito.doAnswer(invocation -> {
            streamed.add(invocation.getArgument(3));
            return null;
        }).when(sseHelper).sendStreamMessage(any(), any(), any(), anyString(), any(), any());

        service.processPromptSse(new Prompt("查订单和发票"), robot(List.of("lookup_order", "lookup_invoice")),
                visitorMessage("org/robot/rt_001/visitor_001"),
                MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());

        org.mockito.Mockito.verify(sseHelper, org.mockito.Mockito.timeout(10000))
                .sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(), any(), anyString(), anyString());
        assertEquals(1, executions.getOrDefault("lookup_order", new AtomicInteger()).get(), "tool A executed exactly once");
        assertEquals(1, executions.getOrDefault("lookup_invoice", new AtomicInteger()).get(), "tool B executed exactly once");
        assertEquals(List.of("两轮工具后的最终答案"), streamed.stream().filter(t -> !t.isEmpty()).toList());

        RecordedRequest first = server.takeRequest(5, TimeUnit.SECONDS);
        RecordedRequest second = server.takeRequest(5, TimeUnit.SECONDS);
        RecordedRequest third = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(first);
        assertNotNull(second);
        assertNotNull(third);
        assertEquals(3, server.getRequestCount(), "two tool rounds + final answer = 3 upstream requests");
        String secondBody = second.getBody().string(java.nio.charset.StandardCharsets.UTF_8);
        String thirdBody = third.getBody().string(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(secondBody.contains("function_call_output"), "2nd request carries tool A output");
        assertTrue(thirdBody.contains("function_call_output"), "3rd request carries tool outputs");
        // 第三次请求应同时包含两轮的 function_call（A、B）与其 output，而非仅最后一轮
        assertTrue(thirdBody.contains("lookup_order") && thirdBody.contains("lookup_invoice"),
                "3rd request must carry the full tool history, not just the last round");
    }

    /** 单轮 function_call 事件流（触发本地 ToolCallback 并回传）。 */
    private void enqueueToolRound(String callId, String functionName, String arguments) throws Exception {
        String argsJson = new ObjectMapper().writeValueAsString(arguments);
        String body = sse(
                event("response.created", "{\"type\":\"response.created\",\"response\":{\"id\":\"" + callId
                        + "_resp\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"in_progress\",\"output\":[]}}"),
                event("response.output_item.added",
                        "{\"type\":\"response.output_item.added\",\"output_index\":0,\"item\":{\"type\":\"function_call\",\"id\":\"fc_"
                                + callId + "\",\"call_id\":\"" + callId + "\",\"name\":\"" + functionName
                                + "\",\"arguments\":\"\",\"status\":\"in_progress\"}}"),
                event("response.output_item.done",
                        "{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":{\"type\":\"function_call\",\"id\":\"fc_"
                                + callId + "\",\"call_id\":\"" + callId + "\",\"name\":\"" + functionName + "\",\"arguments\":"
                                + argsJson + ",\"status\":\"completed\"}}"),
                event("response.completed",
                        "{\"type\":\"response.completed\",\"response\":{\"id\":\"" + callId
                                + "_resp\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"completed\",\"output\":[],\"usage\":{\"input_tokens\":2,\"output_tokens\":1,\"total_tokens\":3}}}"));
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/event-stream").body(body).build());
    }

    /** 最终纯文本事件流。 */
    private void enqueueFinalTextStream(String text) throws Exception {
        enqueueTextDeltaStreamThenCompleted(text);
    }

    /** 每次调用递增计数的 ToolCallback。 */
    private static org.springframework.ai.tool.ToolCallback countingCallback(String name,
            java.util.Map<String, AtomicInteger> executions) {
        return new org.springframework.ai.tool.ToolCallback() {
            @Override
            public org.springframework.ai.tool.definition.ToolDefinition getToolDefinition() {
                return org.springframework.ai.tool.definition.ToolDefinition.builder().name(name).description("stub")
                        .inputSchema("{}").build();
            }

            @Override
            public String call(String toolInput) {
                executions.computeIfAbsent(name, k -> new AtomicInteger()).incrementAndGet();
                return "{\"status\":\"ok\"}";
            }

            @Override
            public String call(String toolInput, org.springframework.ai.chat.model.ToolContext toolContext) {
                return call(toolInput);
            }
        };
    }

    private SseMessageHelper sseHelperSpy() {
        SseMessageHelper sseHelper = mock(SseMessageHelper.class);
        doNothing().when(sseHelper).sendStreamStartMessage(any(), any(), any(), anyString());
        doNothing().when(sseHelper).sendStreamMessage(any(), any(), any(), anyString(), any(), any());
        doNothing().when(sseHelper).sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(),
                any(), anyString(), anyString());
        doNothing().when(sseHelper).handleSseError(any(), any(), any(), any());
        ReflectionTestUtils.setField(service, "sseMessageHelper", sseHelper);
        return sseHelper;
    }

    /** 多段 {@code response.output_text.delta} 后再发 {@code response.completed}（带 usage）。 */
    private void enqueueTextDeltaStreamThenCompleted(String... deltas) throws Exception {
        StringBuilder events = new StringBuilder(event("response.created",
                "{\"type\":\"response.created\",\"response\":{\"id\":\"resp_9\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"in_progress\",\"output\":[]}}"));
        events.append(event("response.output_item.added",
                "{\"type\":\"response.output_item.added\",\"output_index\":0,\"item\":{\"type\":\"message\",\"id\":\"msg_9\",\"status\":\"in_progress\",\"role\":\"assistant\",\"content\":[]}}"));
        for (String delta : deltas) {
            events.append(event("response.output_text.delta",
                    "{\"type\":\"response.output_text.delta\",\"item_id\":\"msg_9\",\"output_index\":0,\"content_index\":0,\"delta\":%s}"
                            .formatted(new ObjectMapper().writeValueAsString(delta))));
        }
        String full = String.join("", deltas);
        events.append(event("response.output_item.done",
                "{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":{\"type\":\"message\",\"id\":\"msg_9\",\"status\":\"completed\",\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":%s,\"annotations\":[]}]}}"
                        .formatted(new ObjectMapper().writeValueAsString(full))));
        events.append(event("response.completed",
                "{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_9\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"completed\",\"output\":[],\"usage\":{\"input_tokens\":5,\"output_tokens\":3,\"total_tokens\":8}}}"));
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream").body(events.toString()).build());
    }

    // ---------- helpers ----------

    private Object captureUsage(Object event) {
        if (event instanceof com.bytedesk.ai.springai.event.LlmTokenUsageEvent e) {
            usageEvent.set(e);
        }
        return null;
    }

    private static void assertThatResponsesOptions(Prompt prompt) {
        assertNotNull(prompt, "prompt must reach the ChatModel");
        assertInstanceOf(OpenAiResponsesChatOptions.class, prompt.getOptions(),
                "Prompt options must be OpenAiResponsesChatOptions (ResponsesRequestBuilder casts it)");
    }

    /** 返回固定 ChatModel 的替身工厂。 */
    private static OpenAiResponsesModelFactory spyFactory(ChatModel model) {
        return new OpenAiResponsesModelFactory(
                new FixedProvider<>(ToolCallingManager.builder().build()),
                new FixedProvider<>(ObservationRegistry.NOOP),
                new FixedProvider<>(null)) {
            @Override
            public ChatModel chatModel(LlmProviderEntity provider, OpenAiResponsesChatOptions options) {
                return model;
            }
        };
    }

    private void enqueueCompletedResponse(String text) {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body(responseJson(text, 0, 0))
                .build());
    }

    private void enqueueCompletedResponseWithUsage(String text, int input, int output) {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body(responseJson(text, input, output))
                .build());
    }

    /**
     * 先返回 function_call 事件流，再返回最终文本事件流（模拟 agent loop 的两段流式响应）。
     *
     * <p>SSE 链路发出的请求体为 {@code stream:true}，MockWebServer 必须返回 Responses SSE 事件流
     * （{@code text/event-stream}），单段 JSON 响应不会被 {@code ResponsesStreamAssembler} 消费。</p>
     */
    private void enqueueFunctionCallStreamThenTextStream(String functionName, String arguments, String text)
            throws Exception {
        String callId = "call_1";
        String argsJson = new ObjectMapper().writeValueAsString(arguments);
        // 第一段：模型决定调用工具（output_item.done 携带完整 function_call，触发本地 ToolCallback）
        String first = sse(
                event("response.created", "{\"type\":\"response.created\",\"response\":{\"id\":\"resp_1\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"in_progress\",\"output\":[]}}"),
                event("response.output_item.added",
                        "{\"type\":\"response.output_item.added\",\"output_index\":0,\"item\":{\"type\":\"function_call\",\"id\":\"fc_1\",\"call_id\":\"%s\",\"name\":\"%s\",\"arguments\":\"\",\"status\":\"in_progress\"}}"
                                .formatted(callId, functionName)),
                event("response.output_item.done",
                        "{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":{\"type\":\"function_call\",\"id\":\"fc_1\",\"call_id\":\"%s\",\"name\":\"%s\",\"arguments\":%s,\"status\":\"completed\"}}"
                                .formatted(callId, functionName, argsJson)),
                event("response.completed",
                        "{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_1\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"completed\",\"output\":[],\"usage\":{\"input_tokens\":3,\"output_tokens\":2,\"total_tokens\":5}}}"));
        // 第二段：工具结果回传后，模型给出最终文本
        String second = sse(
                event("response.created", "{\"type\":\"response.created\",\"response\":{\"id\":\"resp_2\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"in_progress\",\"output\":[]}}"),
                event("response.output_item.added",
                        "{\"type\":\"response.output_item.added\",\"output_index\":0,\"item\":{\"type\":\"message\",\"id\":\"msg_1\",\"status\":\"in_progress\",\"role\":\"assistant\",\"content\":[]}}"),
                event("response.output_text.delta",
                        "{\"type\":\"response.output_text.delta\",\"item_id\":\"msg_1\",\"output_index\":0,\"content_index\":0,\"delta\":%s}"
                                .formatted(new ObjectMapper().writeValueAsString(text))),
                event("response.output_item.done",
                        "{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":{\"type\":\"message\",\"id\":\"msg_1\",\"status\":\"completed\",\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":%s,\"annotations\":[]}]}}"
                                .formatted(new ObjectMapper().writeValueAsString(text))),
                event("response.completed",
                        "{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_2\",\"object\":\"response\",\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"completed\",\"output\":[],\"usage\":{\"input_tokens\":4,\"output_tokens\":3,\"total_tokens\":7}}}"));
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream").body(first).build());
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream").body(second).build());
    }

    private static String event(String name, String data) {
        return "event: " + name + "\ndata: " + data + "\n\n";
    }

    private static String sse(String... events) {
        return String.join("", events);
    }

    private static String responseJson(String text, int input, int output) {
        return """
                {"id":"resp_1","object":"response","created_at":1700000000,"model":"gpt-4o",
                 "status":"completed","output_text":"%s",
                 "output":[{"type":"message","id":"msg_1","status":"completed","role":"assistant",
                   "content":[{"type":"output_text","text":"%s","annotations":[]}]}],
                 "usage":{"input_tokens":%d,"output_tokens":%d,"total_tokens":%d}}
                """.formatted(text, text, input, output, input + output);
    }

    /** 指向 MockWebServer 的 Responses 供应商（type=openai, apiStyle=RESPONSES）。 */
    private LlmProviderEntity responsesProviderAtServer() {
        return LlmProviderEntity.builder()
                .uid(PROVIDER_UID)
                .type("openai")
                .baseUrl(server.url("/v1").toString())
                .apiKey("sk-test")
                .apiStyle(LlmProviderApiStyleEnum.RESPONSES.name())
                .build();
    }

    private static RobotProtobuf robot(List<String> tools) {
        return RobotProtobuf.builder()
                .uid("rt_001")
                .orgUid("df_org_uid")
                .llm(RobotLlm.builder()
                        .textProvider("openai")
                        .textProviderUid(PROVIDER_UID)
                        .textModel("gpt-4o")
                        .maxTokens(128)
                        .tools(tools != null ? tools : List.of())
                        .build())
                .build();
    }

    /** 客服 4 段 topic：末段为访客候选标识（visitorUid）。 */
    private static MessageProtobuf visitorMessage(String topic) {
        return MessageProtobuf.builder()
                .uid("msg_001")
                .thread(ThreadProtobuf.builder().uid("th_001").topic(topic).build())
                .build();
    }

    /** 捕获 ToolContext 的 ToolCallback。 */
    record CapturingToolCallback(String name,
            AtomicReference<org.springframework.ai.chat.model.ToolContext> captured)
            implements ToolCallback {

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder().name(name).description("stub").inputSchema("{}").build();
        }

        @Override
        public String call(String toolInput) {
            return "{}";
        }

        @Override
        public String call(String toolInput, org.springframework.ai.chat.model.ToolContext toolContext) {
            captured.set(toolContext);
            return "{\"status\":\"shipped\"}";
        }
    }

    private void stubProvider(LlmProviderEntity entity) {
        org.mockito.Mockito.when(llmProviderRestService.findByUid(PROVIDER_UID)).thenReturn(Optional.of(entity));
    }

    private static RobotLlm llm() {
        return RobotLlm.builder()
                .textProvider("openai")
                .textProviderUid(PROVIDER_UID)
                .textModel("gpt-4o")
                .maxTokens(128)
                .build();
    }

    private static LlmProviderEntity provider(String type, String apiStyle) {
        return LlmProviderEntity.builder()
                .uid(PROVIDER_UID)
                .type(type)
                .baseUrl("https://api.openai.com/v1")
                .apiKey("sk-test")
                .apiStyle(apiStyle != null ? apiStyle : LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name())
                .build();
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
