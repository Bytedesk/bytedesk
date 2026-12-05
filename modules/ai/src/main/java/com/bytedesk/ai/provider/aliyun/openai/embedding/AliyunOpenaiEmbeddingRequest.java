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
package com.bytedesk.ai.provider.aliyun.openai.embedding;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * OpenAI 兼容文本向量请求（E2）：{@code POST /compatible-mode/v1/embeddings}。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-embedding-synchronous-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun OpenAI-compatible Embedding Request")
public class AliyunOpenaiEmbeddingRequest {

    @Schema(description = "Model name", example = "text-embedding-v4")
    private String model;

    @Schema(description = "Input texts", example = "[\"hello\",\"world\"]")
    private List<String> input;

    @Schema(description = "Vector dimension", example = "1024")
    private Integer dimensions;

    @Schema(description = "float | base64; upstream may still fall back to float for long base64 requests", example = "float")
    private String encodingFormat;

    @Schema(description = "LlmProvider uid")
    private String providerUid;
}
