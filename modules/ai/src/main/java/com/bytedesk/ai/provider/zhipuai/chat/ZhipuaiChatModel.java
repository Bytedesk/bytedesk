/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 13:15:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.chat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.observation.ChatModelObservationConvention;
import org.springframework.ai.chat.observation.ChatModelObservationDocumentation;
import org.springframework.ai.chat.observation.DefaultChatModelObservationConvention;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiChatMessage.ZhipuaiToolCall;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.contextpropagation.ObservationThreadLocalAccessor;
import org.jspecify.annotations.Nullable;
import reactor.core.publisher.Flux;

/**
 * 智谱 AI ChatModel 适配层（直连 HTTP，不依赖 z-ai-sdk）。
 *
 * <p>2026-12-02（规划 P0 SDK 替代）：底层由 {@code ZhipuAiClient.chat()} 换为
 * {@link ZhipuaiApi}（RestClient），对外 {@link ChatModel} 契约与 bean 名
 * {@code bytedeskZhipuaiChatModel} 不变；以下能力逐项保持原行为：</p>
 * <ul>
 *   <li>内置手动观测（{@link ChatModelObservationDocumentation#CHAT_MODEL_OPERATION}），
 *       使 zhipuai 调用产生 {@code gen_ai_client_operation_seconds} 与
 *       {@code gen_ai_client_token_usage_total} 指标</li>
 *   <li>工具调用：{@link ToolCallingManager#resolveToolDefinitions} → {@code tools[]}；
 *       响应 {@code tool_calls[]} → Spring AI {@code AssistantMessage.ToolCall}
 *       （执行由框架 ToolCallingAdvisor 外部化，同 DashScopeChatModel 模式）</li>
 *   <li>思考模式：runtime options 为 {@link ZhipuaiChatOptions} 且 enableThinking 非 null 时
 *       设置 {@code thinking.type}(enabled/disabled)</li>
 *   <li>多模态：USER 消息文本经 {@link ZhipuaiContentParser#parseUserContents} 解析
 *       图片/视频/文件/音频 JSON（本地回环 URL 自动转 base64）</li>
 *   <li>reasoning_content：message/delta 的 reasoningContent 写入 AssistantMessage
 *       metadata key {@code reasoningContent}（{@code ReasoningContentHelper} 契约）</li>
 *   <li>TOOL 消息回填：{@link ToolResponseMessage} → role=tool + tool_call_id</li>
 * </ul>
 */
public class ZhipuaiChatModel implements ChatModel {

    private static final String DEFAULT_MODEL = "glm-4.5-flash";

    private static final String PROVIDER = "zhipuai";

    private static final ChatModelObservationConvention DEFAULT_OBSERVATION_CONVENTION =
            new DefaultChatModelObservationConvention();

    /** 工具调用管理器缺省值（同 MoonshotChatModel / DashScopeChatModel，仅用于解析工具定义）。 */
    private static final ToolCallingManager DEFAULT_TOOL_CALLING_MANAGER = ToolCallingManager.builder().build();

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final ZhipuaiApi api;

    private final ChatOptions defaultOptions;

    private final ObservationRegistry observationRegistry;

    private final ToolCallingManager toolCallingManager;

    private ChatModelObservationConvention observationConvention = DEFAULT_OBSERVATION_CONVENTION;

    public ZhipuaiChatModel(ZhipuaiApi api, ChatOptions defaultOptions) {
        this(api, defaultOptions, ObservationRegistry.NOOP);
    }

    public ZhipuaiChatModel(ZhipuaiApi api, ChatOptions defaultOptions, ObservationRegistry observationRegistry) {
        this(api, defaultOptions, observationRegistry, DEFAULT_TOOL_CALLING_MANAGER);
    }

    public ZhipuaiChatModel(ZhipuaiApi api, ChatOptions defaultOptions,
            ObservationRegistry observationRegistry, ToolCallingManager toolCallingManager) {
        Assert.notNull(api, "api cannot be null");
        Assert.notNull(defaultOptions, "defaultOptions cannot be null");
        Assert.notNull(observationRegistry, "observationRegistry cannot be null");
        Assert.notNull(toolCallingManager, "toolCallingManager cannot be null");
        this.api = api;
        this.defaultOptions = defaultOptions instanceof ZhipuaiChatOptions ? defaultOptions
                : ZhipuaiChatOptions.builder().combineWith(defaultOptions.mutate())
                        .topK(defaultOptions.getTopK())
                        .frequencyPenalty(defaultOptions.getFrequencyPenalty())
                        .presencePenalty(defaultOptions.getPresencePenalty())
                        .build();
        this.observationRegistry = observationRegistry;
        this.toolCallingManager = toolCallingManager;
    }

