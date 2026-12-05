/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 * 联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.responses.OpenAiResponsesChatModel;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.client.RestClient;


import com.bytedesk.ai.llm_provider.LlmProviderApiStyleEnum;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.aliyun.dashscope.DashscopeService;
import com.bytedesk.ai.provider.deepseek.SpringAIDeepseekService;
import com.bytedesk.ai.provider.openai.OpenAiResponsesModelFactory;
import com.bytedesk.ai.provider.openai.ResponsesApiStyleSupport;
import com.bytedesk.ai.provider.volcengine.SpringAIVolcengineService;
import com.bytedesk.ai.provider.zhipuai.ZhipuaiService;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.service.TokenUsageHelper;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;

import io.micrometer.observation.ObservationRegistry;

/**
 * 多厂商 Responses 分流回归（2026-12-05：apiStyle=RESPONSES 对所有 provider 类型开放）。
 *
 * <p>智谱 / DeepSeek / 火山方舟 / 阿里云百炼 均以 OpenAI 兼容形式提供 Responses 端点。四家 service
 * 在供应商 {@code apiStyle=RESPONSES} 时必须把 ChatModel 与 Prompt options <b>成对</b>切换到 Responses 类型，
 * 且 baseUrl 按各厂商版本段归一化（SDK 在 baseUrl 后追加 {@code /responses}）。默认 {@code CHAT_COMPLETIONS}
 * 保持各自原生 ChatModel，不受影响。</p>
 *
 * <p>通过反射调用各 service 的包私有 {@code create*Request} 以断言"模型 + options"对；各厂商原生
 * ChatModel 的构造依赖（RestClient / ArkServiceFactory 等）在 Responses 分支不会被触碰，因此传 mock/null 即可。</p>
 */
class ProviderResponsesApiStyleTest {

    private static final String UID = "prov_resp_001";

    private LlmProviderRestService llmProviderRestService;

    private OpenAiResponsesModelFactory responsesModelFactory;

    @BeforeEach
    void setUp() {
        llmProviderRestService = mock(LlmProviderRestService.class);
        responsesModelFactory = new OpenAiResponsesModelFactory(
                new FixedProvider<>(ToolCallingManager.builder().build()),
                new FixedProvider<>(ObservationRegistry.NOOP),
                new FixedProvider<>(null));
    }

    // ---------- routing: RESPONSES → Responses model + options, type-aware baseUrl ----------

    @ParameterizedTest(name = "{0}: {1} -> {2}")
    @CsvSource({
        "zhipuai,     https://open.bigmodel.cn/api/paas/v4, https://open.bigmodel.cn/api/v1",
        "zhipuai,     https://open.bigmodel.cn/api/paas,    https://open.bigmodel.cn/api/v1",
        "zhipuai,     https://open.bigmodel.cn,             https://open.bigmodel.cn/api/v1",
        "deepseek,    https://api.deepseek.com/v1,          https://api.deepseek.com",
        "deepseek,    https://api.deepseek.com,             https://api.deepseek.com",
        "volcengine,  https://ark.cn-beijing.volces.com,    https://ark.cn-beijing.volces.com/api/v3",
        "volcengine,  https://ark.cn-beijing.volces.com/api/v3, https://ark.cn-beijing.volces.com/api/v3",
        // 百炼：Responses 在 /compatible-mode/v1（官方文档）；/api/v1 是对话补全、/api/v2 是早期错误假设
        "dashscope,   https://dashscope.aliyuncs.com/api/v1, https://dashscope.aliyuncs.com/compatible-mode/v1",
        "dashscope,   https://dashscope.aliyuncs.com,        https://dashscope.aliyuncs.com/compatible-mode/v1",
        "dashscope,   https://dashscope.aliyuncs.com/api/v2, https://dashscope.aliyuncs.com/compatible-mode/v1",
        "dashscope,   https://dashscope.aliyuncs.com/api/v2/apps/protocols/compatible-mode/v1, https://dashscope.aliyuncs.com/compatible-mode/v1",
        "dashscope,   https://dashscope.aliyuncs.com/compatible-mode/v1, https://dashscope.aliyuncs.com/compatible-mode/v1",
        "dashscope,   https://dashscope.aliyuncs.com/compatible-mode/v1/responses, https://dashscope.aliyuncs.com/compatible-mode/v1",
        "dashscope,   https://ws-abc.cn-beijing.maas.aliyuncs.com/compatible-mode/v1, https://ws-abc.cn-beijing.maas.aliyuncs.com/compatible-mode/v1",
    })
    void responsesProviderIsRoutedToResponsesModelWithTypeAwareBaseUrl(String type, String saved, String expected)
            throws Exception {
        LlmProviderEntity provider = provider(type, saved, LlmProviderApiStyleEnum.RESPONSES.name());
        stub(provider);

        Object request = createRequest(type);

        ChatModel model = (ChatModel) readField(request, "model");
        ChatOptions options = (ChatOptions) readField(request, "options");
        // 工厂返回引用计数包装（包私有类型），用反射取其委托对象断言为 Responses 模型
        Object delegate = invokeDelegate(model);
        assertInstanceOf(OpenAiResponsesChatModel.class, delegate, type + " must use Responses model");
        assertInstanceOf(OpenAiResponsesChatOptions.class, options, type + " must pair Responses options");
        assertEquals(expected, ((OpenAiResponsesChatOptions) options).getBaseUrl(), type + " baseUrl normalization");
        assertEquals("sk-test", ((OpenAiResponsesChatOptions) options).getApiKey());
        assertEquals("test-model", ((OpenAiResponsesChatOptions) options).getModel());
    }

