package com.bytedesk.ai.provider.zhipuai.knowledge;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiKnowledgeRetrieveRequest(
        @JsonProperty("request_id") String requestId,
        String query,
        @JsonProperty("knowledge_ids") List<String> knowledgeIds,
        @JsonProperty("document_ids") List<String> documentIds,
        @JsonProperty("top_k") Integer topK,
        @JsonProperty("top_n") Integer topN,
        @JsonProperty("recall_method") String recallMethod,
        @JsonProperty("recall_ratio") Integer recallRatio,
        @JsonProperty("rerank_status") Integer rerankStatus,
        @JsonProperty("rerank_model") String rerankModel,
        @JsonProperty("fractional_threshold") Double fractionalThreshold) {
}
