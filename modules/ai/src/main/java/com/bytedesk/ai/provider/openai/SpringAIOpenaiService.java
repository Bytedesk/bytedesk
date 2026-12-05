/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-02-28 11:44:03
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-25 09:24:51
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 * 
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.provider.openai;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.llm_provider.LlmProviderApiStyleEnum;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotProtobuf;
import com.bytedesk.ai.service.BaseSpringAIService;
import com.bytedesk.ai.service.ChatTokenUsage;
import com.bytedesk.ai.service.TokenUsageHelper;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.llm.LlmProviderConstants;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.message.content.RobotContent;

import lombok.extern.slf4j.Slf4j;
import reactor.core.Disposable;

/**
 * OpenAI 官方 provider 服务。
 *
 * <p>
 * 支持两种对话接口 API 风格，由供应商级 {@link LlmProviderEntity#getApiStyle()} 决定：
 * </p>
 * <ul>
 * <li>{@code CHAT_COMPLETIONS}（默认）：所有 OpenAI 兼容端点，走 {@link OpenAiChatModel}（RestClient）；</li>
 * <li>{@code RESPONSES}：走 {@code OpenAiResponsesChatModel}（官方 SDK）。其他厂商的 Responses 链路
 * 同样复用该模型，见 {@link ResponsesApiStyleSupport}。</li>
 * </ul>
 * <p>
 * 两种风格必须<b>成对</b>决定 ChatModel 与 Prompt options 类型：{@code ResponsesRequestBuilder} 会把
 * {@code Prompt.getOptions()} 强转为 {@code OpenAiResponsesChatOptions}，因此不能把 Chat Completions options
 * 传给 Responses model。本类通过 {@link OpenAiRequest} 把两者打包返回。
 * </p>
 * <p>
 * 显式选择 Responses 后若配置非法或构建失败，<b>不会静默回落</b> Chat Completions/默认模型，
 * 而是抛出/走统一错误链路，避免请求被悄悄送往错误协议。
 * </p>
 *
 * 规划：docs/plans/2026-12-01-openai-responses-api-opt-in-plan.md §3.4
 */
@Slf4j
@Service
public class SpringAIOpenaiService extends BaseSpringAIService {

    public SpringAIOpenaiService(
            LlmProviderRestService llmProviderRestService,
            @Qualifier("openaiChatModel") ObjectProvider<OpenAiChatModel> defaultChatModelProvider,
            OpenAiResponsesModelFactory responsesModelFactory,
            TokenUsageHelper tokenUsageHelper) {
        this.llmProviderRestService = llmProviderRestService;
        this.defaultChatModel = defaultChatModelProvider.getIfAvailable();
        this.responsesModelFactory = responsesModelFactory;
        this.tokenUsageHelper = tokenUsageHelper;
    }


    private final LlmProviderRestService llmProviderRestService;

    /** 默认 Chat Completions 模型（手动 @Bean）；字段类型放宽为 ChatModel 以兼容两条链路 */
    private final ChatModel defaultChatModel;

    private final OpenAiResponsesModelFactory responsesModelFactory;

    private final TokenUsageHelper tokenUsageHelper;

    /**
     * 请求级 ChatModel + ChatOptions 对：二者必须来自同一 API 风格，保证模型与 Prompt options 类型匹配。
     */
    record OpenAiRequest(ChatModel model, ChatOptions options) {
    }
    
    /**
     * 根据机器人配置创建 Chat Completions 风格的 OpenAiChatOptions（无访客上下文）。
     */
    private OpenAiChatOptions createOpenaiOptions(RobotLlm llm) {
        return createOpenaiOptions(llm, null, null);
    }

    /** 带访客身份的 options 构建（规划 2026-11-25 §4.1）：visitorUid 写入 toolContext。 */
    private OpenAiChatOptions createOpenaiOptions(RobotLlm llm, RobotProtobuf robot,
            MessageProtobuf messageProtobufQuery) {
        if (llm == null || !StringUtils.hasText(llm.getTextModel())) {
            return null;
        }
        try {
                return applyRobotToolCallbacks(OpenAiChatOptions.builder()
                    .model(llm.getTextModel())
                    .temperature(llm.getTemperature())
                    .maxTokens(llm.getMaxTokens())
                    .topP(llm.getTopP())
                        .build(), llm, robot, messageProtobufQuery);
        } catch (Exception e) {
            log.error("Error creating dynamic options for model {}", llm.getTextModel(), e);
            return null;
        }
    }

