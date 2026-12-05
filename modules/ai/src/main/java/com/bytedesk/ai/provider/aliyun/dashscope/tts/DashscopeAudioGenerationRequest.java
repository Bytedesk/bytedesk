/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.tts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 音频生成请求（规划 N6）：{@code POST /api/v1/services/audio/tts/SpeechSynthesizer}，
 * {@code model=qwen-audio-3.1-tts-next}，参数在 {@code input} 内。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/audio-generation-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "DashScope audio generation request (qwen-audio-3.1-tts-next)")
public class DashscopeAudioGenerationRequest {

    @Schema(description = "Model id; qwen-audio-3.1-tts-next")
    private String model;

    @Schema(description = "Audio description or text to synthesize (≤ 3000 chars); reference voices are @voice1..@voice3")
    private String textPrompt;

    @Schema(description = "Reference audio clips (max 3, ≤ 30s / 10MB each); audio_url or audio_data")
    private List<Reference> references;

    @Schema(description = "wav | mp3 | pcm (default wav); opus is not supported")
    private String format;

    @Schema(description = "8000 | 16000 | 24000 | 44100 | 48000 (default 48000)")
    private Integer sampleRate;

    @Schema(description = "1 (mono) | 2 (stereo), default 2")
    private Integer channels;

    @Schema(description = "Volume [0, 100] (default 50)")
    private Integer volume;

    @Schema(description = "MP3 only: constant bit rate (default false = VBR)")
    private Boolean enableCbr;

    @Schema(description = "MP3 CBR bit rate in kbps (default 128)")
    private Integer bitRate;

    @Schema(description = "MP3 VBR quality [0, 9], 0 = best (default 5)")
    private Integer quality;

    @Schema(description = "Speech rate [0.5, 2.0] (default 1.0)")
    private Double rate;

    @Schema(description = "Random seed (default 42)")
    private Integer seed;

    @Schema(description = "Add AIGC watermark")
    private Boolean enableAigcTag;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    /** Reference audio; exactly one of audioUrl / audioData. */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Audio generation reference clip")
    public static class Reference {

        @Schema(description = "Public audio URL (wav / mp3 / ogg opus)")
        private String audioUrl;

        @Schema(description = "Audio data URI: data:{mime};base64,...")
        private String audioData;

        public Reference() {
        }

        public Reference(String audioUrl, String audioData) {
            this.audioUrl = audioUrl;
            this.audioData = audioData;
        }
    }

    /** Build the upstream request body. */
    public Map<String, Object> toBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("text_prompt", textPrompt);
        if (references != null && !references.isEmpty()) {
            List<Map<String, Object>> refs = new ArrayList<>();
            for (Reference reference : references) {
                Map<String, Object> ref = new LinkedHashMap<>();
                if (reference.getAudioUrl() != null && !reference.getAudioUrl().isBlank()) {
                    ref.put("audio_url", reference.getAudioUrl());
                } else {
                    ref.put("audio_data", reference.getAudioData());
                }
                refs.add(ref);
            }
            input.put("references", refs);
        }
        put(input, "format", format);
        put(input, "sample_rate", sampleRate);
        put(input, "channels", channels);
        put(input, "volume", volume);
        put(input, "enable_cbr", enableCbr);
        put(input, "bit_rate", bitRate);
        put(input, "quality", quality);
        put(input, "rate", rate);
        put(input, "seed", seed);
        put(input, "enable_aigc_tag", enableAigcTag);
        body.put("input", input);
        return body;
    }

    private static void put(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }
}
