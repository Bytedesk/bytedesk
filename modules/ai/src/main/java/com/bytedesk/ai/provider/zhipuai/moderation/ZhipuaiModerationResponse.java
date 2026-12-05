package com.bytedesk.ai.provider.zhipuai.moderation;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiModerationResponse(String id, Long created, @JsonProperty("request_id") String requestId,
        @JsonProperty("result_list") List<Result> resultList, Usage usage) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(@JsonProperty("content_type") String contentType,
            @JsonProperty("risk_level") String riskLevel, @JsonProperty("risk_type") List<String> riskType) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Usage(@JsonProperty("moderation_text") ModerationText moderationText) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModerationText(@JsonProperty("call_count") Double callCount) {
    }
}
