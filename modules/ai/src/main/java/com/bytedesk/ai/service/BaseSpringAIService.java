package com.bytedesk.ai.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.robot.RobotProtobuf;
import com.bytedesk.ai.kbase.KbaseSearchHelper;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.aliyun.dashscope.tool.DashScopeToolService;
import com.bytedesk.ai.provider.zhipuai.tool.ZhipuaiToolService;
import com.bytedesk.ai.robot.RobotRestService;
import com.bytedesk.ai.robot_message.RobotMessageCache;
import com.bytedesk.ai.springai.adviser.AdvisorChainFactory;
import com.bytedesk.ai.springai.adviser.RagQueryRewriteHelper;
import com.bytedesk.ai.springai.config.ChatClientBuilderFactory;
import com.bytedesk.ai.springai.service.ChatClientInfoService;
import com.bytedesk.ai.utils.RobotToolCallbackResolver;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.message.IMessageSendService;
import com.bytedesk.core.message.MessagePersistCache;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.message.MessageRestService;
import com.bytedesk.core.message.content.RobotContent;
import com.bytedesk.core.message.enums.MessageTypeEnum;
import com.bytedesk.core.thread.ThreadRestService;
import com.bytedesk.core.topic.TopicUtils;
import com.bytedesk.core.uid.UidUtils;
import com.bytedesk.kbase.llm_faq.FaqProtobuf;
import com.bytedesk.ai.robot.RobotLlm;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

@Slf4j
public abstract class BaseSpringAIService implements SpringAIService {

    /**
     * 单轮请求内工具调用总次数上限（固定兜底值）。
     * 原"单轮最大工具调用次数"设置项已下线，统一使用该值防止模型在同一轮内无限循环调用工具。
     */
    protected static final int DEFAULT_MAX_TOOL_INVOCATIONS = 3;

    protected IMessageSendService messageSendService;

    protected UidUtils uidUtils;

    protected RobotRestService robotRestService;

    protected ThreadRestService threadRestService;

    protected MessagePersistCache messagePersistCache;

    protected RobotMessageCache robotMessageCache;

    protected MessageRestService messageRestService;

    protected ApplicationEventPublisher applicationEventPublisher;

    protected KbaseSearchHelper kbaseSearchHelper;

    protected PromptHelper promptHelper;

    protected MessagePersistenceHelper messagePersistenceHelper;

    protected SseMessageHelper sseMessageHelper;

    protected ChatClientBuilderFactory chatClientBuilderFactory;

    protected ChatClientInfoService chatClientInfoService;

    protected RobotToolCallbackResolver robotToolCallbackResolver;

    protected DashScopeToolService dashScopeToolService;

    protected ZhipuaiToolService zhipuaiToolService;

    protected LlmProviderRestService llmProviderRestService;

    protected ProviderToolServiceDispatcher providerToolServiceDispatcher;

    protected ReasoningContentHelper reasoningContentHelper;

    // Spring AI Advisor 链组装工厂（阶段2/3 横切关注点）。
    // 集中管理 SafeGuard / ReReading / Logging / Memory，从基类抽取以精简实现。
    // 可选注入：工厂内部所有依赖均为 ObjectProvider 优雅降级，bean 不存在时 buildAdvisorChain 返回空 list。
    // 经 setBaseDependencies setter 注入（与其它 30+ 依赖一致），保持子类无参 super() 不受影响。
    protected AdvisorChainFactory advisorChainFactory;

    // RAG Query 增强助手（阶段4）。可选注入：开关关闭时行为零变化。
    // 仅在 robot.llm.ragRewriteEnabled/ragMultiQueryEnabled=true 时生效，KB 搜索流程本身不改动。
    protected RagQueryRewriteHelper ragQueryRewriteHelper;

    private final ThreadLocal<Map<String, Object>> providerToolRuntimeContextHolder = new ThreadLocal<>();

    // Sync 路径的 conversationId 载体（threadTopic，与 PromptHelper 手动历史同键）。
    // SSE 路径是异步流式（.subscribe() 跨线程），ThreadLocal 不可靠，故 SSE 用显式 invokePromptStream(.., conversationId)；
    // Sync 是同步同线程，用 ThreadLocal 在 sendSyncMessage 入口设置、2 参 invokePromptSync 读取，避免改动 30 个抽象方法签名。
    private final ThreadLocal<String> conversationIdHolder = new ThreadLocal<>();

    // 保留一个无参构造函数，或者只接收特定的必需依赖
    protected BaseSpringAIService() {
        // 无参构造函数
    }

    @Autowired
    protected void setBaseDependencies(
            IMessageSendService messageSendService,
            UidUtils uidUtils,
            RobotRestService robotRestService,
            ThreadRestService threadRestService,
            MessagePersistCache messagePersistCache,
            RobotMessageCache robotMessageCache,
            MessageRestService messageRestService,
            ApplicationEventPublisher applicationEventPublisher,
            KbaseSearchHelper knowledgeBaseSearchHelper,
            PromptHelper promptHelper,
            MessagePersistenceHelper messagePersistenceHelper,
            SseMessageHelper sseMessageHelper,
            ObjectProvider<ChatClientBuilderFactory> chatClientBuilderFactoryProvider,
            ObjectProvider<ChatClientInfoService> chatClientInfoServiceProvider,
            ObjectProvider<RobotToolCallbackResolver> robotToolCallbackResolverProvider,
            ObjectProvider<DashScopeToolService> dashScopeToolServiceProvider,
            ObjectProvider<ZhipuaiToolService> zhipuaiToolServiceProvider,
            ObjectProvider<LlmProviderRestService> llmProviderRestServiceProvider,
            ObjectProvider<ProviderToolServiceDispatcher> providerToolServiceDispatcherProvider,
            ObjectProvider<ReasoningContentHelper> reasoningContentHelperProvider,
            ObjectProvider<AdvisorChainFactory> advisorChainFactoryProvider,
            ObjectProvider<RagQueryRewriteHelper> ragQueryRewriteHelperProvider) {
        this.messageSendService = messageSendService;
        this.uidUtils = uidUtils;
        this.robotRestService = robotRestService;
        this.threadRestService = threadRestService;
        this.messagePersistCache = messagePersistCache;
        this.robotMessageCache = robotMessageCache;
        this.messageRestService = messageRestService;
        this.applicationEventPublisher = applicationEventPublisher;
        this.kbaseSearchHelper = knowledgeBaseSearchHelper;
        this.promptHelper = promptHelper;
        this.messagePersistenceHelper = messagePersistenceHelper;
        this.sseMessageHelper = sseMessageHelper;
        this.chatClientBuilderFactory = chatClientBuilderFactoryProvider.getIfAvailable();
        this.chatClientInfoService = chatClientInfoServiceProvider.getIfAvailable();
        this.robotToolCallbackResolver = robotToolCallbackResolverProvider.getIfAvailable();
        this.dashScopeToolService = dashScopeToolServiceProvider.getIfAvailable();
        this.zhipuaiToolService = zhipuaiToolServiceProvider.getIfAvailable();
        this.llmProviderRestService = llmProviderRestServiceProvider.getIfAvailable();
        this.providerToolServiceDispatcher = providerToolServiceDispatcherProvider.getIfAvailable();
        this.reasoningContentHelper = reasoningContentHelperProvider.getIfAvailable();
        this.advisorChainFactory = advisorChainFactoryProvider.getIfAvailable();
        this.ragQueryRewriteHelper = ragQueryRewriteHelperProvider.getIfAvailable();
    }

