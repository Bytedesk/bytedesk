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
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 对话补全 请求（直连 HTTP，替代 z-ai-sdk {@code ChatCompletionCreateParams}）。
 *
 * <p>
 * https://docs.bigmodel.cn/api-reference/模型-api/对话补全
 * </p>
 * <p>
 * {@code messages[].content} 为 oneOf（string / 内容块数组），用 {@code Object} 透传；
 * {@code tools} 同样为 oneOf（function / web_search / retrieval），用 {@code Map} 透传。
 * </p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiChatCompletionRequest(
        @JsonProperty("model") String model,
        @JsonProperty("messages") List<ZhipuaiChatMessage> messages,
        @JsonProperty("request_id") String requestId,
        @JsonProperty("stream") Boolean stream,
        @JsonProperty("temperature") Double temperature,
        @JsonProperty("top_p") Double topP,
        @JsonProperty("max_tokens") Integer maxTokens,
        @JsonProperty("stop") List<String> stop,
        @JsonProperty("tools") List<Map<String, Object>> tools,
        @JsonProperty("tool_choice") Object toolChoice,
        @JsonProperty("thinking") Map<String, Object> thinking,
        @JsonProperty("meta") Map<String, Object> meta,
        @JsonProperty("user_id") String userId) {

    public static Builder builder() {
        return new Builder();
    }

    /** 以当前值为起点复制一份 Builder，便于改写个别字段（如强制 stream / thinking）。 */
    public Builder toBuilder() {
        return new Builder()
                .model(model)
                .messages(messages)
                .requestId(requestId)
                .stream(stream)
                .temperature(temperature)
                .topP(topP)
                .maxTokens(maxTokens)
                .stop(stop)
                .tools(tools)
                .toolChoice(toolChoice)
                .thinking(thinking)
                .meta(meta)
                .userId(userId);
    }

    public static class Builder {

        private String model;

        private List<ZhipuaiChatMessage> messages;

        private String requestId;

        private Boolean stream;

        private Double temperature;

        private Double topP;

        private Integer maxTokens;

        private List<String> stop;

        private List<Map<String, Object>> tools;

        private Object toolChoice;

        private Map<String, Object> thinking;

        private Map<String, Object> meta;

        private String userId;

        public Builder model(String model) {
            this.model = model;
            return this;
        }

        public Builder messages(List<ZhipuaiChatMessage> messages) {
            this.messages = messages;
            return this;
        }

        public Builder requestId(String requestId) {
            this.requestId = requestId;
            return this;
        }

        public Builder stream(Boolean stream) {
            this.stream = stream;
            return this;
        }

        public Builder temperature(Double temperature) {
            this.temperature = temperature;
            return this;
        }

        public Builder topP(Double topP) {
            this.topP = topP;
            return this;
        }

        public Builder maxTokens(Integer maxTokens) {
            this.maxTokens = maxTokens;
            return this;
        }

        public Builder stop(List<String> stop) {
            this.stop = stop;
            return this;
        }

        public Builder tools(List<Map<String, Object>> tools) {
            this.tools = tools;
            return this;
        }

        public Builder toolChoice(Object toolChoice) {
            this.toolChoice = toolChoice;
            return this;
        }

        public Builder thinking(Map<String, Object> thinking) {
            this.thinking = thinking;
            return this;
        }

        public Builder meta(Map<String, Object> meta) {
            this.meta = meta;
            return this;
        }

        public Builder userId(String userId) {
            this.userId = userId;
            return this;
        }

        public ZhipuaiChatCompletionRequest build() {
            return new ZhipuaiChatCompletionRequest(model, messages, requestId, stream, temperature, topP,
                    maxTokens, stop, tools, toolChoice, thinking, meta, userId);
        }
    }
}
