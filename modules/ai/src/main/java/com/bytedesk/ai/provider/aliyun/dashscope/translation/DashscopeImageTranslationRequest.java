/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 18:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.translation;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * DashScope 图像翻译请求（E9）。
 *
 * <p>{@code qwen-mt-image-2.0} 支持同步与异步；旧模型 {@code qwen-mt-image} <b>仅支持异步</b>，
 * 此时 {@code async} 必须为 true（规划 §3.4.2，不自动切换响应形态）。
 * {@code sourceLang}/{@code targetLang} 使用语言代码（如 zh / en）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-mt-image-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Image Translation Request")
public class DashscopeImageTranslationRequest {

    /** 仅支持异步的旧模型。 */
    public static final String ASYNC_ONLY_MODEL = "qwen-mt-image";

    @Schema(description = "qwen-mt-image-2.0 | qwen-mt-image")
    private String model;

    @Schema(description = "Public image URL (JPG/JPEG/PNG/BMP/PNM/PPM/TIFF/WEBP, <=100MB, 15-8192px)")
    private String imageUrl;

    @Schema(description = "Source language code", example = "zh")
    private String sourceLang;

    @Schema(description = "Target language code", example = "en")
    private String targetLang;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    @Schema(description = "Required: true for async (task), false for sync (image_url). qwen-mt-image requires true.")
    private Boolean async;

    @Schema(description = "Domain hint")
    private String domainHint;

    @Schema(description = "Sensitive words to mask")
    private List<String> sensitives;

    @Schema(description = "Terminologies: [{src, tgt}]")
    private List<Map<String, String>> terminologies;

    @Schema(description = "Enable image segmentation (qwen-mt-image-2.0 only)", example = "false")
    private Boolean imageSegment;
}