    protected String tryProcessPromptSyncWithProviderToolService(String message, RobotProtobuf robot) {
        if (providerToolServiceDispatcher == null) {
            return null;
        }
        return providerToolServiceDispatcher.tryDispatch(robot, message,
                providerToolRuntimeContextHolder.get(),
                this::processSyncForIntentRecognition);
    }

    protected boolean tryProcessPromptSseWithProviderToolService(Prompt prompt, RobotProtobuf robot,
            MessageProtobuf messageProtobufQuery, MessageProtobuf messageProtobufReply,
            List<RobotContent.SourceReference> sourceReferences, SseEmitter emitter) {
        if (providerToolServiceDispatcher == null) {
            return false;
        }
        String userMessage = messageProtobufQuery != null
                ? providerToolServiceDispatcher.extractLikelyUserMessage(messageProtobufQuery.getContent())
                : null;
        if (!StringUtils.hasText(userMessage)) {
            userMessage = flattenPromptText(prompt);
        }
        if (!StringUtils.hasText(userMessage)) {
            return false;
        }

        String answer = providerToolServiceDispatcher.tryDispatch(robot, userMessage,
                providerToolRuntimeContextHolder.get(),
                this::processSyncForIntentRecognition);
        if (!StringUtils.hasText(answer)) {
            return false;
        }

        String provider = providerToolServiceDispatcher.resolveToolExecutionProvider(robot);
        String model = providerToolServiceDispatcher.resolveToolExecutionModel(robot);
        sseMessageHelper.sendStreamStartMessage(messageProtobufQuery, messageProtobufReply, emitter,
                I18Consts.I18N_THINKING);
        sseMessageHelper.sendStreamMessage(messageProtobufQuery, messageProtobufReply, emitter, answer, null,
                sourceReferences);
        sseMessageHelper.sendStreamEndMessage(messageProtobufQuery, messageProtobufReply, emitter, 0, 0, 0, prompt,
                provider, model);
        return true;
    }

    /**
     * Adapter to pass the structured sync processor to external helpers.
     */
    private <T> T processSyncForIntentRecognition(String query, RobotProtobuf robot, String provider,
            String model, Class<T> outputClass) {
        return processSyncRequest(query, robot, provider, model, outputClass);
    }

    private String flattenPromptText(Prompt prompt) {
        return promptHelper != null ? promptHelper.flattenPromptText(prompt) : null;
    }

    protected <T extends ToolCallingChatOptions> T applyRobotToolCallbacks(T options, RobotLlm llm) {
        return applyRobotToolCallbacks(options, llm, null, null);
    }

    /**
     * 带访客身份的回调注入重载（规划 2026-11-25 §4.1）。
     *
     * <p>从 {@code robot.orgUid} 与 {@code messageProtobufQuery.thread.topic}（客服类 4 段
     * topic 末段）解析访客业务标识，写入 toolContext {@code visitorUid}，供受控订单/物流
     * 工具做服务端作用域校验。SSE 是 reactor 异步线程，不能用 ThreadLocal，随 ChatOptions
     * 显式传递。topic 末段只是"待验证候选"：工具侧必须经 OrderVisitorScopeResolver 与
     * VisitorEntity 匹配后才生效（规划 3.1）。</p>
     *
     * <p>请求归属键 {@code robotUid/orgUid/threadUid/messageUid} 与
     * {@link #withProviderToolRuntimeContext} 口径一致，同样必须写入 toolContext：普通 Spring AI
     * 回调链路只读 toolContext，不读 provider-native 的 ThreadLocal，缺失时受控工具会因
     * orgUid 为空而失败关闭。</p>
     */
    protected <T extends ToolCallingChatOptions> T applyRobotToolCallbacks(T options, RobotLlm llm,
            RobotProtobuf robot, MessageProtobuf messageProtobufQuery) {
        if (options == null || llm == null || robotToolCallbackResolver == null) {
            return options;
        }

        List<ToolCallback> toolCallbacks = robotToolCallbackResolver.resolveToolCallbacks(
                llm.getTools(), DEFAULT_MAX_TOOL_INVOCATIONS);
        if (toolCallbacks.isEmpty()) {
            return options;
        }

        ToolCallingChatOptions.Builder<?> builder = options.mutate();
        builder.toolCallbacks(toolCallbacks);
        if (StringUtils.hasText(llm.getTextProvider())) {
            builder.toolContext("provider", llm.getTextProvider());
        }
        if (StringUtils.hasText(llm.getTextModel())) {
            builder.toolContext("model", llm.getTextModel());
        }
        // 工具选择模式固定 auto：不再向 toolContext / provider ChatOptions 写入 toolChoice，
        // 各 provider 保持默认 auto 行为，由模型自行决定是否调用工具。
        // 便于审计记录追溯本次请求的上限配置（实际拦截在 AuditedToolCallback 内）
        builder.toolContext("maxToolInvocations", DEFAULT_MAX_TOOL_INVOCATIONS);
        if (robot != null) {
            if (StringUtils.hasText(robot.getUid())) {
                builder.toolContext("robotUid", robot.getUid());
            }
            if (StringUtils.hasText(robot.getOrgUid())) {
                builder.toolContext("orgUid", robot.getOrgUid());
            }
        }
        if (messageProtobufQuery != null) {
            if (StringUtils.hasText(messageProtobufQuery.getUid())) {
                builder.toolContext("messageUid", messageProtobufQuery.getUid());
            }
            if (messageProtobufQuery.getThread() != null
                    && StringUtils.hasText(messageProtobufQuery.getThread().getUid())) {
                builder.toolContext("threadUid", messageProtobufQuery.getThread().getUid());
            }
        }
        String visitorUid = extractVisitorUidFromMessage(robot, messageProtobufQuery);
        if (StringUtils.hasText(visitorUid)) {
            // 访客候选标识：工具侧须再与服务端 VisitorEntity 匹配验证
            builder.toolContext("visitorUid", visitorUid);
        }
        // 各 options 实现的 mutate() 均返回构建同一具体类型的 Builder，
        // 运行时类型与入参 T 一致；接口 build() 声明返回基类型，编译器无法证明，需抑制告警
        @SuppressWarnings("unchecked")
        T built = (T) builder.build();
        return built;
    }

