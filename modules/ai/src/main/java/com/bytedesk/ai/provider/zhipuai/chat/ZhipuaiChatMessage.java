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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 对话消息（替代 z-ai-sdk {@code ChatMessage}）。
 *
 * <p>
 * {@code content} 为 oneOf：string，或内容块数组（{@code [{type:"text",text}|{type:"image_url",image_url:{url}}|...]}），
 * 用 {@code Object} 透传以保持官方结构。
 * </p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiChatMessage(
        @JsonProperty("role") String role,
        @JsonProperty("content") Object content,
        @JsonProperty("name") String name,
        @JsonProperty("tool_call_id") String toolCallId,
        @JsonProperty("tool_calls") List<ZhipuaiToolCall> toolCalls) {

    public static ZhipuaiChatMessage system(String text) {
        return new ZhipuaiChatMessage("system", text, null, null, null);
    }

    public static ZhipuaiChatMessage user(String text) {
        return new ZhipuaiChatMessage("user", text, null, null, null);
    }

    /** 多模态用户消息：content 为内容块列表 */
    public static ZhipuaiChatMessage user(List<ZhipuaiContentPart> parts) {
        return new ZhipuaiChatMessage("user", parts, null, null, null);
    }

    public static ZhipuaiChatMessage assistant(String text, List<ZhipuaiToolCall> toolCalls) {
        return new ZhipuaiChatMessage("assistant", text, null, null, toolCalls);
    }

    public static ZhipuaiChatMessage tool(String toolCallId, String name, String content) {
        return new ZhipuaiChatMessage("tool", content, name, toolCallId, null);
    }

    @JsonIgnore
    public boolean isToolCall() {
        return toolCalls != null && !toolCalls.isEmpty();
    }

    /**
     * 内容块：text / image_url / video_url / file_url / audio_url 等。
     * 用 {@code type} + 扁平字段表达，序列化后与官方 oneOf 一致
     * （如 {@code {"type":"image_url","image_url":{"url":"..."}}}）。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ZhipuaiContentPart(
            @JsonProperty("type") String type,
            @JsonProperty("text") String text,
            @JsonProperty("image_url") Map<String, Object> imageUrl,
            @JsonProperty("video_url") Map<String, Object> videoUrl,
            @JsonProperty("file_url") Map<String, Object> fileUrl,
            @JsonProperty("audio_url") Map<String, Object> audioUrl) {

        public static ZhipuaiContentPart text(String text) {
            return new ZhipuaiContentPart("text", text, null, null, null, null);
        }

        public static ZhipuaiContentPart imageUrl(String url) {
            return new ZhipuaiContentPart("image_url", null, Map.of("url", url), null, null, null);
        }

        public static ZhipuaiContentPart videoUrl(String url) {
            return new ZhipuaiContentPart("video_url", null, null, Map.of("url", url), null, null);
        }

        public static ZhipuaiContentPart fileUrl(String url) {
            return new ZhipuaiContentPart("file_url", null, null, null, Map.of("url", url), null);
        }
    }

    /** 工具调用（响应 message.tool_calls[] / 请求 assistant.tool_calls[]）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ZhipuaiToolCall(
            @JsonProperty("index") Integer index,
            @JsonProperty("id") String id,
            @JsonProperty("type") String type,
            @JsonProperty("function") Function function) {

        public ZhipuaiToolCall(String id, String type, Function function) {
            this(null, id, type, function);
        }

        public static ZhipuaiToolCall of(String id, String name, String argumentsJson) {
            return new ZhipuaiToolCall(id, "function", new Function(name, argumentsJson));
        }

        @JsonInclude(JsonInclude.Include.NON_NULL)
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Function(
                @JsonProperty("name") String name,
                @JsonProperty("arguments") Object arguments) {

            public Function(String name, String arguments) {
                this(name, (Object) arguments);
            }
        }
    }
}
