package com.bytedesk.ai.provider.zhipuai.knowledge;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiKnowledgeRequest(
        @JsonProperty("embedding_id") Integer embeddingId,
        @JsonProperty("embedding_model") String embeddingModel,
        Integer contextual, String name, String description, String background, String icon,
        @JsonProperty("callback_url") String callbackUrl,
        @JsonProperty("callback_header") Map<String, String> callbackHeader) {
}
