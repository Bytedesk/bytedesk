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

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * DashScope 原生文本向量请求（E1）。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-embedding-synchronous-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Text Embedding Request")
public class DashscopeTextEmbeddingRequest {

    @Schema(description = "Model name, e.g. text-embedding-v4 / qwen3.7-text-embedding", example = "text-embedding-v4")
    private String model;

    @Schema(description = "Input texts (string or string array)", example = "[\"hello\",\"world\"]")
    private List<String> input;

    @Schema(description = "LlmProvider uid; empty means the authorized global configuration")
    private String providerUid;

    @Schema(description = "text_type: query | document", example = "document")
    private String textType;

    @Schema(description = "Vector dimension; defaults to the model default", example = "1024")
    private Integer dimension;

    @Schema(description = "output_type: dense | sparse | dense&sparse", example = "dense")
    private String outputType;

    @Schema(description = "Optional instruction appended to the input")
    private String instruct;
}