    /** 提取访客候选 visitorUid：orgUid 缺失或 topic 非客服 4 段形态时返回 null。 */
    private String extractVisitorUidFromMessage(RobotProtobuf robot, MessageProtobuf messageProtobufQuery) {
        if (robot == null || !StringUtils.hasText(robot.getOrgUid())
                || messageProtobufQuery == null || messageProtobufQuery.getThread() == null) {
            return null;
        }
        return TopicUtils.getVisitorUidFromThreadTopic(messageProtobufQuery.getThread().getTopic());
    }

    protected String extractReasoningContent(Generation generation, AssistantMessage assistantMessage) {
        if (reasoningContentHelper == null) {
            return null;
        }
        return reasoningContentHelper.extractReasoningContent(generation, assistantMessage);
    }

    @Override
    public void sendSseMessage(String query, RobotProtobuf robot, MessageProtobuf messageProtobufQuery,
            MessageProtobuf messageProtobufReply, SseEmitter emitter) {
        Assert.hasText(query, "Query must not be empty");
        Assert.notNull(emitter, "SseEmitter must not be null");

        boolean kbEnabled = StringUtils.hasText(robot.getKbUid()) && robot.getKbEnabled();

        // 知识库未启用:直接基于提示词走 LLM 流式
        if (!kbEnabled) {
            log.info("知识库未启用或未指定知识库UID");
            // 检查 LLM 是否配置
            if (robot.getLlm() == null) {
                log.error("robot.getLlm() 为 null,无法处理请求");
                String answer = I18Consts.I18N_ROBOT_PROCESSING_ERROR;
                answer = resolveDefaultAnswer(query, robot, messageProtobufQuery, messageProtobufReply, true, answer);
                String robotStreamContent = promptHelper.createRobotStreamContentAnswer(query, answer,
                        new ArrayList<>(), robot);
                sseMessageHelper.sendStreamMessage(
                        messageProtobufQuery,
                        messageProtobufReply,
                        emitter,
                        robotStreamContent,
                        null,
                        null,
                        true,
                        true,
                        true);
                return;
            } else if (robot.getLlm().getEnabled()) {
                // 开启大模型对话，且无知识库：根据配置决定是否使用 LLM 回答
                boolean useLlmWhenKbEmpty = robot.getLlm() != null
                        && Boolean.TRUE.equals(robot.getLlm().getUseLlmWhenKbEmpty());
                if (useLlmWhenKbEmpty) {
                    sseMessageHelper.processPromptSseWithContext(this, query, "", robot, messageProtobufQuery,
                            messageProtobufReply, new ArrayList<>(), emitter, "无知识库");
                } else {
                    // 配置为不使用 LLM：直接返回默认回复
                    String answer = resolveDefaultAnswer(query, robot, messageProtobufQuery, messageProtobufReply, true,
                            resolveRobotDefaultReply(robot));
                    sseMessageHelper.sendDefaultReplySse(query, answer, robot, messageProtobufQuery,
                            messageProtobufReply, emitter);
                }
            } else {
                // 未开启大模型对话，且无知识库：直接返回默认回复并结束 SSE
                String answer = resolveDefaultAnswer(query, robot, messageProtobufQuery, messageProtobufReply, true,
                        resolveRobotDefaultReply(robot));
                sseMessageHelper.sendDefaultReplySse(query, answer, robot, messageProtobufQuery, messageProtobufReply,
                        emitter);
            }

            return;
        }

        boolean llmEnabled = robot.getLlm() != null && robot.getLlm().getEnabled();

        if (llmEnabled) {
            // 启用 LLM：聚合 KB 结果作为上下文提示词
            // SearchResultWithSources aggregated = knowledgeBaseSearchHelper
            // .rerankMergeTopK(knowledgeBaseSearchHelper.searchKnowledgeBaseWithSources(query,
            // robot), robot);
            SearchResultWithSources aggregated = searchKnowledgeBaseWithSourcesRag(query, robot,
                    extractConversationId(messageProtobufQuery),
                    messageProtobufQuery != null ? messageProtobufQuery.getUid() : null);
            List<FaqProtobuf> kbResults = aggregated.getSearchResults();
            List<RobotContent.SourceReference> sourceReferences = Boolean.TRUE.equals(robot.getKbSourceEnabled())
                    ? aggregated.getSourceReferences()
                    : new ArrayList<>();
            log.info("LLM 模式，KB 结果数 {}, 来源数 {}", kbResults.size(), sourceReferences.size());

            if (kbResults.isEmpty()) {
                // 未命中 KB：根据配置选择 默认回复 或 继续使用 LLM
                boolean useLlmWhenKbEmpty = robot.getLlm() != null
                        && Boolean.TRUE.equals(robot.getLlm().getUseLlmWhenKbEmpty());
                if (useLlmWhenKbEmpty) {
                    sseMessageHelper.processPromptSseWithContext(this, query, "", robot, messageProtobufQuery,
                            messageProtobufReply, new ArrayList<>(), emitter, "LLM+KB空");
                } else {
                    // 默认：返回默认回复(ROBOT_STREAM),并结束 SSE
                    String answer = resolveDefaultAnswer(query, robot, messageProtobufQuery, messageProtobufReply, true,
                            resolveRobotDefaultReply(robot));
                    sseMessageHelper.sendDefaultReplySse(query, answer, robot, messageProtobufQuery,
                            messageProtobufReply, emitter);
                }
                return;
            }

            String context = promptHelper.buildContextFromFaqs(kbResults);
            sseMessageHelper.processPromptSseWithContext(this, query, context, robot, messageProtobufQuery,
                    messageProtobufReply, sourceReferences, emitter, "LLM+KB");
            return;
        }

        // 未启用 LLM：直接使用 KB 搜索结果回复（ROBOT_STREAM），补充来源
        // SearchResultWithSources aggregated = knowledgeBaseSearchHelper
        // .rerankMergeTopK(knowledgeBaseSearchHelper.searchKnowledgeBaseWithSources(query,
        // robot), robot);
        SearchResultWithSources aggregated = searchKnowledgeBaseWithSourcesRag(query, robot,
                extractConversationId(messageProtobufQuery),
                messageProtobufQuery != null ? messageProtobufQuery.getUid() : null);
        List<FaqProtobuf> kbResults = aggregated.getSearchResults();
        List<RobotContent.SourceReference> sourceReferences = Boolean.TRUE.equals(robot.getKbSourceEnabled())
                ? aggregated.getSourceReferences()
                : new ArrayList<>();

        boolean isUnanswered;
        String answer;
        if (kbResults.isEmpty()) {
            isUnanswered = true;
            answer = resolveDefaultAnswer(query, robot, messageProtobufQuery, messageProtobufReply, true,
                    resolveRobotDefaultReply(robot));
        } else {
            FaqProtobuf firstFaq = kbResults.get(0);
            if (kbResults.size() > 1) {
                firstFaq.setRelatedFaqs(new ArrayList<>(kbResults.subList(1, kbResults.size())));
            }
            answer = firstFaq.toJson();
            isUnanswered = false;
        }

        StringBuilder contextBuilder = new StringBuilder();
        for (RobotContent.SourceReference source : sourceReferences) {
            contextBuilder.append("Source: ").append(source.getSourceName()).append("\n");
            contextBuilder.append("Content: ").append(source.getContentSummary()).append("\n\n");
        }

        RobotContent.RobotContentBuilder<?, ?> streamContentBuilder = RobotContent.builder()
                .question(query)
                .answer(answer)
                .regenerationContext(contextBuilder.toString())
                .kbUid(robot.getKbUid())
                .robotUid(robot.getUid());

        // 仅当显式开启来源展示时，才设置 sources
        if (Boolean.TRUE.equals(robot.getKbSourceEnabled())) {
            streamContentBuilder.sources(sourceReferences);
        }

        RobotContent streamContent = streamContentBuilder.build();
        sseMessageHelper.sendStreamMessage(
                messageProtobufQuery,
                messageProtobufReply,
                emitter,
                streamContent.toJson(),
                null,
                null,
                isUnanswered,
                true,
                true);
    }

