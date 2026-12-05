package com.bytedesk.ai.provider.zhipuai.agent;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 智能体异步结果响应
 * https://docs.bigmodel.cn/api-reference/agent-api/异步结果
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiAgentAsyncResultResponse(
        @JsonProperty("agent_id") String agentId,
        @JsonProperty("async_id") String asyncId,
        @JsonProperty("status") String status,
        @JsonProperty("choices") List<ZhipuaiAgentChatResponse.Choice> choices,
        @JsonProperty("error") ZhipuaiAgentChatResponse.ErrorBody error) {

    public static final String STATUS_SUCCESS = "success";
    public static final String STATUS_FAILED = "failed";
    public static final String STATUS_PENDING = "pending";

    public boolean isSuccess() {
        return STATUS_SUCCESS.equals(status);
    }

    public boolean isPending() {
        return STATUS_PENDING.equals(status);
    }

    public boolean isError() {
        return error != null || STATUS_FAILED.equals(status);
    }
}