    public void setObservationConvention(ChatModelObservationConvention observationConvention) {
        this.observationConvention = observationConvention;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        ChatModelObservationContext observationContext = ChatModelObservationContext.builder()
                .prompt(prompt)
                .provider(PROVIDER)
                .build();

        return ChatModelObservationDocumentation.CHAT_MODEL_OPERATION
                .observation(this.observationConvention, DEFAULT_OBSERVATION_CONVENTION,
                        () -> observationContext, this.observationRegistry)
                .observe(() -> {
                    try {
                        ZhipuaiChatCompletion response = api.chatCompletion(createRequest(prompt, false));
                        ChatResponse chatResponse = toChatResponse(response);
                        observationContext.setResponse(chatResponse);
                        return chatResponse;
                    } catch (Exception e) {
                        observationContext.setError(e);
                        throw new IllegalStateException("ZhipuAI chat call failed", e);
                    }
                });
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.deferContextual(contextView -> {
            ChatModelObservationContext observationContext = ChatModelObservationContext.builder()
                    .prompt(prompt)
                    .provider(PROVIDER)
                    .build();

            Observation observation = ChatModelObservationDocumentation.CHAT_MODEL_OPERATION
                    .observation(this.observationConvention, DEFAULT_OBSERVATION_CONVENTION,
                            () -> observationContext, this.observationRegistry)
                    .parentObservation(contextView.getOrDefault(ObservationThreadLocalAccessor.KEY, null))
                    .start();

            return Flux.<ChatResponse>create(sink -> {
                ZhipuaiApi.ChatStream stream;
                Map<Integer, Map<Integer, StreamToolCall>> pendingToolCalls = new HashMap<>();
                try {
                    stream = api.chatCompletionStream(createRequest(prompt, true),
                            chunk -> sink.next(toStreamChatResponse(chunk, pendingToolCalls)),
                            sink::error,
                            () -> {
                                if (pendingToolCalls.isEmpty()) {
                                    sink.complete();
                                } else {
                                    sink.error(new IllegalStateException("ZhipuAI stream ended with incomplete tool calls"));
                                }
                            });
                } catch (Exception e) {
                    observation.error(e);
                    observation.stop();
                    sink.error(new IllegalStateException("ZhipuAI chat stream failed", e));
                    return;
                }
                sink.onCancel(stream::close);
                sink.onDispose(() -> {
                    if (!stream.isClosed()) {
                        stream.close();
                    }
                });
            })
                    .doOnNext(observationContext::setResponse)
                    .doOnError(observation::error)
                    .doFinally(signal -> observation.stop());
        });
    }

    @Override
    public ChatOptions getOptions() {
        return this.defaultOptions;
    }

    private ZhipuaiChatCompletionRequest createRequest(Prompt prompt, boolean stream) {
        ChatOptions options = mergeOptions(prompt.getOptions());
        ZhipuaiChatCompletionRequest.Builder builder = ZhipuaiChatCompletionRequest.builder()
                .model(StringUtils.hasText(options.getModel()) ? options.getModel() : DEFAULT_MODEL)
                .stream(stream)
                .messages(toMessages(prompt.getInstructions()))
                .temperature(options.getTemperature())
                .topP(options.getTopP())
                .maxTokens(options.getMaxTokens());
        if (options.getStopSequences() != null && !options.getStopSequences().isEmpty()) {
            builder.stop(options.getStopSequences());
        }
        // 思考模式：ZhipuaiChatOptions.enableThinking 三态（null=不设置；true/false=enabled/disabled）
        ChatOptions providerOptions = prompt.getOptions() instanceof ZhipuaiChatOptions
                ? prompt.getOptions() : this.defaultOptions;
        if (providerOptions instanceof ZhipuaiChatOptions zhipuaiOptions
                && zhipuaiOptions.getEnableThinking() != null) {
            builder.thinking(Map.of("type", Boolean.TRUE.equals(zhipuaiOptions.getEnableThinking()) ? "enabled" : "disabled"));
        }
        // 工具定义：runtime ToolCallingChatOptions → ToolDefinition → tools[]
        ChatOptions toolOptions = prompt.getOptions() instanceof ToolCallingChatOptions
                ? prompt.getOptions() : this.defaultOptions;
        List<ToolDefinition> toolDefinitions = resolveToolDefinitions(toolOptions);
        if (!CollectionUtils.isEmpty(toolDefinitions)) {
            builder.tools(toZaiTools(toolDefinitions));
            // 工具选择模式：auto/none/required 透传 tool_choice
            if (providerOptions instanceof ZhipuaiChatOptions zhipuaiToolOptions
                    && StringUtils.hasText(zhipuaiToolOptions.getToolChoice())) {
                builder.toolChoice(zhipuaiToolOptions.getToolChoice());
            }
        }
        return builder.build();
    }