    @Override
    public String sendSyncMessage(String query, RobotProtobuf robot, MessageProtobuf messageProtobufQuery,
            MessageProtobuf messageProtobufReply) {
        Assert.hasText(query, "Query must not be empty");
        Assert.notNull(robot, "Robot must not be null");
        Assert.notNull(messageProtobufQuery, "MessageProtobufQuery must not be null");
        Assert.notNull(messageProtobufReply, "MessageProtobufReply must not be null");

        long startedAtNanos = System.nanoTime();

        // Sync 路径 conversationId（threadTopic）经 ThreadLocal 传给下游 invokePromptSync，使 Memory Advisor 生效
        String conversationId = extractConversationId(messageProtobufQuery);
        conversationIdHolder.set(conversationId);

        try {
            boolean kbEnabled = StringUtils.hasText(robot.getKbUid()) && robot.getKbEnabled();
            boolean llmEnabled = robot.getLlm() != null && robot.getLlm().getEnabled();

            // 知识库未启用但 LLM 启用：用空上下文直接走 LLM
            if (!kbEnabled && llmEnabled) {
                List<Message> messages = promptHelper.buildMessagesForSync(query, "", robot, messageProtobufQuery);
                Prompt aiPrompt = promptHelper.toPrompt(messages);
                String response = withProviderToolRuntimeContext(robot, messageProtobufQuery,
                    () -> processPromptSync(aiPrompt, robot, messageProtobufQuery));
                PromptResult promptResult = new PromptResult(response, aiPrompt);

                // 用 StreamContent 包装同步回复
                RobotContent streamContent = RobotContent.builder()
                        .question(query)
                        .answer(promptResult.getResponse())
                        .kbUid(robot.getKbUid())
                        .robotUid(robot.getUid())
                        .build();

                messageProtobufReply.setContent(streamContent.toJson());
                messageProtobufReply.setType(MessageTypeEnum.ROBOT);

                String modelType = robot.getLlm() != null && robot.getLlm().getTextModel() != null
                        ? robot.getLlm().getTextModel()
                        : "";
                messagePersistenceHelper.persistMessage(messageProtobufQuery, messageProtobufReply, false,
                        elapsedMillis(startedAtNanos), 0, 0, 0,
                        promptResult.getPrompt(), "", modelType);
                messageSendService.sendProtobufMessage(messageProtobufReply);
                return promptResult.getResponse();
            }

            // 其余场景需要 KB 结果
            List<FaqProtobuf> kbResults = searchKnowledgeBaseRag(query, robot,
                    extractConversationId(messageProtobufQuery),
                    messageProtobufQuery != null ? messageProtobufQuery.getUid() : null);
            log.info("sendSyncMessage kbResults {}", kbResults.size());

            if (llmEnabled) {
                // LLM 启用：KB 为空→默认文本；KB 非空→带上下文调用 LLM
                if (kbResults.isEmpty()) {
                    boolean useLlmWhenKbEmpty = robot.getLlm() != null
                            && Boolean.TRUE.equals(robot.getLlm().getUseLlmWhenKbEmpty());
                    if (useLlmWhenKbEmpty) {
                        // 使用空上下文直接走 LLM
                        List<Message> messages = promptHelper.buildMessagesForSync(query, "", robot,
                                messageProtobufQuery);
                        Prompt aiPrompt = promptHelper.toPrompt(messages);
                        String response = withProviderToolRuntimeContext(robot, messageProtobufQuery,
                            () -> processPromptSync(aiPrompt, robot, messageProtobufQuery));
                        PromptResult promptResult = new PromptResult(response, aiPrompt);

                        RobotContent streamContent = RobotContent.builder()
                                .question(query)
                                .answer(promptResult.getResponse())
                                .kbUid(robot.getKbUid())
                                .robotUid(robot.getUid())
                                .build();

                        messageProtobufReply.setContent(streamContent.toJson());
                        messageProtobufReply.setType(MessageTypeEnum.ROBOT);
                        String modelType = robot.getLlm() != null && robot.getLlm().getTextModel() != null
                                ? robot.getLlm().getTextModel()
                                : "";
                        messagePersistenceHelper.persistMessage(messageProtobufQuery, messageProtobufReply, false,
                                elapsedMillis(startedAtNanos), 0, 0, 0,
                                promptResult.getPrompt(), "", modelType);
                        messageSendService.sendProtobufMessage(messageProtobufReply);
                        return promptResult.getResponse();
                    } else {
                        // 返回默认回复
                        String answer = resolveDefaultAnswer(query, robot, messageProtobufQuery, messageProtobufReply,
                                false,
                                resolveRobotDefaultReply(robot));
                        RobotContent streamContent = RobotContent.builder()
                                .question(query)
                                .answer(answer)
                                .kbUid(robot.getKbUid())
                                .robotUid(robot.getUid())
                                .build();
                        messageProtobufReply.setContent(streamContent.toJson());
                        messageProtobufReply.setType(MessageTypeEnum.ROBOT);
                        messagePersistenceHelper.persistMessage(messageProtobufQuery, messageProtobufReply, true,
                                elapsedMillis(startedAtNanos), 0, 0, 0, null, "", "");
                        messageSendService.sendProtobufMessage(messageProtobufReply);
                        return answer;
                    }
                } else {
                    String context = String.join("\n", kbResults.stream().map(faq -> faq.toJson()).toList());
                    List<Message> messages = promptHelper.buildMessagesForSync(query, context, robot,
                            messageProtobufQuery);
                    Prompt aiPrompt = promptHelper.toPrompt(messages);
                    String response = withProviderToolRuntimeContext(robot, messageProtobufQuery,
                            () -> processPromptSync(aiPrompt, robot, messageProtobufQuery));
                    PromptResult promptResult = new PromptResult(response, aiPrompt);

                    RobotContent streamContent = RobotContent.builder()
                            .question(query)
                            .answer(promptResult.getResponse())
                            .regenerationContext(context)
                            .kbUid(robot.getKbUid())
                            .robotUid(robot.getUid())
                            .build();

                    messageProtobufReply.setContent(streamContent.toJson());
                    messageProtobufReply.setType(MessageTypeEnum.ROBOT);
                    String modelType = robot.getLlm() != null && robot.getLlm().getTextModel() != null
                            ? robot.getLlm().getTextModel()
                            : "";
                    messagePersistenceHelper.persistMessage(messageProtobufQuery, messageProtobufReply, false,
                            elapsedMillis(startedAtNanos), 0, 0, 0,
                            promptResult.getPrompt(), "", modelType);
                    messageSendService.sendProtobufMessage(messageProtobufReply);
                    return promptResult.getResponse();
                }
            }

            // LLM 未启用：直接返回 KB 结果
            String answer;
            MessageTypeEnum messageType;
            boolean isUnanswered;
            if (kbResults.isEmpty()) {
                answer = resolveDefaultAnswer(query, robot, messageProtobufQuery, messageProtobufReply, false,
                        resolveRobotDefaultReply(robot));
                messageType = MessageTypeEnum.ROBOT;
                isUnanswered = true;
            } else {
                FaqProtobuf firstFaq = kbResults.get(0);
                if (kbResults.size() > 1) {
                    firstFaq.setRelatedFaqs(new ArrayList<>(kbResults.subList(1, kbResults.size())));
                }
                answer = firstFaq.toJson();
                messageType = MessageTypeEnum.FAQ_ANSWER;
                isUnanswered = false;
            }

            RobotContent streamContent = RobotContent.builder()
                    .question(query)
                    .answer(answer)
                    .kbUid(robot.getKbUid())
                    .robotUid(robot.getUid())
                    .build();

            messageProtobufReply.setContent(streamContent.toJson());
            messageProtobufReply.setType(messageType);
            messagePersistenceHelper.persistMessage(messageProtobufQuery, messageProtobufReply, isUnanswered,
                    elapsedMillis(startedAtNanos), 0, 0, 0, null, "", "");
            messageSendService.sendProtobufMessage(messageProtobufReply);
            return answer;
        } catch (Exception e) {
            log.error("Error in sendSyncMessage", e);
            String errorMessage = SseMessageHelper.resolveErrorText(e);
            RobotContent streamError = RobotContent.builder()
                    .question(query)
                    .answer("")
                    .reasonContent(errorMessage)
                    .kbUid(robot.getKbUid())
                    .robotUid(robot.getUid())
                    .build();
            messageProtobufReply.setContent(streamError.toJson());
            messageProtobufReply.setType(MessageTypeEnum.ROBOT_ERROR);
            messagePersistenceHelper.persistMessage(messageProtobufQuery, messageProtobufReply, true,
                    elapsedMillis(startedAtNanos), 0, 0, 0, null, "", "");
            messageSendService.sendProtobufMessage(messageProtobufReply);
            return errorMessage;
        } finally {
            // 清除 Sync 路径 conversationId ThreadLocal，避免线程池复用时串会话
            conversationIdHolder.remove();
        }
    }

