package com.bytedesk.ai.provider.zhipuai.agent;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 智能体异步结果查询请求
 * {@code POST /api/v1/agents/async-result}
 * https://docs.bigmodel.cn/api-reference/agent-api/异步结果
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiAgentAsyncResultRequest(
        @JsonProperty("async_id") String asyncId,
        @JsonProperty("agent_id") String agentId) {

    public static ZhipuaiAgentAsyncResultRequest of(String asyncId, String agentId) {
        return new ZhipuaiAgentAsyncResultRequest(asyncId, agentId);
    }
}
