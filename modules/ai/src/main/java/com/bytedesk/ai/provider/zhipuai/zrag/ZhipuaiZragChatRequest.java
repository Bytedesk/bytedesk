package com.bytedesk.ai.provider.zhipuai.zrag;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 问答 Agent 流式对话请求
 * {@code POST /api/zrag/agent/chat}（基址 {@code /api/zrag}）
 * https://docs.bigmodel.cn/api-reference/agent-api/问答-agent-对话（流式）
 *
 * <p>
 * 基于 ReAct 推理引擎；{@code messages[].role} 官方当前仅支持 {@code user}，
 * {@code content} 为 string 或多模态内容块数组，用 {@code Object} 透传。
 * </p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiZragChatRequest(
        @JsonProperty("messages") List<Message> messages,
        @JsonProperty("model") String model,
        @JsonProperty("temperature") Double temperature,
        @JsonProperty("max_steps") Integer maxSteps,
        @JsonProperty("retrieval") Retrieval retrieval,
        @JsonProperty("enable_thinking") Boolean enableThinking) {

    public static final String DEFAULT_MODEL = "glm-5v-turbo";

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

        public static Message user(List<ContentPart> parts) {
            return new Message("user", parts);
        }
    }

    /** 多模态内容块：text / image_url */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ContentPart(
            @JsonProperty("type") String type,
            @JsonProperty("text") String text,
            @JsonProperty("image_url") Map<String, Object> imageUrl) {

        public static ContentPart text(String text) {
            return new ContentPart("text", text, null);
        }

        public static ContentPart imageUrl(String url) {
            return new ContentPart("image_url", null, Map.of("url", url));
        }
    }

    /** 检索预设参数；{@code know_ids} 必填 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Retrieval(
            @JsonProperty("know_ids") List<String> knowIds,
            @JsonProperty("top_k") Integer topK,
            @JsonProperty("top_n") Integer topN,
            @JsonProperty("enable_rerank") Boolean enableRerank,
            @JsonProperty("similarity_threshold") Double similarityThreshold) {

        public static Retrieval of(String... knowIds) {
            return new Retrieval(List.of(knowIds), null, null, null, null);
        }

        public static Retrieval of(List<String> knowIds) {
            return new Retrieval(knowIds, null, null, null, null);
        }
    }

    public static class Builder {

        private List<Message> messages;
        private String model = DEFAULT_MODEL;
        private Double temperature;
        private Integer maxSteps;
        private Retrieval retrieval;
        private Boolean enableThinking;

        public Builder messages(List<Message> messages) {
            this.messages = messages;
            return this;
        }

        public Builder model(String model) {
            this.model = model;
            return this;
        }

        public Builder temperature(Double temperature) {
            this.temperature = temperature;
            return this;
        }

        public Builder maxSteps(Integer maxSteps) {
            this.maxSteps = maxSteps;
            return this;
        }

        public Builder retrieval(Retrieval retrieval) {
            this.retrieval = retrieval;
            return this;
        }

        public Builder enableThinking(Boolean enableThinking) {
            this.enableThinking = enableThinking;
            return this;
        }

        public ZhipuaiZragChatRequest build() {
            return new ZhipuaiZragChatRequest(messages, model, temperature, maxSteps, retrieval, enableThinking);
        }
    }
}
