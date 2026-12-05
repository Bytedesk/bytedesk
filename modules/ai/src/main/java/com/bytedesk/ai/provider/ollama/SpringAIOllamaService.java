/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-02-26 16:59:14
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-25 07:45:42
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 * 
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.provider.ollama;

import java.util.List;
import java.util.Optional;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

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

import io.micrometer.observation.ObservationRegistry;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class SpringAIOllamaService extends BaseSpringAIService {

    public SpringAIOllamaService(
            LlmProviderRestService llmProviderRestService,
            @Qualifier("bytedeskOllamaChatModel") ObjectProvider<OllamaChatModel> defaultChatModelProvider,
            TokenUsageHelper tokenUsageHelper,
            ObjectProvider<ObservationRegistry> observationRegistryProvider) {
        this.llmProviderRestService = llmProviderRestService;
        this.defaultChatModel = defaultChatModelProvider.getIfAvailable();
        this.tokenUsageHelper = tokenUsageHelper;
        this.observationRegistry = observationRegistryProvider.getIfAvailable(() -> ObservationRegistry.NOOP);
    }


    private final LlmProviderRestService llmProviderRestService;

    private final OllamaChatModel defaultChatModel;

    private final TokenUsageHelper tokenUsageHelper;

    /**
     * 多租户动态模型按 robot 每次请求新建，须显式传入同一 registry 才能在 ChatModel 层产生 span；
     * registry 为单例，直接引用不引入并发问题。
     */
    private final ObservationRegistry observationRegistry;


    /**
     * 根据机器人配置创建动态的OllamaChatOptions
     * 
     * @param llm 机器人LLM配置
     * @return 根据机器人配置创建的选项
     */
    private OllamaChatOptions createOllamaChatOptions(RobotLlm llm) {
        return createOllamaChatOptions(llm, null, null);
    }

    /** 带访客身份的 options 构建（规划 2026-11-25 §4.1）：visitorUid 写入 toolContext。 */
    private OllamaChatOptions createOllamaChatOptions(RobotLlm llm, RobotProtobuf robot,
            MessageProtobuf messageProtobufQuery) {
        OllamaChatOptions options = createModelOnlyOptions(llm);
        if (options == null) {
            return null;
        }
        return applyRobotToolCallbacks(options, llm, robot, messageProtobufQuery);
    }

    /**
     * 模型默认 options：仅模型参数，不含 toolCallbacks / toolContext。
     *
     * <p>Spring AI 合并 ChatOptions 时对 toolCallbacks 是 addAll 拼接而非覆盖，模型默认与 prompt 运行时
     * 各带一份会让同一工具被发送两份（严格校验的 provider 直接拒绝）。工具回调与请求级 toolContext
     * 统一只由 prompt options 随请求传入。</p>
     */
    private OllamaChatOptions createModelOnlyOptions(RobotLlm llm) {
        if (llm == null || !StringUtils.hasText(llm.getTextModel())) {
            return null;
        }
        try {
                return OllamaChatOptions.builder()
                    .model(llm.getTextModel())
                    .temperature(llm.getTemperature())
                    .numPredict(llm.getMaxTokens())
                    .topP(llm.getTopP())
                    .topK(llm.getTopK())
                        .build();
        } catch (Exception e) {
            log.error("Error creating Ollama options for model {}", llm.getTextModel(), e);
            return null;
        }
    }

    public OllamaApi createOllamaApi(String apiUrl) {
        return OllamaApi.builder()
                .baseUrl(apiUrl)
                .build();
    }

    /**
     * 根据机器人配置创建动态的OllamaChatModel
     * 
     * @param llm 机器人LLM配置
     * @return 配置了特定模型的OllamaChatModel
     */
    private OllamaChatModel createOllamaChatModel(RobotLlm llm) {

        Optional<LlmProviderEntity> llmProviderOptional = llmProviderRestService.findByUid(llm.getTextProviderUid());
        if (llmProviderOptional.isEmpty()) {
            log.warn("LlmProvider with uid {} not found", llm.getTextProviderUid());
            return defaultChatModel;
        }

        try {
            // 使用默认的OllamaApi实例
            OllamaApi ollamaApi = createOllamaApi(llmProviderOptional.get().getBaseUrl());
            // 模型默认 options 只携带模型参数（见 createModelOnlyOptions）：工具回调与 toolContext 由 prompt options 随请求传入
            OllamaChatOptions options = createModelOnlyOptions(llm);
            if (options == null) {
                log.warn("Failed to create Ollama options, using default chat model");
                return defaultChatModel;
            }
            return OllamaChatModel.builder()
                    .ollamaApi(ollamaApi)
                    .options(options)
                    .observationRegistry(observationRegistry)
                    .build();
        } catch (Exception e) {
            log.error("Failed to create dynamic Ollama chat model for provider {}, using default chat model",
                    llmProviderOptional.get().getUid(), e);
            return defaultChatModel;
        }
    }

    // @Override
    // protected void processPromptWebsocket(Prompt prompt, RobotProtobuf robot, MessageProtobuf messageProtobufQuery,
    //         MessageProtobuf messageProtobufReply) {
    //     // 从robot中获取llm配置
    //     RobotLlm llm = robot.getLlm();
    //     log.info("Ollama API websocket ");
    //     if (llm == null) {
    //         log.info("Ollama API not available");
    //         sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ERROR, "Ollama service is not available",
    //                 messageProtobufReply);
    //         return;
    //     }

    //     // 获取适当的模型实例
    //     OllamaChatModel chatModel = createOllamaChatModel(llm);
    //     if (chatModel == null) {
    //         log.info("Ollama API not available");
    //         sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ERROR, "Ollama service is not available",
    //                 messageProtobufReply);
    //         return;
    //     }

    //     long startTime = System.currentTimeMillis();
    //     final boolean[] success = { false };
    //     final ChatTokenUsage[] tokenUsage = { new ChatTokenUsage(0, 0, 0) };

    //     try {
    //         invokePromptStream(chatModel, prompt).subscribe(
    //                 response -> {
    //                     if (response != null) {
    //                         log.info("Ollama API response metadata: {}", response.getMetadata());
    //                         List<Generation> generations = response.getResults();
    //                         for (Generation generation : generations) {
    //                             AssistantMessage assistantMessage = generation.getOutput();
    //                             String textContent = assistantMessage.getText();
    //                             log.info("Ollama API Websocket response text: {}", textContent);

    //                             sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ROBOT_STREAM, textContent,
    //                                     messageProtobufReply);
    //                         }
    //                         // 提取token使用情况
    //                         tokenUsage[0] = tokenUsageHelper.extractTokenUsage(response);
    //                         success[0] = true;
    //                     }
    //                 },
    //                 error -> {
    //                     log.error("Ollama API error: ", error);
    //                     sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ERROR,
    //                             I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE, messageProtobufReply);
    //                     success[0] = false;
    //                 },
    //                 () -> {
    //                     log.info("Chat stream completed");
    //                     // 记录token使用情况
    //                     long responseTime = System.currentTimeMillis() - startTime;
    //                     String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel()
    //                             : "llama2";
    //                     tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OLLAMA, modelType,
    //                             tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0],
    //                             responseTime);
    //                 });
    //     } catch (Exception e) {
    //         log.error("Error processing Ollama prompt", e);
    //         sseMessageHelper.sendMessageWebsocket(MessageTypeEnum.ERROR, I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE,
    //                 messageProtobufReply);
    //         success[0] = false;
    //         // 记录token使用情况
    //         long responseTime = System.currentTimeMillis() - startTime;
    //         String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "llama2";
    //         tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OLLAMA, modelType,
    //                 tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0], responseTime);
    //     }
    // }

    @Override
    protected String processPromptSync(String message, RobotProtobuf robot) {
        OllamaChatOptions customOptions = robot != null && robot.getLlm() != null ? createOllamaChatOptions(robot.getLlm()) : null;
        return processPromptSync(buildUserOnlyPrompt(message, customOptions), robot);
    }

    @Override
    protected String processPromptSync(Prompt prompt, RobotProtobuf robot) {
        long startTime = System.currentTimeMillis();
        boolean success = false;
        ChatTokenUsage tokenUsage = new ChatTokenUsage(0, 0, 0);

        log.info("Ollama API sync ");

        // 从robot中获取llm配置
        RobotLlm llm = robot.getLlm();
        log.info("Ollama API websocket ");

        if (llm == null) {
            log.info("Ollama API not available");
            return "Ollama service is not available";
        }

        // 获取适当的模型实例
        OllamaChatModel chatModel = createOllamaChatModel(llm);
        if (chatModel == null) {
            return I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE;
        }

        try {
            Prompt requestPrompt = prompt;
            OllamaChatOptions customOptions = createOllamaChatOptions(llm);
            if (customOptions != null) {
                requestPrompt = processPromptWithOptions(prompt, customOptions);
            }
            var chatClient = createChatClient(chatModel, requestPrompt, robot);
            var response = invokePromptSync(chatClient, requestPrompt);
            tokenUsage = tokenUsageHelper.extractTokenUsage(response);
            success = true;
            return promptHelper.extractTextFromResponse(response);
        } catch (Exception e) {
            log.error("Ollama API sync error", e);
            success = false;
            return I18Consts.I18N_SERVICE_TEMPORARILY_UNAVAILABLE;
        } finally {
            long responseTime = System.currentTimeMillis() - startTime;
            String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "llama2";
            tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OLLAMA,
                    modelType, tokenUsage.getPromptTokens(), tokenUsage.getCompletionTokens(), success, responseTime);
        }
    }

    @Override
    protected void processPromptSse(Prompt prompt, RobotProtobuf robot, MessageProtobuf messageProtobufQuery,
            MessageProtobuf messageProtobufReply, List<RobotContent.SourceReference> sourceReferences,
            SseEmitter emitter) {
        Assert.notNull(emitter, "SseEmitter must not be null");
        // 从robot中获取llm配置
        RobotLlm llm = robot.getLlm();
        log.info("Ollama API SSE ");

        if (llm == null) {
            log.info("Ollama API not available");
            sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter, 0, 0, 0, prompt,
                    LlmProviderConstants.OLLAMA,
                    (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "llama2");
            return;
        }

        // 获取适当的模型实例
        OllamaChatModel chatModel = createOllamaChatModel(llm);

        if (chatModel == null) {
            log.info("Ollama API not available");
            // 使用sendStreamEndMessage方法替代重复的代码
            sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter, 0, 0, 0, prompt,
                    LlmProviderConstants.OLLAMA,
                    (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "llama2");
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
            // （SSE 异步跨线程：visitorUid 经 prompt options 的 toolContext 显式传递，不走 ThreadLocal）
            Prompt requestPrompt = prompt;
            OllamaChatOptions sseCustomOptions = createOllamaChatOptions(llm, robot, messageProtobufQuery);
            if (sseCustomOptions != null) {
                requestPrompt = processPromptWithOptions(prompt, sseCustomOptions);
            }

            // SSE 异步跨线程，conversationId 显式传递（不走 ThreadLocal）
            String conversationId = extractConversationId(messageProtobufQuery);
            var chatClient = createChatClient(chatModel, requestPrompt, robot);
            invokePromptStream(chatClient, requestPrompt, conversationId).subscribe(
                    response -> {
                        try {
                            if (response != null && !sseMessageHelper.isEmitterCompleted(emitter)) {
                                List<Generation> generations = response.getResults();
                                for (Generation generation : generations) {
                                    AssistantMessage assistantMessage = generation.getOutput();
                                    String textContent = assistantMessage.getText();
                                    String reasonContent = extractReasoningContent(generation, assistantMessage);
                                    log.info("Ollama API SSE response text: {}", textContent);

                                    sseMessageHelper.sendStreamMessage(messageProtobufQuery, messageProtobufReply,
                                        emitter, textContent, reasonContent, sourceReferences);
                                }
                                // 提取token使用情况
                                tokenUsage[0] = tokenUsageHelper.extractTokenUsage(response);
                                success[0] = true;
                            }
                        } catch (Exception e) {
                            log.error("Ollama API SSE error 1: ", e);
                            sseMessageHelper.handleSseError(e, messageProtobufQuery, messageProtobufReply, emitter);
                            success[0] = false;
                        }
                    },
                    error -> {
                        log.error("Ollama API SSE error 2: ", error);
                        sseMessageHelper.handleSseError(error, messageProtobufQuery, messageProtobufReply, emitter);
                        success[0] = false;
                    },
                    () -> {
                        log.info("Ollama API SSE complete");
                        // 发送流结束消息，包含token使用情况和prompt内容
                        sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter,
                                tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(),
                                tokenUsage[0].getTotalTokens(), prompt, LlmProviderConstants.OLLAMA,
                                (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel()
                                        : "llama2");
                        // 记录token使用情况
                        long responseTime = System.currentTimeMillis() - startTime;
                        String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel()
                                : "llama2";
                        tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OLLAMA, modelType,
                                tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0],
                                responseTime);
                    });
        } catch (Exception e) {
            log.error("Error starting Ollama stream 4", e);
            sseMessageHelper.handleSseError(e, messageProtobufQuery, messageProtobufReply, emitter);
            success[0] = false;
            // 记录token使用情况
            long responseTime = System.currentTimeMillis() - startTime;
            String modelType = (llm != null && StringUtils.hasText(llm.getTextModel())) ? llm.getTextModel() : "llama2";
            tokenUsageHelper.recordAiTokenUsage(robot, LlmProviderConstants.OLLAMA, modelType,
                    tokenUsage[0].getPromptTokens(), tokenUsage[0].getCompletionTokens(), success[0], responseTime);
        }
    }

    /**
     * 检查模型是否存在
     * 
     * @param model 模型名称
     * @return 如果模型存在返回true，否则返回false
     */
    public Boolean isModelExists(OllamaRequest request) {
        OllamaApi ollamaApi = createOllamaApi(request.getBaseUrl());
        String modelName = request.getModel();
        Assert.hasText(modelName, "Model name must not be null or empty");
        try {
            ollamaApi.showModel(new OllamaApi.ShowModelRequest(modelName));
            return true;
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                return false;
            }
            log.error("检查模型是否存在时发生错误: {}, 状态码: {}", modelName, e.getStatusCode());
        } catch (Exception e) {
            log.error("检查模型是否存在时发生未知错误: {}, 错误: {}", modelName, e.getMessage());
        }
        return false;
    }

}
