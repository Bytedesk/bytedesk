package com.bytedesk.ai.provider.zhipuai.agent;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 智能体对话历史请求
 * {@code POST /api/v1/agents/conversation}（官方当前仅支持 {@code slides_glm_agent}）
 * https://docs.bigmodel.cn/api-reference/agent-api/对话历史
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiAgentHistoryRequest(
        @JsonProperty("agent_id") String agentId,
        @JsonProperty("conversation_id") String conversationId,
        @JsonProperty("custom_variables") Map<String, Object> customVariables) {

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {

        private String agentId;
        private String conversationId;
        private Map<String, Object> customVariables;

        public Builder agentId(String agentId) {
            this.agentId = agentId;
            return this;
        }

        public Builder conversationId(String conversationId) {
            this.conversationId = conversationId;
            return this;
        }

        public Builder customVariables(Map<String, Object> customVariables) {
            this.customVariables = customVariables;
            return this;
        }

        public ZhipuaiAgentHistoryRequest build() {
            return new ZhipuaiAgentHistoryRequest(agentId, conversationId, customVariables);
        }
    }

    /** 便捷构造：仅含 pdf 导出开关与页范围 */
    public static ZhipuaiAgentHistoryRequest slides(String agentId, String conversationId, boolean includePdf,
            List<Map<String, Object>> pages) {
        Map<String, Object> variables = new java.util.HashMap<>();
        variables.put("include_pdf", includePdf);
        if (pages != null) {
            variables.put("pages", pages);
        }
        return builder().agentId(agentId).conversationId(conversationId).customVariables(variables).build();
    }
}
