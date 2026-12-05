package com.bytedesk.ai.provider.zhipuai.agent;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 智能体对话请求
 * {@code POST /api/v1/agents}
 * https://docs.bigmodel.cn/api-reference/agent-api/智能体对话
 *
 * <p>
 * {@code messages[].content} 为 oneOf（string / 内容块对象 / 内容块数组），用 {@code Object} 透传以保持官方结构。
 * </p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiAgentChatRequest(
        @JsonProperty("agent_id") String agentId,
        @JsonProperty("messages") List<Message> messages,
        @JsonProperty("custom_variables") Map<String, Object> customVariables,
        @JsonProperty("stream") Boolean stream,
        @JsonProperty("request_id") String requestId,
        @JsonProperty("user_id") String userId) {

    public static Builder builder() {
        return new Builder();
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Message(
            @JsonProperty("role") String role,
            @JsonProperty("content") Object content) {

        public static Message user(String text) {
            return new Message("user", text);
        }

        public static Message user(Object content) {
            return new Message("user", content);
        }
    }

    /** 内容块：text / image_url / file_url / audio_url / video_url */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ContentPart(
            @JsonProperty("type") String type,
            @JsonProperty("text") String text,
            @JsonProperty("image_url") Map<String, Object> imageUrl,
            @JsonProperty("file_url") Map<String, Object> fileUrl,
            @JsonProperty("audio_url") Map<String, Object> audioUrl,
            @JsonProperty("video_url") Map<String, Object> videoUrl) {

        public static ContentPart text(String text) {
            return new ContentPart("text", text, null, null, null, null);
        }

        public static ContentPart imageUrl(String url) {
            return new ContentPart("image_url", null, Map.of("url", url), null, null, null);
        }

        public static ContentPart fileUrl(String url) {
            return new ContentPart("file_url", null, null, Map.of("url", url), null, null);
        }

        public static ContentPart audioUrl(String url) {
            return new ContentPart("audio_url", null, null, null, Map.of("url", url), null);
        }

        public static ContentPart videoUrl(String url) {
            return new ContentPart("video_url", null, null, null, null, Map.of("url", url));
        }
    }

    public static class Builder {

        private String agentId;
        private List<Message> messages;
        private Map<String, Object> customVariables;
        private Boolean stream;
        private String requestId;
        private String userId;

        public Builder agentId(String agentId) {
            this.agentId = agentId;
            return this;
        }

        public Builder messages(List<Message> messages) {
            this.messages = messages;
            return this;
        }

        public Builder customVariables(Map<String, Object> customVariables) {
            this.customVariables = customVariables;
            return this;
        }

        public Builder stream(Boolean stream) {
            this.stream = stream;
            return this;
        }

        public Builder requestId(String requestId) {
            this.requestId = requestId;
            return this;
        }

        public Builder userId(String userId) {
            this.userId = userId;
            return this;
        }

        public ZhipuaiAgentChatRequest build() {
            return new ZhipuaiAgentChatRequest(agentId, messages, customVariables, stream, requestId, userId);
        }
    }
}
