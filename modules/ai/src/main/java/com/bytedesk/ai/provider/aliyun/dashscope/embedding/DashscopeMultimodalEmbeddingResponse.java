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
 * DashScope 多模态向量响应。
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Multimodal Embedding Response")
public class DashscopeMultimodalEmbeddingResponse {

    @Schema(description = "Upstream request id")
    private String requestId;

    @Schema(description = "One embedding per content (or one fused vector)")
    private List<Item> embeddings;

    @Schema(description = "Token / image / video usage; shape varies by model")
    private Map<String, Object> usage;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Item {

        private Integer index;

        private Object embedding;

        /** text | image | video | multi_images | fused | fusion | vl */
        private String type;
    }
}