    protected long elapsedMillis(long startedAtNanos) {
        long elapsedNanos = System.nanoTime() - startedAtNanos;
        return elapsedNanos > 0 ? elapsedNanos / 1_000_000L : 0L;
    }

    protected <T> T withProviderToolRuntimeContext(RobotProtobuf robot, MessageProtobuf messageProtobufQuery,
            ProviderToolInvocation<T> invocation) {
        Map<String, Object> previous = providerToolRuntimeContextHolder.get();
        Map<String, Object> context = new HashMap<>();
        if (previous != null && !previous.isEmpty()) {
            context.putAll(previous);
        }
        if (robot != null) {
            if (StringUtils.hasText(robot.getUid())) {
                context.put("robotUid", robot.getUid());
            }
            if (StringUtils.hasText(robot.getOrgUid())) {
                context.put("orgUid", robot.getOrgUid());
            }
        }
        if (messageProtobufQuery != null) {
            if (StringUtils.hasText(messageProtobufQuery.getUid())) {
                context.put("messageUid", messageProtobufQuery.getUid());
            }
            if (messageProtobufQuery.getThread() != null
                    && StringUtils.hasText(messageProtobufQuery.getThread().getUid())) {
                context.put("threadUid", messageProtobufQuery.getThread().getUid());
            }
            // 访客候选标识（规划 2026-11-25 §4.1）：客服 4 段 topic 末段；工具侧须再验证
            String visitorUid = TopicUtils.getVisitorUidFromThreadTopic(
                    messageProtobufQuery.getThread() != null ? messageProtobufQuery.getThread().getTopic() : null);
            if (StringUtils.hasText(visitorUid)) {
                context.put("visitorUid", visitorUid);
            }
        }

        providerToolRuntimeContextHolder.set(Collections.unmodifiableMap(context));
        try {
            return invocation.invoke();
        } finally {
            if (previous == null || previous.isEmpty()) {
                providerToolRuntimeContextHolder.remove();
            } else {
                providerToolRuntimeContextHolder.set(previous);
            }
        }
    }

    @Override
    public String processSyncRequest(String query, RobotProtobuf robot, boolean searchKnowledgeBase) {
        // 检查是否启用大模型
        if (robot.getLlm() == null || !robot.getLlm().getEnabled()) {
            log.warn("LLM未启用，无法处理直接LLM请求");
            return I18Consts.I18N_SORRY_LLM_DISABLED;
        }

        String prompt = robot.getLlm().getPrompt();
        log.info("处理直接LLM请求: query={}, prompt={}, robot={}, searchKnowledgeBase={}",
                query, prompt, robot.getUid(), searchKnowledgeBase);

        List<FaqProtobuf> searchResultList = new ArrayList<>();

        // 根据参数决定是否查询知识库
        if (searchKnowledgeBase) {
            searchResultList = searchKnowledgeBaseRag(query, robot);
            log.info("processDirectLlmRequest searchResultList {}", searchResultList);
        } else {
            log.info("跳过知识库查询，直接使用提示词处理");
        }

        // 构建提示词
        String context = "";
        if (!searchResultList.isEmpty()) {
            context = String.join("\n", searchResultList.stream().map(faq -> faq.toJson()).toList());
            log.info("processDirectLlmRequest context {}", context);
        }

        List<Message> messages = promptHelper.buildMessagesForSync(query, context, robot, null);
        Prompt aiPrompt = promptHelper.toPrompt(messages);

        // 调用子类实现的处理方法
        try {
            String response = withProviderToolRuntimeContext(robot, null,
                    () -> processPromptSync(aiPrompt, robot));
            log.info("processDirectLlmRequest response {}", response);
            if (response != null && response.contains("<think>")) {
                log.debug("processDirectLlmRequest 替换前的内容: {}", response);
                response = response.replaceAll("(?s)<think>.*?</think>", "");
                log.debug("processDirectLlmRequest 替换后的内容: {}", response);
            }
            return response;
        } catch (Exception e) {
            log.error("处理LLM请求失败", e);
            return I18Consts.I18N_SORRY_SERVICE_UNAVAILABLE;
        }
    }

