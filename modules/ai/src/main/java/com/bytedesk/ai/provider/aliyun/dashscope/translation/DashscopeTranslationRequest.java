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

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * DashScope 原生文本翻译请求（E7）。
 *
 * <p>官方约束：有且仅有一个 {@code role=user} 消息、不支持 system、单轮、输入 ≤ 8,192 Token。
 * 便捷字段 {@code text} 由 Service 构造单条 user 消息（规划 D3）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-mt-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Translation Request")
public class DashscopeTranslationRequest {

    @Schema(description = "qwen-mt-plus | qwen-mt-flash | qwen-mt-lite")
    private String model;

    @Schema(description = "Text to translate (<= 8192 tokens)")
    private String text;

    @Schema(description = "Translation options")
    private DashscopeTranslationOptions translationOptions;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    @Schema(description = "Return SSE; qwen-mt-plus streams cumulative text, flash/lite may stream incremental")
    private Boolean stream;

    @Schema(description = "incremental_output for models that support it (flash / lite)")
    private Boolean incrementalOutput;
}