    // ---------- default apiStyle keeps each provider's native Chat Completions path ----------

    @ParameterizedTest(name = "{0}")
    @CsvSource({ "zhipuai", "deepseek", "volcengine", "dashscope" })
    void chatCompletionsProviderKeepsNativeOptions(String type) throws Exception {
        stub(provider(type, "https://example.invalid", LlmProviderApiStyleEnum.CHAT_COMPLETIONS.name()));

        Object request = createRequest(type);

        ChatOptions options = (ChatOptions) readField(request, "options");
        assertNotNull(options, type + " must still build native options");
        String optionsClass = options.getClass().getSimpleName();
        switch (type) {
            case "zhipuai" -> assertEquals("ZhipuaiChatOptions", optionsClass);
            case "deepseek" -> assertEquals("DeepSeekChatOptions", optionsClass);
            case "volcengine" -> assertEquals("ArkChatOptions", optionsClass);
            case "dashscope" -> assertEquals("DashScopeChatOptions", optionsClass);
            default -> throw new IllegalArgumentException(type);
        }
    }

    // ---------- guard: empty API key must not silently fall back ----------

    @ParameterizedTest(name = "{0}")
    @CsvSource({ "zhipuai", "deepseek", "volcengine", "dashscope" })
    void responsesWithBlankApiKeyIsRejectedInsteadOfFallingBack(String type) throws Exception {
        LlmProviderEntity provider = provider(type, "https://example.invalid",
                LlmProviderApiStyleEnum.RESPONSES.name());
        provider.setApiKey("   ");
        stub(provider);

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> createRequest(type));

