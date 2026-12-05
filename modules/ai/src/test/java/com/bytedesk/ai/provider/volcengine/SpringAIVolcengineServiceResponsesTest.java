/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 12:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.llm_provider.LlmProviderApiStyleEnum;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.openai.OpenAiResponsesModelFactory;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotProtobuf;
import com.bytedesk.ai.service.ChatTokenUsage;
import com.bytedesk.ai.service.PromptHelper;
import com.bytedesk.ai.service.SseMessageHelper;
import com.bytedesk.ai.service.TokenUsageHelper;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.thread.ThreadProtobuf;

import io.micrometer.observation.ObservationRegistry;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * {@link SpringAIVolcengineService} 的 Responses 链路端到端回归（同包：需调用 protected 的
 * {@code processPromptSse}）。
 *
 * <p>2026-12-05 真实火山方舟 Responses 验收：Chat Completions 正常，切到 Responses 后每段增量正常送达，
 * 但终态抛 {@code OpenAIInvalidDataException: `annotations` is not set}，token 用量记为 0。根因：方舟
 * {@code response.completed} 的 {@code output_text} 省略了 OpenAI 规范里<b>必填</b>的 {@code annotations}，
 * 而 Spring AI 2.1.0 {@code ResponsesItemMapper.reportedValues} 无条件读取它。修复在
 * {@code OpenAiResponsesModelFactory} 装饰的 SDK client 上补齐缺失字段
 * （{@code ResponsesOutputNormalizer}），本用例走真实 SSE 订阅验证修复在方舟 service 链路上生效。</p>
 */
class SpringAIVolcengineServiceResponsesTest {

    private static final String UID = "prov_volc_resp_001";

    private MockWebServer server;

    private LlmProviderRestService llmProviderRestService;

