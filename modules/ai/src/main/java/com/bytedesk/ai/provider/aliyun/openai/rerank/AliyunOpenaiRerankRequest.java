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
package com.bytedesk.ai.provider.aliyun.openai.rerank;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * OpenAI 兼容文本重排请求（E6）：{@code POST /compatible-api/v1/reranks}。
 *
 * <p>仅 {@code qwen3-rerank} / {@code qwen3.7-text-rerank} 等文本重排模型支持；gte-rerank-v2、
 * qwen3-vl-rerank 不支持该兼容端点。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun OpenAI-compatible Rerank Request")
public class AliyunOpenaiRerankRequest {

    @Schema(description = "Model name", example = "qwen3-rerank")
    private String model;

    @Schema(description = "Query")
    private String query;

    @Schema(description = "Documents")
    private List<String> documents;

    @Schema(description = "Return top N documents")
    private Integer topN;

    @Schema(description = "Include the original document in each result")
    private Boolean returnDocuments;

    @Schema(description = "Optional instruction")
    private String instruct;

    @Schema(description = "LlmProvider uid")
    private String providerUid;
}
