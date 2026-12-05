/*
 * @Author: jackning 270580156@qq.com
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights to use the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 *
 */
package com.bytedesk.ai.springai.observability;

import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.observation.ToolCallingObservationContext;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationFilter;

/**
 * Langfuse 内容观测过滤器（规划 2026-11-30 §3.4 / Q6）。
 *
 * <p>仅在 {@code bytedesk.langfuse.content-enabled=true} 时注册（见 {@code LangfuseObservabilityConfig}），
 * 向 ChatModel / ToolCalling span 追加 {@code gen_ai.prompt} / {@code gen_ai.completion} /
 * {@code gen_ai.tool.*} 属性，供 Langfuse OTLP 映射读取。默认不注册，payload 不含任何内容。</p>
 *
 * <p><b>注意</b>：{@link ObservationFilter} 作用于当前 {@code ObservationRegistry} 的全部 handler，
 * 因此内容会随所有已启用的 tracing exporter 一并导出（Zipkin / Collector 同样可见），
 * 开启前须确认所有 exporter 的数据授权。</p>
 */
public class LangfuseContentObservationFilter implements ObservationFilter {

    /** Langfuse / OTel Gen AI 语义约定的内容键。 */
    public static final String PROMPT_KEY = "gen_ai.prompt";
    public static final String COMPLETION_KEY = "gen_ai.completion";
    public static final String TOOL_ARGS_KEY = "gen_ai.tool.call.arguments";
    public static final String TOOL_RESULT_KEY = "gen_ai.tool.call.result";
    /** Spring AI 官方文档定义的工具内容键（与 {@code spring.ai.tools.observations.include-content} 同名，便于通用后端识别）。 */
    public static final String SPRING_AI_TOOL_ARGS_KEY = "spring.ai.tool.call.arguments";
    public static final String SPRING_AI_TOOL_RESULT_KEY = "spring.ai.tool.call.result";

    /** 单条内容属性上限（字符），超出截断并记录，避免 span 过大。 */
    static final int MAX_CONTENT_LENGTH = 16_000;

    @Override
    public Observation.Context map(Observation.Context context) {
        if (context instanceof ChatModelObservationContext chatModelContext) {
            mapChatModel(chatModelContext);
        } else if (context instanceof ToolCallingObservationContext toolContext) {
            mapToolCalling(toolContext);
        }
        return context;
    }

    private void mapChatModel(ChatModelObservationContext context) {
        Prompt prompt = context.getRequest();
        if (prompt != null) {
            put(context, PROMPT_KEY, serializePrompt(prompt));
        }
        ChatResponse response = context.getResponse();
        if (response != null) {
            put(context, COMPLETION_KEY, serializeCompletion(response));
        }
    }

    private void mapToolCalling(ToolCallingObservationContext context) {
        String args = truncate(context.getToolCallArguments(), MAX_CONTENT_LENGTH);
        String result = truncate(context.getToolCallResult(), MAX_CONTENT_LENGTH);
        put(context, TOOL_ARGS_KEY, args);
        put(context, TOOL_RESULT_KEY, result);
        put(context, SPRING_AI_TOOL_ARGS_KEY, args);
        put(context, SPRING_AI_TOOL_RESULT_KEY, result);
    }

    private static void put(Observation.Context context, String key, String value) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        context.put(key, value);
    }

    /**
     * 序列化 prompt 消息为 {@code [role]: content} 多行文本。
     */
    static String serializePrompt(Prompt prompt) {
        List<Message> instructions = prompt.getInstructions();
        if (CollectionUtils.isEmpty(instructions)) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Message message : instructions) {
            String text = message.getText();
            if (!StringUtils.hasText(text)) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append('[').append(message.getMessageType().getValue()).append("]: ").append(text);
        }
        return sb.isEmpty() ? null : truncate(sb.toString(), MAX_CONTENT_LENGTH);
    }

    /**
     * 序列化 completion：拼接所有 generation 的 assistant 文本。
     */
    static String serializeCompletion(ChatResponse response) {
        List<Generation> results = response.getResults();
        if (CollectionUtils.isEmpty(results)) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Generation generation : results) {
            if (generation == null) {
                continue;
            }
            AssistantMessage output = generation.getOutput();
            if (output == null || !StringUtils.hasText(output.getText())) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append(output.getText());
        }
        return sb.isEmpty() ? null : truncate(sb.toString(), MAX_CONTENT_LENGTH);
    }

    static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max) + "...[truncated " + (value.length() - max) + " chars]";
    }
}
