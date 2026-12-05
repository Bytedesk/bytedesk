package com.bytedesk.ai.provider.zhipuai.agent;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 智能体对话历史响应
 * https://docs.bigmodel.cn/api-reference/agent-api/对话历史
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiAgentHistoryResponse(
        @JsonProperty("conversation_id") String conversationId,
        @JsonProperty("agent_id") String agentId,
        @JsonProperty("choices") List<Choice> choices,
        @JsonProperty("error") ZhipuaiAgentChatResponse.ErrorBody error) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Choice(
            @JsonProperty("index") Integer index,
            @JsonProperty("message") List<Message> message,
            @JsonProperty("messages") List<Message> messages) {

        /** 兼容 {@code message} / {@code messages} 两种字段名 */
        public List<Message> messagesOrDefault() {
            return messages != null ? messages : message;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(
            @JsonProperty("role") String role,
            @JsonProperty("content") Object content,
            @JsonProperty("content_list") List<Map<String, Object>> contentList) {
    }

    public boolean isError() {
        return error != null;
    }
}