    private SpringAIVolcengineService service;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        llmProviderRestService = mock(LlmProviderRestService.class);
        OpenAiResponsesModelFactory factory = new OpenAiResponsesModelFactory(
                new FixedProvider<>(ToolCallingManager.builder().build()),
                new FixedProvider<>(ObservationRegistry.NOOP),
                new FixedProvider<>(null));
        service = new SpringAIVolcengineService(llmProviderRestService, new FixedProvider<>(null),
                tokenUsageHelper(), new FixedProvider<>(ObservationRegistry.NOOP),
                "", "https://ark.cn-beijing.volces.com/api/v3", factory);
        ReflectionTestUtils.setField(service, "promptHelper",
                new PromptHelper(mock(com.bytedesk.core.message.MessageRestService.class)));
        ReflectionTestUtils.setField(service, "robotToolCallbackResolver",
                (com.bytedesk.ai.tool.utils.RobotToolCallbackResolver) requested -> List.of());
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    /**
     * 复现用户真实现场：方舟 {@code response.completed} 的 {@code output_text} 无 {@code annotations}。
     * 修复前：增量送达后终态抛错、走 {@code handleSseError}、用量 0。
     * 修复后：流正常结束、只发 END 不发 ERROR、用量来自终态 {@code usage}。
     */
    @Test
    void sseShouldCompleteWithoutErrorWhenTerminalOutputTextLacksAnnotations() throws Exception {
        enqueueVolcengineStream("你好，有什么可以帮忙", 12, 7);
        // 已保存的 baseUrl 为方舟根地址（不带 /api/v3）：Responses 须补全版本段
        stub(provider(server.url("").toString(), LlmProviderApiStyleEnum.RESPONSES.name()));

        TokenUsageHelper usageSpy = tokenUsageHelper();
        ReflectionTestUtils.setField(service, "tokenUsageHelper", usageSpy);
        SseMessageHelper sseHelper = sseHelperSpy();

        service.processPromptSse(new Prompt("你好"), robot(false),
                visitorMessage(), MessageProtobuf.builder().uid("reply").build(), List.of(), new SseEmitter());

        verify(sseHelper, timeout(5000).times(1)).sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(),
                anyLong(), any(), anyString(), anyString());
        verify(sseHelper, never()).handleSseError(any(), any(), any(), any());
        // 终态 usage 必须真正被记账（修复前因终态抛错，这里恒为 0/0/0 且 success=false）
        verify(usageSpy, timeout(5000).times(1)).recordAiTokenUsage(any(), eq("volcengine"), anyString(),
                eq(12L), eq(7L), eq(true), anyLong());

        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(recorded, "request must reach the Ark Responses endpoint");
        assertEquals("/api/v3/responses", recorded.getUrl().encodedPath(),
                "Ark Responses shares /api/v3 with chat completions; SDK appends /responses");
        assertEquals("Bearer ark-test", recorded.getHeaders().get("Authorization"));
    }

    /** 回归保护：apiStyle=CHAT_COMPLETIONS 仍走方舟原生 /chat/completions，不受 Responses 分支影响。 */
    @Test
    void chatCompletionsStillUsesNativeEndpoint() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body("""
                        {"id":"chatcmpl-1","object":"chat.completion","created_at":1700000000,"model":"doubao-seed-1-6-250615",
                         "choices":[{"index":0,"message":{"role":"assistant","content":"hello"},"finish_reason":"stop"}],
                         "usage":{"prompt_tokens":1,"completion_tokens":1,"total_tokens":2}}
                        """)
                .build());
        stub(provider(server.url("/api/v3").toString(), LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name()));

        String reply = ReflectionTestUtils.invokeMethod(service, "processPromptSync",
                new Prompt("hi"), robot(false), (MessageProtobuf) null);

        assertEquals("hello", reply);
        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(recorded);
        assertEquals("/api/v3/chat/completions", recorded.getUrl().encodedPath());
    }

    // ---------- helpers ----------

    /**
     * 方舟形态的完整 SSE 流：{@code output_item.added} → {@code output_text.delta} →
     * <b>{@code output_item.done}</b> → {@code response.completed}。其中 {@code output_item.done} 的 item
     * 与终态的 {@code output_text} 都只有 text、无 annotations——真实流两者都会出现，
     * Spring AI 终态 chunk 优先使用 {@code output_item.done} 累积的 item。
     */
    private void enqueueVolcengineStream(String text, int input, int output) {
        String outputTextNoAnnotations = "{\"type\":\"output_text\",\"text\":\"" + text + "\"}";
        String body = event("response.created",
                "{\"type\":\"response.created\",\"response\":{\"id\":\"resp_volc\",\"object\":\"response\","
                        + "\"created_at\":1700000000,\"model\":\"doubao-seed-1-6-250615\",\"status\":\"in_progress\","
                        + "\"output\":[]}}")
                + event("response.output_item.added",
                        "{\"type\":\"response.output_item.added\",\"output_index\":0,\"item\":{\"type\":\"message\","
                                + "\"id\":\"msg_1\",\"status\":\"in_progress\",\"role\":\"assistant\",\"content\":[]}}")
                + event("response.output_text.delta",
                        "{\"type\":\"response.output_text.delta\",\"item_id\":\"msg_1\",\"output_index\":0,"
                                + "\"content_index\":0,\"delta\":\"" + text + "\"}")
                + event("response.output_item.done",
                        "{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":{\"type\":\"message\","
                                + "\"id\":\"msg_1\",\"status\":\"completed\",\"role\":\"assistant\",\"content\":["
                                + outputTextNoAnnotations + "]}}")
                + event("response.completed",
                        "{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_volc\",\"object\":\"response\","
                                + "\"created_at\":1700000000,\"model\":\"doubao-seed-1-6-250615\",\"status\":\"completed\","
                                + "\"output\":[{\"type\":\"message\",\"id\":\"msg_1\",\"status\":\"completed\","
                                + "\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":\"" + text + "\"}]}],"
                                + "\"usage\":{\"input_tokens\":" + input + ",\"output_tokens\":" + output
                                + ",\"total_tokens\":" + (input + output) + "}}}");
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream")
                .body(body)
                .build());
    }

    private static String event(String name, String data) {
        return "event: " + name + "\ndata: " + data + "\n\n";
    }

    /** 用量 spy：从真实 ChatResponse 读取 usage（无 usage 时返回零用量，贴近真实 helper）。 */
    private static TokenUsageHelper tokenUsageHelper() {
        TokenUsageHelper helper = mock(TokenUsageHelper.class);
        when(helper.extractTokenUsage(any())).thenAnswer(invocation -> {
            org.springframework.ai.chat.model.ChatResponse response = invocation.getArgument(0);
            if (response == null || response.getMetadata() == null || response.getMetadata().getUsage() == null) {
                return new ChatTokenUsage(0, 0, 0);
            }
            var usage = response.getMetadata().getUsage();
            return new ChatTokenUsage(usage.getPromptTokens(), usage.getCompletionTokens(), usage.getTotalTokens());
        });
        return helper;
    }

    private SseMessageHelper sseHelperSpy() {
        SseMessageHelper sseMessageHelper = mock(SseMessageHelper.class);
        doNothing().when(sseMessageHelper).sendStreamStartMessage(any(), any(), any(), anyString());
        doNothing().when(sseMessageHelper).sendStreamMessage(any(), any(), any(), anyString(), any(), any());
        doNothing().when(sseMessageHelper).sendStreamEndMessage(any(), any(), any(), anyLong(), anyLong(), anyLong(),
                any(), anyString(), anyString());
        doNothing().when(sseMessageHelper).handleSseError(any(), any(), any(), any());
        ReflectionTestUtils.setField(service, "sseMessageHelper", sseMessageHelper);
        return sseMessageHelper;
    }

    private void stub(LlmProviderEntity entity) {
        when(llmProviderRestService.findByUid(UID)).thenReturn(Optional.of(entity));
    }

    private static LlmProviderEntity provider(String baseUrl, String apiStyle) {
        return LlmProviderEntity.builder()
                .uid(UID)
                .type("volcengine")
                .baseUrl(baseUrl)
                .apiKey("ark-test")
                .apiStyle(apiStyle)
                .build();
    }

    private static RobotProtobuf robot(boolean withTool) {
        return RobotProtobuf.builder()
                .uid("rt_001")
                .orgUid("df_org_uid")
                .llm(RobotLlm.builder()
                        .textProvider("volcengine")
                        .textProviderUid(UID)
                        .textModel("doubao-seed-1-6-250615")
                        .enabled(true)
                        .tools(withTool ? List.of("lookup_order") : List.of())
                        .build())
                .build();
    }

    private static MessageProtobuf visitorMessage() {
        return MessageProtobuf.builder()
                .uid("msg_001")
                .thread(ThreadProtobuf.builder().uid("th_001").topic("org/robot/rt_001/visitor_001").build())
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