    /**
     * 根据机器人配置创建 Responses 风格的 OpenAiResponsesChatOptions。
     *
     * <p>基础字段映射与模型能力裁剪委托给 {@link ResponsesApiStyleSupport#buildResponsesOptions}
     * （各厂商 Responses 链路共用），此处只负责注入工具回调与请求级 toolContext。</p>
     */
    OpenAiResponsesChatOptions createResponsesOptions(RobotLlm llm, RobotProtobuf robot,
            MessageProtobuf messageProtobufQuery) {
        OpenAiResponsesChatOptions base = ResponsesApiStyleSupport.buildResponsesOptions(llm);
        if (base == null) {
            return null;
        }
        try {
            return applyRobotToolCallbacks(base, llm, robot, messageProtobufQuery);
        } catch (Exception e) {
            log.error("Error injecting tool callbacks into Responses options for model {}", llm.getTextModel(), e);
            return null;
        }
    }

    /**
     * 模型能力判定：转发到 {@link ResponsesApiStyleSupport.ModelCapability}（各厂商 Responses 链路共用）。
     */
    enum ModelCapability {
        SAMPLING, REASONING, UNKNOWN;

        static ModelCapability of(String model) {
            return ModelCapability.valueOf(ResponsesApiStyleSupport.ModelCapability.of(model).name());
        }

        boolean supportsSampling() {
            return this == SAMPLING;
        }

        boolean supportsReasoning() {
            return this == REASONING;
        }
    }

    /** reasoningEffort 归一化：转发到 {@link ResponsesApiStyleSupport#toResponsesReasoningEffort}。 */
    static String toResponsesReasoningEffort(String robotReasoningEffort) {
        return ResponsesApiStyleSupport.toResponsesReasoningEffort(robotReasoningEffort);
    }

    /** Spring AI 2.1.0 写入 {@code ChatResponseMetadata} 的 Responses 终态状态键。 */
    static final String METADATA_RESPONSES_STATUS = ResponsesApiStyleSupport.METADATA_RESPONSES_STATUS;

    /** Spring AI 2.1.0 写入 {@code ChatResponseMetadata} 的未完成原因键。 */
    static final String METADATA_RESPONSES_INCOMPLETE_REASON = ResponsesApiStyleSupport.METADATA_RESPONSES_INCOMPLETE_REASON;

    /** Responses 终态 {@code status=incomplete}。 */
    static final String RESPONSES_STATUS_INCOMPLETE = ResponsesApiStyleSupport.RESPONSES_STATUS_INCOMPLETE;

    static boolean isIncompleteResponse(ChatResponse response) {
        return ResponsesApiStyleSupport.isIncompleteResponse(response);
    }

    static String incompleteReason(ChatResponse response) {
        return ResponsesApiStyleSupport.incompleteReason(response);
    }

