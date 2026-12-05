package com.bytedesk.ai.provider.zhipuai.batch;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiBatch(String id, String object, String endpoint,
        @JsonProperty("input_file_id") String inputFileId,
        @JsonProperty("completion_window") String completionWindow, String status,
        @JsonProperty("output_file_id") String outputFileId, @JsonProperty("error_file_id") String errorFileId,
        @JsonProperty("created_at") Long createdAt, @JsonProperty("in_progress_at") Long inProgressAt,
        @JsonProperty("expires_at") Long expiresAt, @JsonProperty("finalizing_at") Long finalizingAt,
        @JsonProperty("completed_at") Long completedAt, @JsonProperty("failed_at") Long failedAt,
        @JsonProperty("expired_at") Long expiredAt, @JsonProperty("cancelling_at") Long cancellingAt,
        @JsonProperty("cancelled_at") Long cancelledAt, @JsonProperty("request_counts") Object requestCounts,
        Integer total, Integer completed, Integer failed, Map<String, Object> metadata) {
}
