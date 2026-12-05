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

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * DashScope 文本向量批处理请求（E3）。请求头 {@code X-DashScope-Async: enable} 由 Service 添加。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-embedding-batch-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Text Embedding Batch Request")
public class DashscopeTextEmbeddingBatchRequest {

    @Schema(description = "Model name", example = "text-embedding-v4")
    private String model;

    @Schema(description = "Public HTTP URL of a UTF-8 text file, one text per line (<=200MB, <=100,000 lines)")
    private String url;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    @Schema(description = "text_type: query | document")
    private String textType;
}