    /**
     * 按供应商 apiStyle 分流，成对返回 ChatModel + ChatOptions。
     *
     * <p>判定规则：{@code apiStyle == RESPONSES} 时走 Responses；否则走 Chat Completions。
     * Responses 判定不再限定 {@code provider_type == openai}：其他厂商类型的 Responses 链路由各自
     * service 处理，若记录被路由到本服务（如 {@code textProvider=openai} 但 UID 指向其他类型记录），
     * 同样按 Responses 发送——协议由记录的 {@code apiStyle} 决定，baseUrl 归一化按记录类型进行。</p>
     *
     * <p>解析顺序：先读取 provider 及其 {@code apiStyle}，再决定是否允许回落默认模型。已解析出
     * {@code RESPONSES} 的供应商若 API Key 为空，直接报错，<b>不回退默认 Chat Completions 模型</b>
     * （否则会把该机器人的请求送往另一套连接配置）；provider 记录本身缺失时无法得知其协议，
     * 保持既有回退语义；{@code CHAT_COMPLETIONS} 分支的既有回退行为保持不变。</p>
     *
     * @return 永不为 null：Chat Completions 链路无 provider / 空 key 时回落默认模型（options 为 null）
     * @throws IllegalStateException RESPONSES 供应商 API Key 为空，或库内 apiStyle 值非法
     */
    OpenAiRequest createOpenAiRequest(RobotLlm llm, RobotProtobuf robot,
            MessageProtobuf messageProtobufQuery) {
        if (llm == null || llm.getTextProviderUid() == null) {
            log.warn("RobotLlm or textProviderUid is null, using default chat model");
            return new OpenAiRequest(defaultChatModel, null);
        }

        Optional<LlmProviderEntity> llmProviderOptional = llmProviderRestService.findByUid(llm.getTextProviderUid());
        if (llmProviderOptional.isEmpty()) {
            // 无法得知该供应商是否配置为 Responses：无 provider 记录时保持既有 Chat Completions 回退语义
            log.warn("LlmProvider with uid {} not found, using default chat model", llm.getTextProviderUid());
            return new OpenAiRequest(defaultChatModel, null);
        }

        LlmProviderEntity provider = llmProviderOptional.get();
        // 库内非法 apiStyle 不能按"不是 RESPONSES"当旧协议处理，否则请求会被静默送往错误协议
        LlmProviderApiStyleEnum apiStyle = ResponsesApiStyleSupport.parseApiStyle(provider);
        if (apiStyle == LlmProviderApiStyleEnum.RESPONSES) {
            if (!StringUtils.hasText(provider.getApiKey())) {
                // Responses 链路不回落默认模型：默认模型指向另一套连接配置，会把用户数据发往别处
                throw new IllegalStateException("Provider " + provider.getUid()
                        + " has apiStyle=RESPONSES but no API key configured; refusing to fall back to the default model");
            }
            return createResponsesRequest(provider, llm, robot, messageProtobufQuery);
        }

        if (provider.getApiKey() == null || provider.getApiKey().trim().isEmpty()) {
            log.warn("API key is not configured for provider {}, using default chat model", provider.getUid());
            return new OpenAiRequest(defaultChatModel, null);
        }

        warnIfProviderTypeMismatch(llm, provider);
        return createChatCompletionsRequest(provider, llm, robot, messageProtobufQuery);
    }

    /**
     * {@code RobotLlm.textProvider}（路由用供应商类型）与 {@code textProviderUid} 指向的记录类型不一致时记录 warn。
     *
     * <p>例如 {@code textProvider=openai} 但 UID 指向 deepseek 记录：当前按记录的 Chat Completions 连接发送。
     * 这不是协议选型错误（记录本身是旧协议），但表明机器人配置与实际请求目标不一致，需要可诊断。</p>
     */
    private static void warnIfProviderTypeMismatch(RobotLlm llm, LlmProviderEntity provider) {
        if (llm == null || !StringUtils.hasText(llm.getTextProvider()) || !StringUtils.hasText(provider.getType())) {
            return;
        }
        if (!llm.getTextProvider().trim().equalsIgnoreCase(provider.getType().trim())) {
            log.warn("RobotLlm.textProvider '{}' differs from provider '{}' type '{}'; request is sent using the provider record",
                    llm.getTextProvider(), provider.getUid(), provider.getType());
        }
    }

    /** Chat Completions 链路：现有 RestClient 体系，保持不变。 */
    private OpenAiRequest createChatCompletionsRequest(LlmProviderEntity provider, RobotLlm llm,
            RobotProtobuf robot, MessageProtobuf messageProtobufQuery) {
        try {
            log.info("Creating dynamic OpenAI chat-completions model with provider: {} ({})", provider.getType(),
                    provider.getUid());
            OpenAiChatOptions options = createOpenaiOptions(llm, robot, messageProtobufQuery);
            if (options == null) {
                log.warn("Failed to create OpenAI options, using default chat model");
                return new OpenAiRequest(defaultChatModel, null);
            }
            OpenAiChatOptions resolvedOptions = OpenAiCompatibleModelFactory.withConnection(options,
                    provider.getBaseUrl(), provider.getApiKey());
            return new OpenAiRequest(OpenAiCompatibleModelFactory.chatModel(resolvedOptions), resolvedOptions);
        } catch (Exception e) {
            log.error("Failed to create dynamic OpenAI chat model for provider {}, using default chat model",
                    provider.getUid(), e);
            return new OpenAiRequest(defaultChatModel, null);
        }
    }

