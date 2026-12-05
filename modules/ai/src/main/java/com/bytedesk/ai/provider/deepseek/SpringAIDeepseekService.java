/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-02-28 11:44:03
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-25 07:52:39
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 * 
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.provider.deepseek;

import java.util.List;
import java.util.Optional;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.openai.OpenAiResponsesModelFactory;
import com.bytedesk.ai.provider.openai.ResponsesApiStyleSupport;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotProtobuf;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.bytedesk.ai.service.BaseSpringAIService;
import com.bytedesk.ai.service.ChatTokenUsage;
import com.bytedesk.ai.service.TokenUsageHelper;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.llm.LlmDefaults;
import com.bytedesk.core.llm.LlmProviderConstants;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.message.content.RobotContent;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class SpringAIDeepseekService extends BaseSpringAIService {

    public SpringAIDeepseekService(
            LlmProviderRestService llmProviderRestService,
            @Qualifier("deepseekChatModel") ObjectProvider<DeepSeekChatModel> defaultChatModelProvider,
            TokenUsageHelper tokenUsageHelper,
            RestClient.Builder restClientBuilder,
            AcceptEncodingIdentityRestClientCustomizer acceptEncodingIdentityRestClientCustomizer,
            OpenAiResponsesModelFactory responsesModelFactory) {
        this.llmProviderRestService = llmProviderRestService;
        this.defaultChatModel = defaultChatModelProvider.getIfAvailable();
        this.tokenUsageHelper = tokenUsageHelper;
        this.restClientBuilder = restClientBuilder;
        this.acceptEncodingIdentityRestClientCustomizer = acceptEncodingIdentityRestClientCustomizer;
        this.responsesModelFactory = responsesModelFactory;
    }

    private final LlmProviderRestService llmProviderRestService;

    private final DeepSeekChatModel defaultChatModel;

    private final TokenUsageHelper tokenUsageHelper;

    private final RestClient.Builder restClientBuilder;

    private final AcceptEncodingIdentityRestClientCustomizer acceptEncodingIdentityRestClientCustomizer;

    /** Responses 链路：供应商 {@code apiStyle=RESPONSES} 时复用 OpenAI Responses SDK client 工厂。 */
    private final OpenAiResponsesModelFactory responsesModelFactory;

    /**
     * 请求级 ChatModel + ChatOptions 对：二者必须来自同一 API 风格（Responses / Chat Completions），
     * 保证模型与 Prompt options 类型匹配。
     */
    record DeepseekRequest(ChatModel model, ChatOptions options) {
    }

    /**
     * 构造请求级 ChatModel + ChatOptions（按 apiStyle 成对分流）。
     *
     * <p>Responses：DeepSeek Responses API 以 OpenAI 兼容形式实现，端点为根路径 {@code /responses}
     * （无版本段），baseUrl 归一化见 {@link ResponsesApiStyleSupport#resolveResponsesBaseUrl}；
     * API Key 为空时<b>不回退</b>默认模型（默认模型指向另一套连接配置）。
     * provider 缺失时无法得知其协议，保持既有回退语义（走 Chat Completions 默认模型）。</p>
     *
     * @throws IllegalStateException apiStyle=RESPONSES 但 API Key 为空，或库内 apiStyle 非法
     */
    private DeepseekRequest createDeepseekRequest(RobotLlm llm, RobotProtobuf robot,
            MessageProtobuf messageProtobufQuery) {
        Optional<LlmProviderEntity> llmProviderOptional = llm != null && llm.getTextProviderUid() != null
                ? llmProviderRestService.findByUid(llm.getTextProviderUid()) : Optional.empty();
        if (llmProviderOptional.isPresent() && ResponsesApiStyleSupport.isResponses(llmProviderOptional.get())) {
            return createResponsesRequest(llmProviderOptional.get(), llm, robot, messageProtobufQuery);
        }
        DeepSeekChatModel chatModel = createDeepseekChatModel(llm);
        DeepSeekChatOptions options = createDeepseekOptions(llm, robot, messageProtobufQuery);
        return new DeepseekRequest(chatModel, options);
    }

    /** Responses 链路：options 写入连接信息后，client 由工厂按供应商复用。 */
    private DeepseekRequest createResponsesRequest(LlmProviderEntity provider, RobotLlm llm, RobotProtobuf robot,
            MessageProtobuf messageProtobufQuery) {
        if (!StringUtils.hasText(provider.getApiKey())) {
            throw new IllegalStateException("Provider " + provider.getUid()
                    + " has apiStyle=RESPONSES but no API key configured; refusing to fall back to the default model");
        }
        OpenAiResponsesChatOptions base = ResponsesApiStyleSupport.buildResponsesOptions(llm);
        if (base == null) {
            throw new IllegalStateException("Failed to create Responses options for provider " + provider.getUid());
        }
        OpenAiResponsesChatOptions options = applyRobotToolCallbacks(base, llm, robot, messageProtobufQuery);
        String baseUrl = ResponsesApiStyleSupport.resolveResponsesBaseUrl(provider.getType(), provider.getBaseUrl());
        OpenAiResponsesChatOptions resolved = OpenAiResponsesModelFactory.withConnection(options, baseUrl,
                provider.getApiKey());
        // model 默认 options 只携带连接信息与模型参数（不含工具）：Spring AI 合并 ChatOptions 时对
        // toolCallbacks 是 addAll 拼接而非覆盖，模型默认与 prompt 运行时各带一份会让同一工具被发送两份，
        // 严格校验的端点（如 DeepSeek Responses）直接拒绝：400 "Tool names must be unique"。
        OpenAiResponsesChatOptions modelOnlyOptions = OpenAiResponsesModelFactory.withConnection(
                ResponsesApiStyleSupport.buildResponsesOptions(llm), baseUrl, provider.getApiKey());
        log.info("Creating dynamic Deepseek responses model with provider: {} ({})", provider.getType(),
                provider.getUid());
        return new DeepseekRequest(responsesModelFactory.chatModel(provider, modelOnlyOptions), resolved);
    }

    /**
     * 模型默认 options：仅模型参数，不含 toolCallbacks / toolContext。
     *
     * <p>Spring AI 合并 ChatOptions 时对 toolCallbacks 是 addAll 拼接而非覆盖，模型默认与 prompt 运行时
     * 各带一份会让同一工具被发送两份，DeepSeek 直接拒绝（400 "Tool names must be unique"）。
     * 工具回调与请求级 toolContext（visitorUid/threadUid 等）统一只由 prompt options 随请求传入。</p>
     */
    private DeepSeekChatOptions createModelOnlyOptions(RobotLlm llm) {
        if (llm == null || !StringUtils.hasText(llm.getTextModel())) {
            return null;
        }
        try {
            return DeepSeekChatOptions.builder()
                    .model(llm.getTextModel())
                    .temperature(llm.getTemperature())
                    .maxTokens(llm.getMaxTokens())
                    .topP(llm.getTopP())
                    .build();
        } catch (Exception e) {
            log.error("Error creating Deepseek model options for model {}", llm.getTextModel(), e);
            return null;
        }
    }

    /**
     * 根据机器人配置创建 DeepSeek chat options。
     */
    private DeepSeekChatOptions createDeepseekOptions(RobotLlm llm) {
        return createDeepseekOptions(llm, null, null);
    }

    /** 带访客身份的 options 构建（规划 2026-11-25 §4.1）：visitorUid 写入 toolContext。 */
    private DeepSeekChatOptions createDeepseekOptions(RobotLlm llm, RobotProtobuf robot,
            MessageProtobuf messageProtobufQuery) {
        if (llm == null || !StringUtils.hasText(llm.getTextModel())) {
            return null;
        }
        try {
            return applyRobotToolCallbacks(DeepSeekChatOptions.builder()
                    .model(llm.getTextModel())
                    .temperature(llm.getTemperature())
                    .maxTokens(llm.getMaxTokens())
                    .topP(llm.getTopP())
                    .build(), llm, robot, messageProtobufQuery);
        } catch (Exception e) {
            log.error("Error creating Deepseek options for model {}", llm.getTextModel(), e);
            return null;
        }
    }

    private DeepSeekChatModel createDeepseekChatModel(RobotLlm llm) {
        if (llm == null || llm.getTextProviderUid() == null) {
            log.warn("RobotLlm or textProviderUid is null, using default chat model");
            return defaultChatModel;
        }

        Optional<LlmProviderEntity> llmProviderOptional = llmProviderRestService.findByUid(llm.getTextProviderUid());
        if (llmProviderOptional.isEmpty()) {
            log.warn("LlmProvider with uid {} not found, using default chat model", llm.getTextProviderUid());
            return defaultChatModel;
        }

        LlmProviderEntity provider = llmProviderOptional.get();
        if (provider.getApiKey() == null || provider.getApiKey().trim().isEmpty()) {
            log.warn("API key is not configured for provider {}, using default chat model", provider.getUid());
            return defaultChatModel;
        }

        try {
            log.info("Creating dynamic Deepseek chat model with provider: {} ({})", provider.getType(),
                    provider.getUid());
            // 模型默认 options 只携带模型参数（见 createModelOnlyOptions）：工具回调与 toolContext 由 prompt options 随请求传入
            DeepSeekChatOptions options = createModelOnlyOptions(llm);
            if (options == null) {
                log.warn("Failed to create Deepseek options, using default chat model");
                return defaultChatModel;
            }
            RestClient.Builder providerRestClientBuilder = restClientBuilder.clone();
            acceptEncodingIdentityRestClientCustomizer.customizeForBaseUrl(
                    providerRestClientBuilder, provider.getBaseUrl());
            DeepSeekApi api = DeepSeekApi.builder()
                    .baseUrl(provider.getBaseUrl())
                    .apiKey(provider.getApiKey())
                    .restClientBuilder(providerRestClientBuilder)
                    .build();
            return DeepSeekChatModel.builder()
                    .deepSeekApi(api)
                    .options(options)
                    .build();
        } catch (Exception e) {
            log.error("Failed to create dynamic Deepseek chat model for provider {}, using default chat model",
                    provider.getUid(), e);
            return defaultChatModel;
        }
    }

    @Override
    protected String processPromptSync(String message, RobotProtobuf robot) {
        DeepSeekChatOptions customOptions = robot != null && robot.getLlm() != null
                ? createDeepseekOptions(robot.getLlm())
                : null;
        return processPromptSync(buildUserOnlyPrompt(message, customOptions), robot);
    }

    @Override
    protected String processPromptSync(Prompt prompt, RobotProtobuf robot) {
        long startTime = System.currentTimeMillis();
        boolean success = false;
        ChatTokenUsage tokenUsage = new ChatTokenUsage(0, 0, 0);

        log.info("Deepseek API sync ");

        // 从robot中获取llm配置
        RobotLlm llm = robot.getLlm();
        log.info("Deepseek API websocket ");

        if (llm == null) {
            log.info("Deepseek API not available");
            return "Deepseek service is not available";
        }

        // 获取适当的模型实例 + 匹配的 options（Responses/Chat Completions 成对）。
        // 配置非法时抛出 IllegalStateException，纳入下方 try 以保证失败也记录用量并返回标准错误
        try {
            DeepseekRequest request = createDeepseekRequest(llm, robot, null);
            Prompt requestPrompt = processPromptWithOptions(prompt, request.options());
            var chatClient = createChatClient(request.model(), requestPrompt, robot);
            var response = invokePromptSync(chatClient, requestPrompt);
            tokenUsage = tokenUsageHelper.extractTokenUsage(response);
            success = true;
            if (ResponsesApiStyleSupport.isIncompleteResponse(response)) {
                success = false;
                log.warn("Deepseek Responses sync call ended with status=incomplete, reason={} (model={}, provider={}); "
                        + "partial text returned, usage recorded as unsuccessful",
                        ResponsesApiStyleSupport.incompleteReason(response), llm.getTextModel(), llm.getTextProviderUid());
            }
            return promptHelper.extractTextFromResponse(response);
        } catch (Exception e) {
            log.error("Deepseek API sync error", e);
            success = false;
            return I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE;
        } finally {
            long responseTime = System.currentTimeMillis() - startTime;
            String modelType = (robot != null && robot.getLlm() != null
                    && StringUtils.hasText(robot.getLlm().getTextModel()))
                            ? robot.getLlm().getTextModel()
                            : LlmDefaults.DEFAULT_DEEPSEEK_CHAT_MODEL;
            tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.DEEPSEEK, modelType,
                    tokenUsage.getPromptTokens(), tokenUsage.getCompletionTokens(), success, responseTime);
        }
    }

    @Override
    protected void processPromptSse(Prompt prompt, RobotProtobuf robot, MessageProtobuf messageProtobufQuery,
            MessageProtobuf messageProtobufReply, List<RobotContent.SourceReference> sourceReferences,
            SseEmitter emitter) {
        // 从robot中获取llm配置
        RobotLlm llm = robot.getLlm();
        log.info("Deepseek API SSE ");

        if (llm == null) {
            log.info("Deepseek API not available");
            sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter, 0, 0, 0, prompt,
                    LlmProviderConstants.DEEPSEEK,
                    (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : LlmDefaults.DEFAULT_DEEPSEEK_CHAT_MODEL);
            return;
        }

        // 获取适当的模型实例 + 匹配的 options（Responses/Chat Completions 成对；
        // SSE 异步跨线程：visitorUid 经 options toolContext 显式传递）
        DeepseekRequest request;
        try {
            request = createDeepseekRequest(llm, robot, messageProtobufQuery);
        } catch (IllegalStateException e) {
            // 显式选择 Responses 但配置非法：不静默改发其他协议，走统一 SSE 错误链路
            log.error("Invalid Deepseek provider API style configuration", e);
            sseMessageHelper.handleSseError(e, messageProtobufQuery, messageProtobufReply, emitter);
            return;
        }

        if (request.model() == null) {
            log.error("Failed to create Deepseek chat model and no default chat model available");
            // 使用sendStreamEndMessage方法替代重复的代码
            sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter, 0, 0, 0, prompt,
                    LlmProviderConstants.DEEPSEEK,
                    (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : LlmDefaults.DEFAULT_DEEPSEEK_CHAT_MODEL);
            return;
        }

        long startTime = System.currentTimeMillis();
        final boolean[] success = { false };
        final ChatTokenUsage[] tokenUsage = { new ChatTokenUsage(0, 0, 0) };

        try {
            // 发送初始消息，告知用户请求已收到，正在处理
            sseMessageHelper.sendStreamStartMessage(messageProtobufQuery, messageProtobufReply, emitter,
                    I18Consts.I18N_THINKING);

            // 身份 options 仅作为 model 默认值时会被 runtime options 覆盖，须随 prompt 显式传递
            // options 类型与 model 同源（Responses / Chat Completions），避免 ResponsesRequestBuilder 强转失败
            Prompt requestPrompt = processPromptWithOptions(prompt, request.options());

            var chatClient = createChatClient(request.model(), requestPrompt, robot);
            String conversationId = extractConversationId(messageProtobufQuery);
            invokePromptStream(chatClient, requestPrompt, conversationId).subscribe(
                    response -> {
                        try {
                            if (response != null && !sseMessageHelper.isEmitterCompleted(emitter)) {
                                List<Generation> generations = response.getResults();
                                for (Generation generation : generations) {
                                    AssistantMessage assistantMessage = generation.getOutput();
                                    String textContent = assistantMessage.getText();
                                    String reasonContent = extractReasoningContent(generation, assistantMessage);
                                    log.info("Deepseek API SSE response text: {}", textContent);

                                    sseMessageHelper.sendStreamMessage(messageProtobufQuery, messageProtobufReply,
                                            emitter, textContent, reasonContent, sourceReferences);
                                }
                                // 提取token使用情况
                                tokenUsage[0] = tokenUsageHelper.extractTokenUsage(response);
                                success[0] = true;
                                if (ResponsesApiStyleSupport.isIncompleteResponse(response)) {
                                    // incomplete（如 max_output_tokens 截断）不是失败：已流出的文本有效、仍发 END；
                                    // 但不记作完整成功，用量以 success=false 落账便于观测
                                    success[0] = false;
                                    log.warn("Deepseek Responses stream ended with status=incomplete, reason={} (model={}, provider={}); "
                                            + "partial text delivered and END will be sent, usage recorded as unsuccessful",
                                            ResponsesApiStyleSupport.incompleteReason(response), llm.getTextModel(),
                                            llm.getTextProviderUid());
                                }
                            }
                        } catch (Exception e) {
                            log.error("Deepseek API SSE error 1: ", e);
                            sseMessageHelper.handleSseError(e, messageProtobufQuery, messageProtobufReply, emitter);
                            success[0] = false;
                        }
                    },
                    error -> {
                        log.error("Deepseek API SSE error 2: ", error);
                        sseMessageHelper.handleSseError(error, messageProtobufQuery, messageProtobufReply, emitter);
                        success[0] = false;
                    },
                    () -> {
                        log.info("Deepseek API SSE complete");
                        // 发送流结束消息，包含token使用情况和prompt内容
                        sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter,
                                tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(),
                                tokenUsage[0].getTotalTokens(), prompt, LlmProviderConstants.DEEPSEEK,
                                (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel()
                                        : LlmDefaults.DEFAULT_DEEPSEEK_CHAT_MODEL);
                        // 记录token使用情况
                        long responseTime = System.currentTimeMillis() - startTime;
                        String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel()
                                : LlmDefaults.DEFAULT_DEEPSEEK_CHAT_MODEL;
                        tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.DEEPSEEK, modelType,
                                tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0],
                                responseTime);
                    });
        } catch (Exception e) {
            log.error("Error starting Deepseek stream 4", e);
            sseMessageHelper.handleSseError(e, messageProtobufQuery, messageProtobufReply, emitter);
            success[0] = false;
            // 记录token使用情况
            long responseTime = System.currentTimeMillis() - startTime;
            String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel()
                    : LlmDefaults.DEFAULT_DEEPSEEK_CHAT_MODEL;
            tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.DEEPSEEK, modelType,
                    tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0], responseTime);
        }
    }

}
