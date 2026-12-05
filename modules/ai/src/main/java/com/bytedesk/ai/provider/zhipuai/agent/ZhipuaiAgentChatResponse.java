package com.bytedesk.ai.provider.zhipuai.agent;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 智能体对话响应（同步；流式时每个 SSE data 为同形分片）
 * https://docs.bigmodel.cn/api-reference/agent-api/智能体对话
 *
 * <p>
 * {@code choices[].messages[]} 为智能体生成的消息列表，{@code content} 可能为 string 或内容块数组，
 * 用 {@code Object} 透传。上游错误体为 {@code {"error":{"code":"...","message":"..."}}}。
 * </p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiAgentChatResponse(
        @JsonProperty("id") String id,
        @JsonProperty("request_id") String requestId,
        @JsonProperty("created") Long created,
        @JsonProperty("agent_id") String agentId,
        @JsonProperty("conversation_id") String conversationId,
        @JsonProperty("async_id") String asyncId,
        @JsonProperty("choices") List<Choice> choices,
        @JsonProperty("usage") Map<String, Object> usage,
        @JsonProperty("error") ErrorBody error) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Choice(
            @JsonProperty("index") Integer index,
            @JsonProperty("finish_reason") String finishReason,
            @JsonProperty("messages") List<Message> messages) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(
            @JsonProperty("role") String role,
            @JsonProperty("content") Object content,
            @JsonProperty("tool_calls") List<Map<String, Object>> toolCalls) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ErrorBody(
            @JsonProperty("code") String code,
            @JsonProperty("message") String message) {

        public String describe() {
            return code != null ? code + ": " + message : message;
        }
    }

    public boolean isError() {
        return error != null;
    }

    /** 拼接所有 choice 的第一条消息文本，无则空串 */
    public String firstText() {
        if (choices == null || choices.isEmpty() || choices.get(0) == null || choices.get(0).messages() == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Message message : choices.get(0).messages()) {
            if (message != null && message.content() != null) {
                sb.append(message.content());
            }
        }
        return sb.toString();
    }
}
