package com.bytedesk.ai.provider.zhipuai.knowledge;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiKnowledgeUrlUploadRequest(
        @JsonProperty("knowledge_id") String knowledgeId,
        @JsonProperty("upload_detail") List<UrlData> uploadDetail) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record UrlData(String url, @JsonProperty("knowledge_type") Integer knowledgeType,
            @JsonProperty("custom_separator") List<String> customSeparator,
            @JsonProperty("sentence_size") Integer sentenceSize,
            @JsonProperty("callback_url") String callbackUrl,
            @JsonProperty("callback_header") Map<String, String> callbackHeader) {
    }
}