    /** 解析工具定义：runtime options 携带的 toolCallbacks/toolNames（默认 options 为泛型 ChatOptions，无工具）。 */
    private List<ToolDefinition> resolveToolDefinitions(ChatOptions runtimeOptions) {
        if (!(runtimeOptions instanceof ToolCallingChatOptions toolCallingOptions)) {
            return List.of();
        }
        ToolCallingChatOptions.validateToolCallbacks(toolCallingOptions.getToolCallbacks());
        List<ToolDefinition> definitions = this.toolCallingManager.resolveToolDefinitions(toolCallingOptions);
        return definitions != null ? definitions : List.of();
    }

    /** Spring AI {@link ToolDefinition} → 官方 {@code tools[]}（parameters 为 JSON 字符串，转 JsonNode）。 */
    private List<Map<String, Object>> toZaiTools(List<ToolDefinition> toolDefinitions) {
        List<Map<String, Object>> tools = new ArrayList<>();
        for (ToolDefinition toolDefinition : toolDefinitions) {
            Map<String, Object> function = new HashMap<>();
            function.put("name", toolDefinition.name());
            function.put("description", toolDefinition.description());
            function.put("parameters", parseSchema(toolDefinition.inputSchema()));
            Map<String, Object> tool = new HashMap<>();
            tool.put("type", "function");
            tool.put("function", function);
            tools.add(tool);
        }
        return tools;
    }

