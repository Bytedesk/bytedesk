/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.chat;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 对话补全 响应（同步与流式分片共用；替代 z-ai-sdk {@code ChatCompletionResponse} / {@code ModelData}）。
 *
 * <p>
 * 同步：{@code choices[].message{content, reasoning_content, tool_calls}}；
 * 流式：每个 SSE {@code data:} 为同形对象，{@code choices[].delta{content, reasoning_content, tool_calls}}。
 * 两者都可能带 {@code usage}（流式仅在最后一片，需 {@code stream_options.include_usage}）。
 * 上游错误体为 {@code {"error":{"code":"...","message":"..."}}}。
 * </p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiChatCompletion(
        @JsonProperty("id") String id,
        @JsonProperty("model") String model,
        @JsonProperty("request_id") String requestId,
        @JsonProperty("created") Long created,
        @JsonProperty("task_status") String taskStatus,
        @JsonProperty("choices") List<Choice> choices,
        @JsonProperty("usage") Usage usage,
        @JsonProperty("web_search") List<Map<String, Object>> webSearch,
        @JsonProperty("error") ErrorBody error) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Choice(
            @JsonProperty("index") Integer index,
            @JsonProperty("finish_reason") String finishReason,
            @JsonProperty("message") Message message,
            @JsonProperty("delta") Delta delta) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(
            @JsonProperty("role") String role,
            @JsonProperty("content") Object content,
            @JsonProperty("reasoning_content") String reasoningContent,
            @JsonProperty("tool_calls") List<ZhipuaiChatMessage.ZhipuaiToolCall> toolCalls) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Delta(
            @JsonProperty("role") String role,
            @JsonProperty("content") String content,
            @JsonProperty("reasoning_content") String reasoningContent,
            @JsonProperty("tool_calls") List<ZhipuaiChatMessage.ZhipuaiToolCall> toolCalls) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Usage(
            @JsonProperty("prompt_tokens") Integer promptTokens,
            @JsonProperty("completion_tokens") Integer completionTokens,
            @JsonProperty("total_tokens") Integer totalTokens) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ErrorBody(
            @JsonProperty("code") String code,
            @JsonProperty("message") String message) {

        public String describe() {
            return code != null ? code + ": " + message : message;
        }
    }

    /** 是否上游错误体（非 2xx 时 RestClient 抛异常；2xx 内嵌 error 时用此判断） */
    public boolean isError() {
        return error != null;
    }

    /** 取第一片的文本（同步 message 或流式 delta），无则空串 */
    public String firstText() {
        if (choices == null || choices.isEmpty()) {
            return "";
        }
        Choice choice = choices.get(0);
        if (choice.message() != null && choice.message().content() != null) {
            return String.valueOf(choice.message().content());
        }
        if (choice.delta() != null && choice.delta().content() != null) {
            return choice.delta().content();
        }
        return "";
    }
}
