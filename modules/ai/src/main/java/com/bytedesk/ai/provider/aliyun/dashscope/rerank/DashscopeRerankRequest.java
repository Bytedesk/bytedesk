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
package com.bytedesk.ai.provider.aliyun.dashscope.rerank;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * DashScope 原生文本重排请求（E5）。
 *
 * <p>{@code query} 可为字符串或 {@code {"text"|"image": ...}}；{@code documents[]} 可为字符串或
 * {@code {"text"|"image"|"video": ...}}（多模态重排仅 qwen3-vl-rerank）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-rerank-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Rerank Request")
public class DashscopeRerankRequest {

    @Schema(description = "Model name, e.g. qwen3-rerank / qwen3.7-text-rerank / gte-rerank-v2")
    private String model;

    @Schema(description = "Query: string or {text} / {image}")
    private Object query;

    @Schema(description = "Documents: strings or {text} / {image} / {video}")
    private List<Object> documents;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    @Schema(description = "Return top N documents")
    private Integer topN;

    @Schema(description = "Include the original document in each result")
    private Boolean returnDocuments;

    @Schema(description = "Optional instruction")
    private String instruct;

    @Schema(description = "Video sampling fps [0,1] (qwen3-vl-rerank only)")
    private Double fps;
}
