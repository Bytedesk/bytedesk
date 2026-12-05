package com.bytedesk.ai.provider.zhipuai.fileparser;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiFileParserResultResponse(String status, String message, String content,
        @JsonProperty("task_id") String taskId,
        @JsonProperty("parsing_result_url") String parsingResultUrl) {
}