    /**
     * Responses 链路：options 写入连接信息后，client 由工厂按供应商复用。
     * 构建失败直接抛出（由调用方走统一错误链路），不回落默认模型。
     */
    private OpenAiRequest createResponsesRequest(LlmProviderEntity provider, RobotLlm llm,
            RobotProtobuf robot, MessageProtobuf messageProtobufQuery) {
        log.info("Creating dynamic OpenAI responses model with provider: {} ({})", provider.getType(),
                provider.getUid());
        OpenAiResponsesChatOptions options = createResponsesOptions(llm, robot, messageProtobufQuery);
        if (options == null) {
            throw new IllegalStateException("Failed to create Responses options for provider " + provider.getUid());
        }
        String baseUrl = ResponsesApiStyleSupport.resolveResponsesBaseUrl(provider.getType(), provider.getBaseUrl());
        OpenAiResponsesChatOptions resolved = OpenAiResponsesModelFactory.withConnection(options, baseUrl,
                provider.getApiKey());
        // model 默认 options 只携带连接信息与模型参数（不含工具）：Spring AI 合并 ChatOptions 时对
        // toolCallbacks 是 addAll 拼接而非覆盖，模型默认与 prompt 运行时各带一份会让同一工具被发送两份，
        // DeepSeek 等严格校验的端点直接拒绝（400 "Tool names must be unique"）。
        OpenAiResponsesChatOptions modelOnlyOptions = OpenAiResponsesModelFactory.withConnection(
                ResponsesApiStyleSupport.buildResponsesOptions(llm), baseUrl, provider.getApiKey());
        ChatModel model = responsesModelFactory.chatModel(provider, modelOnlyOptions);
        return new OpenAiRequest(model, resolved);
    }

    // @Override
    // protected void processPromptWebsocket(Prompt prompt, RobotProtobuf robot, MessageProtobuf messageProtobufQuery, MessageProtobuf messageProtobufReply) {
    //     // 从robot中获取llm配置
    // RobotLlm llm = robot.getLlm();
    //     log.info("OpenAI API websocket ");
    //     if (llm == null) {
    //         log.info("OpenAI API not available");
    //         sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ERROR, I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE, messageProtobufReply);
    //         return;
    //     }

    //     // 获取适当的模型实例
    //     OpenAiChatModel chatModel = createOpenaiChatModel(llm);
    //     if (chatModel == null) {
    //         log.error("Failed to create OpenAI chat model and no default chat model available");
    //         sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ERROR, I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE, messageProtobufReply);
    //         return;
    //     }
        
    //     long startTime = System.currentTimeMillis();
    //     final boolean[] success = {false};
    //     final ChatTokenUsage[] tokenUsage = {new ChatTokenUsage(0, 0, 0)};
        
    //     try {
    //         invokePromptStream(chatModel, prompt).subscribe(
    //                 response -> {
    //                     if (response != null) {
    //                         log.info("OpenAI API response metadata: {}", response.getMetadata());
    //                         List<Generation> generations = response.getResults();
    //                         for (Generation generation : generations) {
    //                             AssistantMessage assistantMessage = generation.getOutput();
    //                             String textContent = assistantMessage.getText();
    //                             log.info("OpenAI API Websocket response text: {}", textContent);

    //                             sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ROBOT_STREAM, textContent, messageProtobufReply);
    //                         }
    //                         // 提取token使用情况
    //                         tokenUsage[0] = tokenUsageHelper.extractTokenUsage(response);
    //                         success[0] = true;
    //                     }
    //                 },
    //                 error -> {
    //                     log.error("OpenAI API error: ", error);
    //                     sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ERROR, I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE, messageProtobufReply);
    //                     success[0] = false;
    //                 },
    //                 () -> {
    //                     log.info("Chat stream completed");
    //                     // 记录token使用情况
    //                     long responseTime = System.currentTimeMillis() - startTime;
    //                     String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "gpt-3.5-turbo";
    //         tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OPENAI, modelType, 
    //                             tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0], responseTime);
    //                 });
    //     } catch (Exception e) {
    //         log.error("Error processing OpenAI prompt", e);
    //         sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ERROR, I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE, messageProtobufReply);
    //         success[0] = false;
    //         // 记录token使用情况
    //         long responseTime = System.currentTimeMillis() - startTime;
    //         String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "gpt-3.5-turbo";
    //     tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OPENAI, modelType, 
    //                 tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0], responseTime);
    //     }
    // }

    @Override
    protected String processPromptSync(String message, RobotProtobuf robot) {
        ChatOptions customOptions = robot != null && robot.getLlm() != null
                ? createOpenaiOptions(robot.getLlm())
                : null;
        return processPromptSync(buildUserOnlyPrompt(message, customOptions), robot);
    }

    /**
     * 两参同步入口（无访客上下文，如 processSyncRequest）：委托给三参重载并传 null query。
     */
    @Override
    protected String processPromptSync(Prompt prompt, RobotProtobuf robot) {
        return processPromptSync(prompt, robot, null);
    }