    private JsonNode parseSchema(String inputSchema) {
        if (!StringUtils.hasText(inputSchema)) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readTree(inputSchema);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid tool input schema", e);
        }
    }

    private ChatOptions mergeOptions(ChatOptions runtimeOptions) {
        if (runtimeOptions == null) {
            return this.defaultOptions;
        }
        return ChatOptions.builder()
                .model(StringUtils.hasText(runtimeOptions.getModel()) ? runtimeOptions.getModel() : this.defaultOptions.getModel())
                .temperature(runtimeOptions.getTemperature() != null ? runtimeOptions.getTemperature() : this.defaultOptions.getTemperature())
                .topP(runtimeOptions.getTopP() != null ? runtimeOptions.getTopP() : this.defaultOptions.getTopP())
                .maxTokens(runtimeOptions.getMaxTokens() != null ? runtimeOptions.getMaxTokens() : this.defaultOptions.getMaxTokens())
                .stopSequences(runtimeOptions.getStopSequences() != null ? runtimeOptions.getStopSequences() : this.defaultOptions.getStopSequences())
                .build();
    }

    private List<ZhipuaiChatMessage> toMessages(List<Message> messages) {
        List<ZhipuaiChatMessage> result = new ArrayList<>();
        for (Message message : messages) {
            switch (message.getMessageType()) {
                case SYSTEM -> result.add(ZhipuaiChatMessage.system(ZhipuaiContentParser.textContent(message.getText()).text()));
                case USER -> result.add(ZhipuaiChatMessage.user(ZhipuaiContentParser.parseUserContents(message.getText())));
                case ASSISTANT -> {
                    List<ZhipuaiToolCall> toolCalls = List.of();
                    if (message instanceof AssistantMessage assistantMessage
                            && !CollectionUtils.isEmpty(assistantMessage.getToolCalls())) {
                        toolCalls = toZaiToolCalls(assistantMessage.getToolCalls());
                    }
                    result.add(ZhipuaiChatMessage.assistant(
                            ZhipuaiContentParser.textContent(message.getText()).text(), toolCalls));
                }
                case TOOL -> {
                    if (message instanceof ToolResponseMessage toolResponseMessage) {
                        for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                            result.add(ZhipuaiChatMessage.tool(
                                    toolResponse.id() != null ? toolResponse.id() : "",
                                    toolResponse.name() != null ? toolResponse.name() : "",
                                    toolResponse.responseData() != null
                                            ? String.valueOf(toolResponse.responseData()) : ""));
                        }
                    }
                }
                default -> result.add(ZhipuaiChatMessage.user(ZhipuaiContentParser.parseUserContents(message.getText())));
            }
        }
        return result;
    }

    /** Spring AI {@link AssistantMessage.ToolCall} → 官方 {@code tool_calls[]}。 */
    private List<ZhipuaiToolCall> toZaiToolCalls(List<AssistantMessage.ToolCall> toolCalls) {
        List<ZhipuaiToolCall> result = new ArrayList<>();
        for (AssistantMessage.ToolCall toolCall : toolCalls) {
            result.add(new ZhipuaiToolCall(
                    toolCall.id() != null ? toolCall.id() : "",
                    toolCall.type() != null ? toolCall.type() : "function",
                    new ZhipuaiToolCall.Function(toolCall.name(),
                            toolCall.arguments() != null ? toolCall.arguments() : "{}")));
        }
        return result;
    }

    private ChatResponse toChatResponse(ZhipuaiChatCompletion data) {
        if (data == null) {
            throw new IllegalStateException("ZhipuAI returned an empty response");
        }
        if (data.isError()) {
            throw new IllegalStateException("ZhipuAI returned an error: " + data.error().describe());
        }
        if (data.choices() == null || data.choices().isEmpty()) {
            return new ChatResponse(List.of(), toMetadata(data));
        }
        List<Generation> generations = data.choices().stream()
                .map(this::toGeneration)
                .toList();
        return new ChatResponse(generations, toMetadata(data));
    }

    private Generation toGeneration(ZhipuaiChatCompletion.Choice choice) {
        String text = "";
        String reasoning = null;
        List<AssistantMessage.ToolCall> toolCalls = List.of();
        if (choice.message() != null) {
            ZhipuaiChatCompletion.Message message = choice.message();
            text = ZhipuaiContentParser.extractTextFromContent(message.content());
            reasoning = filterLiteralNull(message.reasoningContent());
            toolCalls = toSpringAiToolCalls(message.toolCalls());
        } else if (choice.delta() != null) {
            text = filterLiteralNull(choice.delta().content());
            reasoning = filterLiteralNull(choice.delta().reasoningContent());
        }
        AssistantMessage.Builder<?> builder = AssistantMessage.builder()
                .content(text != null ? text : "")
                .toolCalls(toolCalls)
                .media(List.of());
        if (StringUtils.hasText(reasoning)) {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("reasoningContent", reasoning);
            builder.properties(metadata);
        }
        return new Generation(builder.build(),
                ChatGenerationMetadata.builder().finishReason(choice.finishReason()).build());
    }

    /** 过滤字面量 "null"（部分模型在 reasoning-only chunk 下发字面量 null，沿用既有守卫）。 */
    private String filterLiteralNull(String s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        String trimmed = s.trim();
        return "null".equalsIgnoreCase(trimmed) ? null : s;
    }

    /** 官方 {@code tool_calls[]} → Spring AI {@link AssistantMessage.ToolCall}（arguments 为 JsonNode）。 */
    private List<AssistantMessage.ToolCall> toSpringAiToolCalls(List<ZhipuaiToolCall> toolCalls) {
        if (CollectionUtils.isEmpty(toolCalls)) {
            return List.of();
        }
        List<AssistantMessage.ToolCall> result = new ArrayList<>();
        for (ZhipuaiToolCall toolCall : toolCalls) {
            if (toolCall.function() == null) {
                continue;
            }
            String name = toolCall.function().name();
            Object value = toolCall.function().arguments();
            String arguments;
            try {
                arguments = value == null ? "{}"
                        : value instanceof String text ? text : OBJECT_MAPPER.writeValueAsString(value);
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException("Invalid tool call arguments", e);
            }
            result.add(new AssistantMessage.ToolCall(
                    toolCall.id() != null ? toolCall.id() : "",
                    toolCall.type() != null ? toolCall.type() : "function",
                    name != null ? name : "",
                    arguments));
        }
        return result;
    }

    private ChatResponse toStreamChatResponse(ZhipuaiChatCompletion data,
            Map<Integer, Map<Integer, StreamToolCall>> pending) {
        if (data.choices() == null || data.choices().isEmpty()) {
            return toChatResponse(data);
        }
        List<Generation> generations = new ArrayList<>();
        for (ZhipuaiChatCompletion.Choice choice : data.choices()) {
            int choiceIndex = choice.index() != null ? choice.index() : 0;
            if (choice.delta() != null && choice.delta().toolCalls() != null) {
                Map<Integer, StreamToolCall> calls = pending.computeIfAbsent(choiceIndex, key -> new TreeMap<>());
                int position = 0;
                for (ZhipuaiToolCall call : choice.delta().toolCalls()) {
                    int index = call.index() != null ? call.index() : position;
                    calls.computeIfAbsent(index, key -> new StreamToolCall()).append(call);
                    position++;
                }
            }
            Generation generation = toGeneration(choice);
            if (choice.finishReason() != null && pending.containsKey(choiceIndex)) {
                List<AssistantMessage.ToolCall> calls = pending.remove(choiceIndex).values().stream()
                        .map(call -> call.build()).toList();
                AssistantMessage original = generation.getOutput();
                AssistantMessage message = AssistantMessage.builder().content(original.getText())
                        .properties(original.getMetadata()).toolCalls(calls).media(List.of()).build();
                generation = new Generation(message, generation.getMetadata());
            }
            generations.add(generation);
        }
        return new ChatResponse(generations, toMetadata(data));
    }

    private static final class StreamToolCall {
        private @Nullable String id;
        private @Nullable String type;
        private final StringBuilder name = new StringBuilder();
        private final StringBuilder arguments = new StringBuilder();

        private void append(ZhipuaiToolCall call) {
            if (call.id() != null) {
                id = call.id();
            }
            if (call.type() != null) {
                type = call.type();
            }
            if (call.function() != null) {
                if (call.function().name() != null) {
                    name.append(call.function().name());
                }
                Object value = call.function().arguments();
                if (value instanceof String text) {
                    arguments.append(text);
                } else if (value != null) {
                    try {
                        arguments.append(OBJECT_MAPPER.writeValueAsString(value));
                    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                        throw new IllegalStateException("Invalid streamed tool call arguments", e);
                    }
                }
            }
        }

        public AssistantMessage.ToolCall build() {
            if (!StringUtils.hasText(id) || name.isEmpty()) {
                throw new IllegalStateException("Incomplete streamed ZhipuAI tool call");
            }
            return new AssistantMessage.ToolCall(id, type != null ? type : "function",
                    name.toString(), arguments.isEmpty() ? "{}" : arguments.toString());
        }
    }

    private ChatResponseMetadata toMetadata(ZhipuaiChatCompletion data) {
        org.springframework.ai.chat.metadata.Usage usage = toUsage(data.usage());
        return ChatResponseMetadata.builder()
                .id(data.requestId() != null ? data.requestId() : "")
                .model(data.model() != null ? data.model() : resolveDefaultModel())
                .usage(usage)
                .keyValue("prompt_tokens", usage.getPromptTokens())
                .keyValue("completion_tokens", usage.getCompletionTokens())
                .keyValue("total_tokens", usage.getTotalTokens())
                .build();
    }

    private org.springframework.ai.chat.metadata.Usage toUsage(ZhipuaiChatCompletion.Usage usage) {
        if (usage == null) {
            return new DefaultUsage(0, 0, 0);
        }
        return new DefaultUsage(usage.promptTokens(), usage.completionTokens(), usage.totalTokens());
    }

    private String resolveDefaultModel() {
        return StringUtils.hasText(this.defaultOptions.getModel()) ? this.defaultOptions.getModel() : DEFAULT_MODEL;
    }
}
