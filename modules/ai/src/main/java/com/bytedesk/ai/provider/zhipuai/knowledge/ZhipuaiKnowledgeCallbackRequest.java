package com.bytedesk.ai.provider.zhipuai.knowledge;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiKnowledgeCallbackRequest(@JsonProperty("callback_url") String callbackUrl,
        @JsonProperty("callback_header") Map<String, String> callbackHeader) {
}
