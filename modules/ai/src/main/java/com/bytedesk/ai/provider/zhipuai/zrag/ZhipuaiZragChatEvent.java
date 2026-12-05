package com.bytedesk.ai.provider.zhipuai.zrag;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 问答 Agent 流式事件（SSE {@code data:} 为本对象的 JSON）
 * https://docs.bigmodel.cn/api-reference/agent-api/问答-agent-对话（流式）
 *
 * <p>
 * {@code type} ∈ session_created / reasoning / thought / tool_call / tool_result / answer / done / error；
 * {@code data} 为 string 或结构随 {@code type} 变化的对象，用 {@code Object} 透传。
 * 流终止事件为 {@code done}（正常，含 messageId + usage）与 {@code error}。
 * </p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiZragChatEvent(
        @JsonProperty("type") String type,
        @JsonProperty("sessionId") String sessionId,
        @JsonProperty("messageId") String messageId,
        @JsonProperty("data") Object data,
        @JsonProperty("usage") Map<String, Object> usage) {

    public static final String TYPE_SESSION_CREATED = "session_created";

    public static final String TYPE_REASONING = "reasoning";

    public static final String TYPE_THOUGHT = "thought";

    public static final String TYPE_TOOL_CALL = "tool_call";

    public static final String TYPE_TOOL_RESULT = "tool_result";

    public static final String TYPE_ANSWER = "answer";

    public static final String TYPE_DONE = "done";

    public static final String TYPE_ERROR = "error";

    /** 终止事件：收到其中任一即表示流结束 */
    public static final java.util.List<String> TERMINAL_TYPES = java.util.List.of(TYPE_DONE, TYPE_ERROR);

    public boolean isTerminal() {
        return type != null && TERMINAL_TYPES.contains(type);
    }

    public boolean isError() {
        return TYPE_ERROR.equals(type);
    }

    /** {@code data} 为字符串时的便捷读取（answer / reasoning 等）；非字符串返回 null */
    public String dataAsText() {
        return data instanceof String text ? text : null;
    }

    /** {@code data} 为对象时的便捷读取（tool_call / tool_result / error）；非对象返回 null */
    @SuppressWarnings("unchecked")
    public Map<String, Object> dataAsMap() {
        return data instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }
}
