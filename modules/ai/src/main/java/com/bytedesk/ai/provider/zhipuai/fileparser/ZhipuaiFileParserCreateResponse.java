package com.bytedesk.ai.provider.zhipuai.fileparser;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiFileParserCreateResponse(Boolean success, String message,
        @JsonProperty("task_id") String taskId) {
}