    /**
     * 结构化输出：在保留现有 prompt 逻辑的前提下，
     * 通过 ChatClient.entity(outputClass) 直接将 LLM 输出转换为 POJO。
     *
     * <p>
     * 使用方需自行在 query 中加入 BeanOutputConverter.getFormat() 等格式约束。
     * </p>
     */
    public <T> T processSyncRequest(String query, RobotProtobuf robot, Class<T> outputClass) {
        return processSyncRequest(query, robot, null, null, outputClass);
    }

    protected <T> T processSyncRequest(String query, RobotProtobuf robot, String providerOverride,
            String modelOverride, Class<T> outputClass) {
        Assert.hasText(query, "Query must not be empty");
        Assert.notNull(outputClass, "OutputClass must not be null");

        // 检查是否启用大模型
        if (robot.getLlm() == null || !robot.getLlm().getEnabled()) {
            log.warn("LLM未启用，无法处理直接LLM请求");
            return null;
        }

        String prompt = robot.getLlm().getPrompt();
        log.info("处理直接LLM请求(结构化): query={}, prompt={}, robot={}, outputClass={}",
                query, prompt, robot.getUid(), outputClass.getSimpleName());

        StringBuilder aiPrompt = new StringBuilder();
        if (StringUtils.hasText(prompt)) {
            aiPrompt.append(prompt);
        } else {
            aiPrompt.append(I18Consts.I18N_CONTEXT_BASED_ANSWER);
            aiPrompt.append(query);
        }

        try {
            if (chatClientInfoService == null) {
                throw new IllegalStateException("ChatClientInfoService is not available");
            }

            String provider = StringUtils.hasText(providerOverride)
                    ? providerOverride.trim()
                    : (robot != null && robot.getLlm() != null && StringUtils.hasText(robot.getLlm().getTextProvider())
                            ? robot.getLlm().getTextProvider()
                            : null);

            ChatClient chatClient = StringUtils.hasText(provider)
                    ? chatClientInfoService.getChatClientByProvider(provider)
                    : null;
            if (chatClient == null) {
                chatClient = chatClientInfoService.getPrimaryChatClient();
            }

            if (chatClient == null) {
                throw new IllegalStateException("ChatClient is not available for provider: " + provider);
            }

            Prompt structuredPrompt = StringUtils.hasText(modelOverride)
                    ? new Prompt(List.of(new SystemMessage(aiPrompt.toString()), new UserMessage(query)),
                            ChatOptions.builder().model(modelOverride.trim()).build())
                    : new Prompt(List.of(new SystemMessage(aiPrompt.toString()), new UserMessage(query)));
            return chatClient.prompt(structuredPrompt).call().entity(outputClass);
        } catch (Exception e) {
            log.error("处理LLM请求失败(结构化)", e);
            return null;
        }
    }

    protected Prompt processPromptWithOptions(Prompt prompt, ChatOptions options) {
        if (prompt == null || options == null) {
            return prompt;
        }
        return new Prompt(prompt.getInstructions(), options);
    }

    protected Prompt buildUserOnlyPrompt(String message, ChatOptions options) {
        return options != null ? new Prompt(List.of(new UserMessage(message)), options)
                : new Prompt(List.of(new UserMessage(message)));
    }

    /**
     * 构建 ChatClient（保留旧签名，向后兼容）。
     *
     * <p>内部委托给 {@link #createChatClient(ChatModel, Prompt, RobotProtobuf)}，
     * 以 {@code robot=null} 调用，即不注入任何 Advisor，行为与改造前完全一致。</p>
     *
     * @deprecated 请改用 {@link #createChatClient(ChatModel, Prompt, RobotProtobuf)}，
     *             以便根据机器人配置注入 SafeGuard / Logging / Memory 等 Advisor。
     */
    @Deprecated
    protected ChatClient createChatClient(ChatModel chatModel, Prompt prompt) {
        return createChatClient(chatModel, prompt, null);
    }

    /**
     * 构建 ChatClient 并根据机器人配置注入 Advisor 链。
     *
     * <p>当 {@code robot != null} 时，会调用 {@link #buildAdvisorChain(RobotProtobuf)}
     * 组装 Advisor 链（SafeGuard / ReReading / Logging / Memory 等），并通过
     * {@link ChatClient.Builder#defaultAdvisors(java.util.List)} 注入；当
     * {@code robot == null} 时 {@link #buildAdvisorChain(RobotProtobuf)} 返回空 list，
     * 行为与改造前完全一致，保证向后兼容。</p>
     *
     * <p>子类无需逐一手动修改调用点：旧签名 {@link #createChatClient(ChatModel, Prompt)}
     * 已 {@code @Deprecated} 并委托本方法；按 provider 分批迁移到本重载即可逐步启用 Advisor。</p>
     */
    protected ChatClient createChatClient(ChatModel chatModel, Prompt prompt, RobotProtobuf robot) {
        Assert.notNull(chatModel, "ChatModel must not be null");

        ChatClient.Builder builder = chatClientBuilderFactory != null
            ? chatClientBuilderFactory.builder(chatModel)
            : ChatClient.builder(chatModel);
        if (prompt != null && prompt.getOptions() != null) {
            builder = builder.defaultOptions(defaultOptionsBuilderWithoutToolCallbacks(prompt.getOptions()));
        }
        // 注入 Advisor 链（根据 RobotProtobuf 配置，robot=null 时返回空 list，完全向后兼容）
        List<Advisor> advisors = buildAdvisorChain(robot);
        if (!advisors.isEmpty()) {
            builder = builder.defaultAdvisors(advisors);
        }
        return builder.build();
    }

