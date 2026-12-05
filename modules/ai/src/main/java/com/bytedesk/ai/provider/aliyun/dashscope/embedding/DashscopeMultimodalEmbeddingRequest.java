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
 * DashScope 多模态向量请求（E4）。
 *
 * <p>{@code contents[]} 每项为 {@code {"text":...} | {"image": url} | {"video": url} | {"multi_images":[url...]}}，
 * 透传给上游；上游会拉取这些 URL（服务端不主动拉取）。最多 20 项（具体上限因模型而异）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/multimodal-embedding-api-reference
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Multimodal Embedding Request")
public class DashscopeMultimodalEmbeddingRequest {

    @Schema(description = "Model name, e.g. tongyi-embedding-vision-plus / qwen3-vl-embedding")
    private String model;

    @Schema(description = "Contents: {text} | {image} | {video} | {multi_images} | fused {text,image,video}")
    private List<Map<String, Object>> contents;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    @Schema(description = "output_type; only dense is supported", example = "dense")
    private String outputType;

    @Schema(description = "Vector dimension; must be in the model's allowed list")
    private Integer dimension;

    @Schema(description = "Video sampling fps [0,1]")
    private Double fps;

    @Schema(description = "Optional instruction")
    private String instruct;

    @Schema(description = "qwen3-vl-embedding only: fuse all contents into one vector")
    private Boolean enableFusion;

    @Schema(description = "Video resolution level 0-3")
    private Integer resLevel;

    @Schema(description = "Max video frames, <= 64")
    private Integer maxVideoFrames;
}