        assertTrue(e.getMessage().contains("apiStyle=RESPONSES"), e.getMessage());
        assertTrue(e.getMessage().contains("API key"), e.getMessage());
    }

    // ---------- provider missing keeps existing chat-completions fallback ----------

    @ParameterizedTest(name = "{0}")
    @CsvSource({ "zhipuai", "deepseek", "volcengine", "dashscope" })
    void missingProviderRecordFallsBackToNativeDefaultModel(String type) throws Exception {
        when(llmProviderRestService.findByUid(UID)).thenReturn(Optional.empty());

        Object request = createRequest(type);

        // 无 provider 记录时无法得知协议：保持既有 Chat Completions 回退语义（model 可能为 null，由各 service 自行处理）
        ChatOptions options = (ChatOptions) readField(request, "options");
        assertTrue(options == null || !(options instanceof OpenAiResponsesChatOptions),
                "missing provider must not be routed to Responses");
    }

    // ---------- ResponsesApiStyleSupport baseUrl unit ----------

    @Test
    void openAiBaseUrlNormalizationIsPreserved() {
        assertEquals("https://api.openai.com/v1", ResponsesApiStyleSupport.resolveOpenAiResponsesBaseUrl(null));
        assertEquals("https://api.openai.com/v1", ResponsesApiStyleSupport.resolveOpenAiResponsesBaseUrl("https://api.openai.com"));
        assertEquals("https://api.openai.com/v1", ResponsesApiStyleSupport.resolveOpenAiResponsesBaseUrl("https://api.openai.com/v1/"));
        assertEquals("https://proxy/openai", ResponsesApiStyleSupport.resolveOpenAiResponsesBaseUrl("https://proxy/openai/"));
    }

    @Test
    void unknownProviderTypeFallsBackToOpenAiNormalization() {
        assertEquals("https://api.openai.com/v1", ResponsesApiStyleSupport.resolveResponsesBaseUrl("custom", ""));
        assertEquals("https://proxy/openai", ResponsesApiStyleSupport.resolveResponsesBaseUrl("aliyun_openai", "https://proxy/openai/"));
    }

    // ---------- helpers ----------

    private void stub(LlmProviderEntity provider) {
        when(llmProviderRestService.findByUid(UID)).thenReturn(Optional.of(provider));
    }

    private Object createRequest(String type) throws Exception {
        RobotLlm llm = RobotLlm.builder()
                .textProvider(type)
                .textProviderUid(UID)
                .textModel("test-model")
                .maxTokens(64)
                .build();
        Object service = switch (type) {
            case "zhipuai" -> newZhipuaiService();
            case "deepseek" -> newDeepseekService();
            case "volcengine" -> newVolcengineService();
            case "dashscope" -> newDashscopeService();
            default -> throw new IllegalArgumentException(type);
        };
        String method = switch (type) {
            case "zhipuai" -> "createZhipuaiRequest";
            case "deepseek" -> "createDeepseekRequest";
            case "volcengine" -> "createVolcengineRequest";
            case "dashscope" -> "createDashscopeRequest";
            default -> throw new IllegalArgumentException(type);
        };
        var m = service.getClass().getDeclaredMethod(method, RobotLlm.class,
                com.bytedesk.ai.robot.RobotProtobuf.class,
                com.bytedesk.core.message.MessageProtobuf.class);
        m.setAccessible(true);
        try {
            return m.invoke(service, llm, null, null);
        } catch (java.lang.reflect.InvocationTargetException e) {
            // 反射调用会把 service 抛出的异常包一层；解包后原样抛出，断言才能命中真实类型
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw e;
        }
    }

    /** 返回 null 的 ObjectProvider：各 service 的构造函数会调用 getIfAvailable()，不能直接传 null。 */
    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return (ObjectProvider<T>) new FixedProvider<>(null);
    }

    private ZhipuaiService newZhipuaiService() {
        return new ZhipuaiService(emptyProvider(), emptyProvider(), emptyProvider(), llmProviderRestService,
                mock(TokenUsageHelper.class), mock(com.bytedesk.ai.provider.zhipuai.ZhipuaiHttpClientFactory.class),
                responsesModelFactory);
    }

    private SpringAIDeepseekService newDeepseekService() {
        return new SpringAIDeepseekService(llmProviderRestService, emptyProvider(),
                mock(TokenUsageHelper.class), RestClient.builder(),
                new AcceptEncodingIdentityRestClientCustomizer(new org.springframework.mock.env.MockEnvironment()),
                responsesModelFactory);
    }

    private SpringAIVolcengineService newVolcengineService() {
        return new SpringAIVolcengineService(llmProviderRestService, emptyProvider(),
                mock(TokenUsageHelper.class), emptyProvider(), "", "", responsesModelFactory);
    }

    private DashscopeService newDashscopeService() {
        return new DashscopeService(llmProviderRestService, mock(TokenUsageHelper.class), emptyProvider(),
                emptyProvider(), "", "", responsesModelFactory);
    }

    private static LlmProviderEntity provider(String type, String baseUrl, String apiStyle) {
        return LlmProviderEntity.builder()
                .uid(UID)
                .type(type)
                .baseUrl(baseUrl)
                .apiKey("sk-test")
                .apiStyle(apiStyle)
                .build();
    }

    /** 取 {@code OpenAiResponsesModelFactory.RefCountedChatModel#delegate()}（包私有，反射调用）。 */
    private static Object invokeDelegate(ChatModel model) {
        try {
            var m = model.getClass().getDeclaredMethod("delegate");
            m.setAccessible(true);
            return m.invoke(model);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("model is not the Responses ref-counted wrapper: " + model.getClass(), e);
        }
    }

    private static Object readField(Object record, String name) {
        try {
            var f = record.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(record);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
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
