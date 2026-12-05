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
 * Qwen-MT 翻译参数（E7 / E8 / E10 共用）。
 *
 * <p>文本翻译按 API 文档使用语言<b>英文全称</b>（如 {@code Chinese} / {@code English}），
 * {@code sourceLang=auto} 自动检测；领域提示 {@code domains} 仅支持英文。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Qwen-MT Translation Options")
public class DashscopeTranslationOptions {

    @Schema(description = "Source language English name, or 'auto'", example = "auto")
    private String sourceLang;

    @Schema(description = "Target language English name", example = "English")
    private String targetLang;

    @Schema(description = "Term intervention: [{source, target}]")
    private List<Map<String, String>> terms;

    @Schema(description = "Translation memory: [{source, target}]")
    private List<Map<String, String>> tmList;

    @Schema(description = "Domain hint (English only)")
    private String domains;
}