    /**
     * 三参同步入口（Base.sendSyncMessage 传入 messageProtobufQuery）：模型与 Prompt options 成对按 apiStyle 分流。
     */
    @Override
    protected String processPromptSync(Prompt prompt, RobotProtobuf robot, MessageProtobuf messageProtobufQuery) {
        long startTime = System.currentTimeMillis();
        boolean success = false;
        ChatTokenUsage tokenUsage = new ChatTokenUsage(0, 0, 0);
        
        log.info("OpenAI API sync ");
        
        // 从robot中获取llm配置
        RobotLlm llm = robot.getLlm();

        if (llm == null) {
            log.info("OpenAI API not available");
            return "OpenAI service is not available";
        }

        // 获取适当的模型实例 + 匹配的 options（Responses/Chat Completions 成对）。
        // 配置非法时抛出 IllegalStateException，纳入下方 try 以保证失败也记录用量并返回标准错误
        try {
            OpenAiRequest request = createOpenAiRequest(llm, robot, messageProtobufQuery);
            if (request.model() == null) {
                log.error("Failed to create OpenAI chat model and no default chat model available");
                return I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE;
            }
            Prompt requestPrompt = processPromptWithOptions(prompt, request.options());
            var chatClient = createChatClient(request.model(), requestPrompt, robot);
            var response = invokePromptSync(chatClient, requestPrompt);
            tokenUsage = tokenUsageHelper.extractTokenUsage(response);
            success = true;
            if (ResponsesApiStyleSupport.isIncompleteResponse(response)) {
                // 与 SSE 一致：返回已生成文本，但不记作完整成功
                success = false;
                log.warn("OpenAI Responses sync call ended with status=incomplete, reason={} (model={}, provider={}); "
                        + "partial text returned, usage recorded as unsuccessful",
                        ResponsesApiStyleSupport.incompleteReason(response), llm.getTextModel(), llm.getTextProviderUid());
            }
            return promptHelper.extractTextFromResponse(response);
        } catch (Exception e) {
            log.error("OpenAI API sync error", e);
            success = false;
            return I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE;
        } finally {
            long responseTime = System.currentTimeMillis() - startTime;
            String modelType = (robot != null && robot.getLlm() != null
                    && StringUtils.hasText(robot.getLlm().getTextModel()))
                            ? robot.getLlm().getTextModel()
                            : "gpt-3.5-turbo";
            tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OPENAI, modelType,
                    tokenUsage.getPromptTokens(), tokenUsage.getCompletionTokens(), success, responseTime);
        }
    }

    @Override
    protected void processPromptSse(Prompt prompt, RobotProtobuf robot, MessageProtobuf messageProtobufQuery, MessageProtobuf messageProtobufReply, List<RobotContent.SourceReference> sourceReferences, SseEmitter emitter) {
        // 从robot中获取llm配置
    RobotLlm llm = robot.getLlm();
        log.info("OpenAI API SSE ");

        if (llm == null) {
            log.info("OpenAI API not available");
        sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter, 0, 0, 0, prompt,
                    LlmProviderConstants.OPENAI,
                    (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "gpt-3.5-turbo");
            return;
        }

        // 获取适当的模型实例 + 匹配的 options（Responses/Chat Completions 成对；
        // SSE 异步跨线程：visitorUid 经 options toolContext 显式传递）
        OpenAiRequest request;
        try {
            request = createOpenAiRequest(llm, robot, messageProtobufQuery);
        } catch (IllegalStateException e) {
            // 显式选择 Responses 但配置非法：不静默改发其他协议，走统一 SSE 错误链路
            log.error("Invalid OpenAI provider API style configuration", e);
            sseMessageHelper.handleSseError(e, messageProtobufQuery, messageProtobufReply, emitter);
            return;
        }

        if (request.model() == null) {
            log.error("Failed to create OpenAI chat model and no default chat model available");
            // 使用sendStreamEndMessage方法替代重复的代码
        sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter, 0, 0, 0, prompt,
                    LlmProviderConstants.OPENAI,
                    (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "gpt-3.5-turbo");
            return;
        }

        long startTime = System.currentTimeMillis();
        String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "gpt-3.5-turbo";

        // 一次性终态收尾（规划 2026-12-03 §3.3「异步收尾」）：onNext 内异常 / onError / onComplete /
        // 外层 catch 四条路径共用，保证 END 或 ERROR 只发一次、用量只记一次、已 ERROR 后不再发 END。
        final AtomicBoolean terminated = new AtomicBoolean(false);
        final boolean[] success = {false};
        final ChatTokenUsage[] tokenUsage = {new ChatTokenUsage(0, 0, 0)};
        final AtomicReference<Disposable> subscription = new AtomicReference<>();

        Runnable recordUsage = () -> tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OPENAI, modelType,
                tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0],
                System.currentTimeMillis() - startTime);

        // 客户端断开 / 超时 / 写失败：释放上游订阅，避免断开后继续生成或执行有副作用的工具
        Runnable cancelUpstream = () -> {
            Disposable d = subscription.get();
            if (d != null && !d.isDisposed()) {
                d.dispose();
                log.info("OpenAI API SSE upstream subscription disposed after emitter termination");
            }
        };
        emitter.onCompletion(cancelUpstream);
        emitter.onTimeout(cancelUpstream);
        emitter.onError(t -> cancelUpstream.run());

        try {
            // 发送初始消息，告知用户请求已收到，正在处理
            sseMessageHelper.sendStreamStartMessage(messageProtobufQuery, messageProtobufReply, emitter, I18Consts.I18N_THINKING);

            // 身份 options 仅作为 model 默认值时会被 runtime options 覆盖，须随 prompt 显式传递
            // options 类型与 model 同源（Responses / Chat Completions），避免 ResponsesRequestBuilder 强转失败
            Prompt requestPrompt = processPromptWithOptions(prompt, request.options());

            var chatClient = createChatClient(request.model(), requestPrompt, robot);
            String conversationId = extractConversationId(messageProtobufQuery);
            Disposable disposable = invokePromptStream(chatClient, requestPrompt, conversationId).subscribe(
                    response -> {
                        if (terminated.get()) {
                            return;
                        }
                        try {
                            if (response != null && !sseMessageHelper.isEmitterCompleted(emitter)) {
                                List<Generation> generations = response.getResults();
                                for (Generation generation : generations) {
                                    AssistantMessage assistantMessage = generation.getOutput();
                                    String textContent = assistantMessage.getText();
                                    String reasonContent = extractReasoningContent(generation, assistantMessage);
                                    log.info("OpenAI API SSE response text: {}", textContent);

                                    sseMessageHelper.sendStreamMessage(messageProtobufQuery, messageProtobufReply, emitter, textContent, reasonContent, sourceReferences);
                                }
                                // 提取token使用情况
                                tokenUsage[0] = tokenUsageHelper.extractTokenUsage(response);
                                success[0] = true;
                                if (ResponsesApiStyleSupport.isIncompleteResponse(response)) {
                                    // incomplete（如 max_output_tokens 截断）不是失败：已流出的文本有效、仍发 END；
                                    // 但不记作完整成功，用量以 success=false 落账便于观测（规划 §3.3「不当作完整成功」）
                                    success[0] = false;
                                    log.warn("OpenAI Responses stream ended with status=incomplete, reason={} (model={}, provider={}); "
                                            + "partial text delivered and END will be sent, usage recorded as unsuccessful",
                                            ResponsesApiStyleSupport.incompleteReason(response), modelType, llm.getTextProviderUid());
                                }
                            }
                        } catch (Exception e) {
                            log.error("OpenAI API SSE error 1: ", e);
                            if (terminated.compareAndSet(false, true)) {
                                sseMessageHelper.handleSseError(e, messageProtobufQuery, messageProtobufReply, emitter);
                                success[0] = false;
                                recordUsage.run();
                            }
                        }
                    },
                    error -> {
                        log.error("OpenAI API SSE error 2: ", error);
                        if (terminated.compareAndSet(false, true)) {
                            sseMessageHelper.handleSseError(error, messageProtobufQuery, messageProtobufReply, emitter);
                            success[0] = false;
                            recordUsage.run();
                        }
                    },
                    () -> {
                        log.info("OpenAI API SSE complete");
                        if (terminated.compareAndSet(false, true)) {
                            // 发送流结束消息，包含token使用情况和prompt内容
                            sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter,
                                    tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(),
                                    tokenUsage[0].getTotalTokens(), prompt, LlmProviderConstants.OPENAI, modelType);
                            recordUsage.run();
                        }
                    });
            subscription.set(disposable);
        } catch (Exception e) {
            log.error("Error starting OpenAI stream 4", e);
            if (terminated.compareAndSet(false, true)) {
                sseMessageHelper.handleSseError(e, messageProtobufQuery, messageProtobufReply, emitter);
                success[0] = false;
                recordUsage.run();
            }
        }
    }

}
