/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.embedding;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * DashScope 原生文本向量响应。
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Text Embedding Response")
public class DashscopeTextEmbeddingResponse {

    @Schema(description = "Upstream request id")
    private String requestId;

    @Schema(description = "Output payloads keyed by index; embedding may be float array or base64 string")
    private List<Embedding> embeddings;

    @Schema(description = "Token usage (shape varies by model)")
    private Map<String, Object> usage;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Embedding {

        private Integer index;

        /** float array（或 base64 字符串，由上游 encoding 决定），原样透传。 */
        private Object embedding;

        /** 仅 output_type=sparse / dense&sparse 时返回。 */
        private List<SparseEmbedding> sparseEmbedding;

        @Data
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public static class SparseEmbedding {

            private Integer index;

            private List<Float> value;

            private List<Integer> indices;
        }
    }
}
