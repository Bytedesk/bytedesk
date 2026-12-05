/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.embedding;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 火山引擎方舟 多模态向量化 响应
 * https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization
 *
 * <pre>
 * {
 *   "id": "0217521333598639...",
 *   "model": "doubao-embedding-vision-251215",
 *   "object": "list",
 *   "created": 1752133360,
 *   "data": {
 *     "embedding": [-0.046875, ...],
 *     "sparse_embedding": [{"index": 1, "value": 0.0887}, ...],
 *     "object": "embedding"
 *   },
 *   "usage": {"prompt_tokens": 25, "total_tokens": 25}
 * }
 * </pre>
 *
 * <p>注意：与 OpenAI 风格 {@code /embeddings} 不同，本接口 {@code data} 为单个对象而非数组，
 * 所有输入项被压缩为一个统一向量表示。</p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ArkMultimodalEmbeddingResponse {

    /** 请求唯一 id */
    private String id;

    /** 实际使用的模型 */
    private String model;

    /** 固定为 {@code list} */
    private String object;

    /** 时间戳（秒） */
    private Long created;

    /** 向量数据 */
    private EmbeddingData data;

    /** token 用量 */
    private Usage usage;

    /**
     * 向量数据
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EmbeddingData {

        /** 稠密向量（所有版本默认返回） */
        private List<Double> embedding;

        /** 稀疏向量（仅 sparse_embedding.type=enabled 时返回，固定维度） */
        @JsonProperty("sparse_embedding")
        private List<SparseVectorItem> sparseEmbedding;

        /**
         * 多向量（仅 multi_embedding.type=enabled 时返回）：
         * 不传 compression 时为 {@code List<List<Double>>}，
         * 传入 compression=blosc2/zstd 时为压缩并 Base64 编码后的 {@code String}。
         */
        @JsonProperty("multi_embedding")
        private Object multiEmbedding;

        /** 固定为 {@code embedding} */
        private String object;
    }

    /**
     * 稀疏向量项
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SparseVectorItem {

        /** 非零维度下标 */
        private Integer index;

        /** 该维度取值 */
        private Double value;
    }

    /**
     * token 用量
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Usage {

        /** 输入 token 数 */
        @JsonProperty("prompt_tokens")
        private Integer promptTokens;

        /** 总 token 数 */
        @JsonProperty("total_tokens")
        private Integer totalTokens;

        /** 按模态拆分的 token 明细 */
        @JsonProperty("prompt_tokens_details")
        private PromptTokensDetails promptTokensDetails;
    }

    /**
     * 按模态拆分的 token 明细
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PromptTokensDetails {

        /** 图片 token 数 */
        @JsonProperty("image_tokens")
        private Integer imageTokens;

        /** 文本 token 数 */
        @JsonProperty("text_tokens")
        private Integer textTokens;

        /** 视频 token 数 */
        @JsonProperty("video_tokens")
        private Integer videoTokens;
    }
}
