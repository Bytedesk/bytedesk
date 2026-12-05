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
package com.bytedesk.ai.provider.aliyun.openai.translation;

import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationOptions;
import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * OpenAI 兼容文本翻译请求（E8）：{@code POST /compatible-mode/v1/chat/completions}，
 * {@code translation_options} 作为顶层非标准参数。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-mt-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun OpenAI-compatible Translation Request")
public class AliyunOpenaiTranslationRequest {

    @Schema(description = "qwen-mt-plus | qwen-mt-flash | qwen-mt-lite")
    private String model;

    @Schema(description = "Text to translate (single user message)")
    private String text;

    @Schema(description = "Translation options (sourceLang / targetLang English names)")
    private DashscopeTranslationOptions translationOptions;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    @Schema(description = "Return SSE ending with [DONE]")
    private Boolean stream;
}
