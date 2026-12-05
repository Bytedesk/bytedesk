package com.bytedesk.ai.provider.aliyun.dashscope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.aliyun.dashscope.chat.DashScopeChatOptions;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotProtobuf;
import com.bytedesk.ai.service.ChatTokenUsage;
import com.bytedesk.ai.service.SseMessageHelper;
import com.bytedesk.ai.service.TokenUsageHelper;
import com.bytedesk.ai.tool.utils.RobotToolCallbackResolver;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.thread.ThreadProtobuf;

import reactor.core.publisher.Flux;

/**
 * DashScope SSE 链路的访客身份 toolContext 回归测试。
 *
 * <p>受控订单/物流工具（{@code OrderTools.requireScope}）依赖 toolContext 中的
 * {@code orgUid/visitorUid/threadUid} 判定作用域。历史缺陷：{@code processPromptSse} 直接把裸
 * {@code prompt} 交给 {@code createChatClient/invokePromptStream}，options 从未随请求传入，
 * 工具回调与上下文在 SSE 链路整体丢失（同步链路正常）。本测试断言 SSE 链路下真正到达
 * ChatModel 的 options 携带完整归属键。</p>
 */
class DashscopeServiceToolContextTest {

    private static final String ORG_UID = "df_org_uid";

    private static final String ROBOT_UID = "ds_rt_uid";

    private static final String THREAD_UID = "th_visitor_001";

    private static final String MESSAGE_UID = "msg_001";

    private static final String VISITOR_UID = "visitor_001";

    private final AtomicReference<Prompt> capturedPrompt = new AtomicReference<>();

    private DashscopeService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        // 真实 helper 对无 usage 的响应返回零用量实例，mock 同样返回非 null 以贴近真实行为
        TokenUsageHelper tokenUsageHelper = mock(TokenUsageHelper.class);
        org.mockito.Mockito.when(tokenUsageHelper.extractTokenUsage(any()))
                .thenReturn(new ChatTokenUsage(0, 0, 0));

        ChatModel spyModel = mock(ChatModel.class);
        // 真实 DashScopeChatModel.getOptions() 恒返回 defaultOptions；ChatClient 合并时会调用 getOptions().mutate()
        org.mockito.Mockito.when(spyModel.getOptions())
                .thenReturn(DashScopeChatOptions.builder().model("qwen-plus").build());
        org.mockito.Mockito.when(spyModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            capturedPrompt.set(invocation.getArgument(0));
            return Flux.just(new ChatResponse(List.of(new Generation(
                    new org.springframework.ai.chat.messages.AssistantMessage("ok")))));
        });
        ObjectProvider<ChatModel> modelProvider = mock(ObjectProvider.class);
        org.mockito.Mockito.when(modelProvider.getIfAvailable()).thenReturn(spyModel);

        service = new DashscopeService(null, tokenUsageHelper, modelProvider, mock(ObjectProvider.class), "", "",
                mock(com.bytedesk.ai.provider.openai.OpenAiResponsesModelFactory.class));

        SseMessageHelper sseHelper = mock(SseMessageHelper.class);
        // sendStreamMessage 等其余方法由 mock 默认 no-op，无需逐个 stub
        doNothing().when(sseHelper).sendStreamStartMessage(any(), any(), any(), anyString());
        doNothing().when(sseHelper).sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(),
                any(), anyString(), anyString());
        ReflectionTestUtils.setField(service, "sseMessageHelper", sseHelper);
        ReflectionTestUtils.setField(service, "robotToolCallbackResolver",
                (RobotToolCallbackResolver) requested -> List.of(new StubToolCallback("order_query_my_orders")));
    }

    @Test
    void sseShouldCarryVisitorOwnershipKeysIntoModelOptions() {
        MessageProtobuf query = MessageProtobuf.builder()
                .uid(MESSAGE_UID)
                .thread(ThreadProtobuf.builder().uid(THREAD_UID)
                        .topic("org/robot/" + ROBOT_UID + "/" + VISITOR_UID).build())
                .build();

        service.processPromptSse(new Prompt("查询我的订单"), robot(), query,
                MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());

        Prompt sent = capturedPrompt.get();
        assertThat(sent).isNotNull();
        assertThat(sent.getOptions()).isInstanceOf(DashScopeChatOptions.class);

        DashScopeChatOptions options = (DashScopeChatOptions) sent.getOptions();
        assertThat(options.getToolCallbacks())
                .extracting(c -> c.getToolDefinition().name())
                .containsExactly("order_query_my_orders");
        Map<String, Object> context = options.getToolContext();
        assertThat(context)
                .containsEntry("orgUid", ORG_UID)
                .containsEntry("robotUid", ROBOT_UID)
                .containsEntry("threadUid", THREAD_UID)
                .containsEntry("messageUid", MESSAGE_UID)
                .containsEntry("visitorUid", VISITOR_UID);
    }

    @Test
    void sseShouldNotInferVisitorUidForAdminTopicButStillCarryOrgAndThread() {
        MessageProtobuf query = MessageProtobuf.builder()
                .uid(MESSAGE_UID)
                .thread(ThreadProtobuf.builder().uid(THREAD_UID)
                        .topic("org/robot/" + ROBOT_UID + "/member_1/abc123").build())
                .build();

        service.processPromptSse(new Prompt("hi"), robot(), query,
                MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());

        Map<String, Object> context = ((DashScopeChatOptions) capturedPrompt.get().getOptions()).getToolContext();
        assertThat(context)
                .containsEntry("orgUid", ORG_UID)
                .containsEntry("threadUid", THREAD_UID)
                .doesNotContainKey("visitorUid");
    }

    private static RobotProtobuf robot() {
        return RobotProtobuf.builder()
                .uid(ROBOT_UID)
                .orgUid(ORG_UID)
                .llm(RobotLlm.builder()
                        .textProvider("dashscope")
                        .textModel("qwen-plus")
                        .tools(List.of("order_query_my_orders"))
                        .build())
                .build();
    }

    record StubToolCallback(String name) implements org.springframework.ai.tool.ToolCallback {

        @Override
        public org.springframework.ai.tool.definition.ToolDefinition getToolDefinition() {
            return org.springframework.ai.tool.definition.ToolDefinition.builder()
                    .name(name).description("stub").inputSchema("{}").build();
        }

        @Override
        public String call(String toolInput) {
            return "{}";
        }

        @Override
        public String call(String toolInput, org.springframework.ai.chat.model.ToolContext toolContext) {
            return "{}";
        }
    }
}