    /**
     * 组装 Advisor 链（委托给 {@link AdvisorChainFactory}）。
     *
     * <p>实现细节（SafeGuard / ReReading / Logging / Memory 组装、敏感词缓存、order 推导等）
     * 已抽取到 {@link AdvisorChainFactory}，基类仅保留此委托入口以便子类按需 override。</p>
     *
     * <p>当工厂 bean 不存在（测试环境等）时返回空 list，保证行为零变化。</p>
     *
     * @param robot 机器人配置（含 llm 配置）；{@code null} 表示不注入任何 Advisor
     * @return 组装后的 Advisor 链；无 Advisor 时返回空 list
     */
    protected List<Advisor> buildAdvisorChain(RobotProtobuf robot) {
        if (advisorChainFactory == null) {
            return Collections.emptyList();
        }
        return advisorChainFactory.buildAdvisorChain(robot);
    }

    /**
     * 由 prompt options 派生 ChatClient 的 defaultOptions Builder，但去掉 toolCallbacks（其余字段原样保留）。
     *
     * <p>Spring AI 合并 ChatOptions 时对 {@code toolCallbacks} 是 {@code addAll} 拼接而非覆盖：
     * 运行时 prompt options 与 defaultOptions 各带一份回调，合并后同一工具会被发送两份。
     * DeepSeek 等严格校验的 provider 会直接拒绝（{@code 400 "Tool names must be unique"}）。
     * 工具回调统一只由 prompt options（随请求携带 toolContext）提供，defaultOptions 不再重复携带。</p>
     */
    private static ChatOptions.Builder<?> defaultOptionsBuilderWithoutToolCallbacks(ChatOptions options) {
        if (options instanceof ToolCallingChatOptions toolCallingOptions
                && toolCallingOptions.getToolCallbacks() != null
                && !toolCallingOptions.getToolCallbacks().isEmpty()) {
            try {
                return toolCallingOptions.mutate().toolCallbacks(Collections.emptyList());
            } catch (RuntimeException ex) {
                // 极端 provider 的 Builder 不支持置空回调时退回原 options，不阻断对话
                log.debug("Failed to strip toolCallbacks from default options: {}", ex.getMessage());
            }
        }
        return options.mutate();
    }

    // ===== 阶段4：RAG Query 增强（KB 检索前改写/扩展 query，不替代 KB 搜索）=====
    // 以下两个方法仅在 robot.llm.ragRewriteEnabled/ragMultiQueryEnabled=true 时生效，
    // 否则（含 ragQueryRewriteHelper==null）直接委托 KnowledgeBaseSearchHelper，行为零变化。

    /**
     * 带 RAG Query 增强的 KB 检索（带来源引用）。
     *
     * <p>开关关闭或 {@code ragQueryRewriteHelper} 不可用时，等价于
     * {@code knowledgeBaseSearchHelper.searchKnowledgeBaseWithSources(query, robot)}。</p>
     */
    protected SearchResultWithSources searchKnowledgeBaseWithSourcesRag(String query, RobotProtobuf robot) {
        return searchKnowledgeBaseWithSourcesRag(query, robot, null, null);
    }

    /**
     * 带 RAG Query 增强的 KB 检索（带来源引用，含上下文用于持久化记录）。
     *
     * <p>开关关闭或 {@code ragQueryRewriteHelper} 不可用时，等价于
     * {@code knowledgeBaseSearchHelper.searchKnowledgeBaseWithSources(query, robot)}。</p>
     *
     * @param threadTopic 会话主题（可为空，用于 RAG 记录持久化）
     * @param messageUid  触发消息 UID（可为空，用于 RAG 记录持久化）
     */
    protected SearchResultWithSources searchKnowledgeBaseWithSourcesRag(String query, RobotProtobuf robot,
            String threadTopic, String messageUid) {
        if (ragQueryRewriteHelper == null) {
            // 诊断：helper bean 未注入时给出明确警告（避免静默降级难以排查）
            log.warn("searchKnowledgeBaseWithSourcesRag: ragQueryRewriteHelper is null (bean not injected), "
                    + "falling back to plain KB search. RAG switches will NOT take effect.");
            return kbaseSearchHelper.searchKnowledgeBaseWithSources(query, robot);
        }
        return ragQueryRewriteHelper.searchWithRagEnhancement(query, robot, threadTopic, messageUid);
    }

    /**
     * 带 RAG Query 增强的 KB 检索（仅 Faq 列表，兼容返回 {@code List<FaqProtobuf>} 的调用点）。
     *
     * <p>开关关闭或 {@code ragQueryRewriteHelper} 不可用时，等价于
     * {@code knowledgeBaseSearchHelper.searchKnowledgeBase(query, robot)}。</p>
     */
    protected List<FaqProtobuf> searchKnowledgeBaseRag(String query, RobotProtobuf robot) {
        return searchKnowledgeBaseRag(query, robot, null, null);
    }

    /**
     * 带 RAG Query 增强的 KB 检索（仅 Faq 列表，含上下文用于持久化记录）。
     *
     * <p>开关关闭或 {@code ragQueryRewriteHelper} 不可用时，等价于
     * {@code knowledgeBaseSearchHelper.searchKnowledgeBase(query, robot)}。</p>
     *
     * @param threadTopic 会话主题（可为空，用于 RAG 记录持久化）
     * @param messageUid  触发消息 UID（可为空，用于 RAG 记录持久化）
     */
    protected List<FaqProtobuf> searchKnowledgeBaseRag(String query, RobotProtobuf robot,
            String threadTopic, String messageUid) {
        if (ragQueryRewriteHelper == null) {
            log.warn("searchKnowledgeBaseRag: ragQueryRewriteHelper is null (bean not injected), "
                    + "falling back to plain KB search. RAG switches will NOT take effect.");
            return kbaseSearchHelper.searchKnowledgeBase(query, robot);
        }
        return ragQueryRewriteHelper.searchKnowledgeBaseWithRag(query, robot, threadTopic, messageUid);
    }

    /**
     * 从 messageProtobuf 提取 conversationId，供 Memory Advisor 按会话隔离记忆。
     * <p>优先取 {@code thread.uid}：同一 topic 下可能存在多个 thread（访客端 forceNewThread 新建会话），
     * 若按 topic 作为记忆键，新会话会继承旧会话的 AI 记忆。仅在消息未携带 thread.uid 时回退到 topic，
     * 以兼容存量数据。</p>
     * messageProtobufQuery 或其 thread 为 null 时返回 null（健康检查、无 thread 请求走无记忆路径）。
     */
    protected String extractConversationId(MessageProtobuf messageProtobufQuery) {
        if (messageProtobufQuery == null || messageProtobufQuery.getThread() == null) {
            return null;
        }
        String threadUid = messageProtobufQuery.getThread().getUid();
        return StringUtils.hasText(threadUid) ? threadUid : messageProtobufQuery.getThread().getTopic();
    }

