package com.bytedesk.ai.provider.zhipuai.knowledge;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiKnowledgeOmniRequest(
        Boolean multimodal, List<Knowledge> knows, String query,
        @JsonProperty("multimodal_parts") List<MultimodalPart> multimodalParts,
        @JsonProperty("top_k") Integer topK, @JsonProperty("top_n") Integer topN,
        @JsonProperty("recall_method") String recallMethod, @JsonProperty("recall_ratio") Double recallRatio,
        @JsonProperty("enable_rerank") Boolean enableRerank, @JsonProperty("enable_rewrite") Boolean enableRewrite,
        @JsonProperty("enable_expansion") Boolean enableExpansion,
        @JsonProperty("similarity_threshold") Double similarityThreshold,
        List<Message> messages, @JsonProperty("search_filters") Map<String, Object> searchFilters) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Knowledge(String id, @JsonProperty("doc_ids") List<String> documentIds) {
    }

    public record MultimodalPart(String type, String url) {
    }

    public record Message(String role, String content) {
    }
}
