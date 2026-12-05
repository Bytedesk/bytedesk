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

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * Qwen-LiveTranslate 全模态（音视频）翻译请求（E10）：仅 OpenAI 兼容 {@code /chat/completions}，仅流式。
 *
 * <p>以下协议约束仅对 {@code qwen3-livetranslate-flash} / {@code -2025-12-01} 的官方文档成立；
 * {@code inputAudio} 与 {@code inputVideo} 二选一，{@code translationOptions.targetLang} 必填。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen3-livetranslate-flash-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun Qwen LiveTranslate Request")
public class AliyunOpenaiLiveTranslateRequest {

    @Schema(description = "qwen3-livetranslate-flash | qwen3-livetranslate-flash-2025-12-01")
    private String model;

    @Schema(description = "Input audio: {data: url | data-uri, format: mp3 | wav | ...}")
    private AudioInput inputAudio;

    @Schema(description = "Input video URL")
    private String inputVideo;

    @Schema(description = "translationOptions (targetLang required; sourceLang English name or auto)")
    private com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationOptions translationOptions;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    @Schema(description = "[\"text\"] or [\"text\",\"audio\"]", example = "[\"text\"]")
    private List<String> modalities;

    @Schema(description = "Output audio config when modalities includes audio")
    private AudioOutput outputAudio;

    @Schema(description = "speech_rate [0.5, 2.0]")
    private Double speechRate;

    @Schema(description = "max_tokens")
    private Integer maxTokens;

    @Schema(description = "streamOptions.includeUsage=true to receive usage in the last chunk")
    private Boolean includeUsage;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class AudioInput {

        private String data;

        private String format;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class AudioOutput {

        @Schema(description = "Voice name")
        private String voice;

        @Schema(description = "Only wav is supported")
        private String format;
    }
}