    /**
     * 在 ThreadLocal 中设置 Sync 路径的 conversationId，并执行 invocation，结束后清除。
     * 供 sendSyncMessage 等同步入口使用，使下游 2 参 invokePromptSync 自动获得 conversationId。
     */
    protected <T> T withConversationId(String conversationId, ProviderToolInvocation<T> invocation) {
        String previous = conversationIdHolder.get();
        if (StringUtils.hasText(conversationId)) {
            conversationIdHolder.set(conversationId);
        } else {
            conversationIdHolder.remove();
        }
        try {
            return invocation.invoke();
        } finally {
            if (previous != null) {
                conversationIdHolder.set(previous);
            } else {
                conversationIdHolder.remove();
            }
        }
    }

    /**
     * 同步调用（2 参）。conversationId 从 {@link #conversationIdHolder} ThreadLocal 读取（Sync 路径）。
     *
     * <p>Sync 是同步同线程，sendSyncMessage 在入口设置 ThreadLocal，本方法读取后传给 3 参重载。
     * SSE 不走本方法（异步跨线程，ThreadLocal 不可靠），用显式 {@link #invokePromptStream(ChatClient, Prompt, String)}。</p>
     */
    protected ChatResponse invokePromptSync(ChatClient chatClient, Prompt prompt) {
        return invokePromptSync(chatClient, prompt, conversationIdHolder.get());
    }

    /**
     * 同步调用并可选地传入 conversationId（用于 Memory Advisor 的会话隔离）。
     *
     * <p>conversationId 为空时自动兜底为一次性随机 ID：当 advisor 链包含 SessionMemoryAdvisor
     * （robot.llm.memoryEnabled=true）时，Spring AI 要求 CONVERSATION_ID 非空，否则 Assert 直接抛
     * IllegalArgumentException 导致整个请求失败（2026-09-14 子租户 robot_agent 同步任务报错根因）。
     * 一次性随机 ID 语义等同“无记忆”：读取历史为空、不与其他会话串扰。</p>
     *
     * @param conversationId 会话标识，约定取 {@code threadTopic}（与 PromptHelper 手动历史同键，见规划 v3.2）
     */
    protected ChatResponse invokePromptSync(ChatClient chatClient, Prompt prompt, String conversationId) {
        Assert.notNull(chatClient, "ChatClient must not be null");
        var request = prompt != null ? chatClient.prompt(prompt) : chatClient.prompt();
        request = request.advisors(
                a -> a.param(MemoryAdvisor.CONVERSATION_ID, resolveConversationIdOrDefault(conversationId)));
        return request.call().chatResponse();
    }

    protected ChatResponse invokePromptSync(ChatModel chatModel, Prompt prompt) {
        return invokePromptSync(createChatClient(chatModel, prompt), prompt);
    }

    protected Flux<ChatResponse> invokePromptStream(ChatClient chatClient, Prompt prompt) {
        return invokePromptStream(chatClient, prompt, null);
    }

    /**
     * 流式调用并可选地传入 conversationId（用于 Memory Advisor 的会话隔离）。
     *
     * <p>conversationId 为空时兜底一次性随机 ID，语义等同“无记忆”，原因见
     * {@link #invokePromptSync(ChatClient, Prompt, String)}。</p>
     */
    protected Flux<ChatResponse> invokePromptStream(ChatClient chatClient, Prompt prompt, String conversationId) {
        Assert.notNull(chatClient, "ChatClient must not be null");
        var request = prompt != null ? chatClient.prompt(prompt) : chatClient.prompt();
        request = request.advisors(
                a -> a.param(MemoryAdvisor.CONVERSATION_ID, resolveConversationIdOrDefault(conversationId)));
        return request.stream().chatResponse();
    }

    /**
     * conversationId 为空时的兜底：生成一次性随机会话 ID。
     *
     * <p>SessionMemoryAdvisor 处于 advisor 链时要求 CONVERSATION_ID 非空；一次性随机 ID 读取历史为空、
     * 不与其他会话串扰（仅在记忆表落当前请求的两条记录）。</p>
     */
    private static String resolveConversationIdOrDefault(String conversationId) {
        return StringUtils.hasText(conversationId) ? conversationId
                : "oneshot-" + java.util.UUID.randomUUID();
    }

    protected Flux<ChatResponse> invokePromptStream(ChatModel chatModel, Prompt prompt) {
        return invokePromptStream(createChatClient(chatModel, prompt), prompt);
    }

    protected String processPromptSync(Prompt prompt, RobotProtobuf robot) {
        return processPromptSync(promptHelper != null ? promptHelper.flattenPromptText(prompt) : null, robot);
    }

    /**
     * 带消息上下文的同步 Prompt 处理重载。
     *
     * <p>
     * 默认委托给两参 {@link #processPromptSync(Prompt, RobotProtobuf)}，因此所有既有 provider 子类
     * 行为不变。需要按访客身份构建 options（例如把 {@code visitorUid}/{@code orgUid} 写入
     * {@code toolContext}）的 provider 可 override 本方法。
     * </p>
     * <p>
     * 与 SSE 不同，同步链路是同线程调用，但 Spring AI 的 {@code ToolCallback} 需要显式的
     * {@code toolContext}（ThreadLocal 不可替代），故由 {@link #sendSyncMessage} 把其持有的
     * {@code messageProtobufQuery} 经此重载传入子类。
     * </p>
     *
     * @param prompt               请求 prompt
     * @param robot                机器人
     * @param messageProtobufQuery 当前用户消息（含 thread/visitor 信息），可为 null
     * @return 回复文本
     */
    protected String processPromptSync(Prompt prompt, RobotProtobuf robot, MessageProtobuf messageProtobufQuery) {
        return processPromptSync(prompt, robot);
    }

    protected abstract void processPromptSse(Prompt prompt, RobotProtobuf robot, MessageProtobuf messageProtobufQuery,
            MessageProtobuf messageProtobufReply, List<RobotContent.SourceReference> sourceReferences,
            SseEmitter emitter);

    protected String resolveDefaultAnswer(String query, RobotProtobuf robot, MessageProtobuf messageProtobufQuery,
            MessageProtobuf messageProtobufReply, boolean streaming, String defaultAnswer) {
        return defaultAnswer;
    }

    protected String resolveRobotDefaultReply(RobotProtobuf robot) {
        String reply = robot.getLlm() != null && robot.getLlm().getDefaultReply() != null
                ? robot.getLlm().getDefaultReply()
                : I18Consts.I18N_ROBOT_DEFAULT_REPLY;
        // 将 i18n key（如 "i18n.robot.noreply"）解析为本地化文本，避免 key 直接泄漏给前端
        // return I18nTextResolver.resolveIfKey(reply);
        return reply;
    }

    @FunctionalInterface
    protected interface ProviderToolInvocation<T> {
        T invoke();
    }

    // 带prompt参数的抽象方法重载
    protected abstract String processPromptSync(String message, RobotProtobuf robot);

}