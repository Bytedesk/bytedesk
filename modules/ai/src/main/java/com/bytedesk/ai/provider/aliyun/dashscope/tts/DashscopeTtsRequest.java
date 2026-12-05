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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 语音合成请求（规划 N3 / N4）：Qwen-Audio-TTS 与 CosyVoice 同端点
 * {@code POST /api/v1/services/audio/tts/SpeechSynthesizer}，按 {@code model} 区分；
 * 参数均位于 {@code input} 对象内。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-tts-http-api
 * https://docs.bailian.console.aliyun.com/zh/model-studio/cosyvoice-tts-http-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "DashScope TTS request (Qwen-Audio-TTS / CosyVoice)")
public class DashscopeTtsRequest {

    @Schema(description = "Model id, e.g. qwen-audio-3.1-tts-flash | cosyvoice-v3-flash")
    private String model;

    @Schema(description = "Text to synthesize (plain text, or SSML with enableSsml=true)")
    private String text;

    @Schema(description = "Voice id matching the model")
    private String voice;

    @Schema(description = "mp3 | pcm | wav | opus (default mp3)")
    private String format;

    @Schema(description = "Sample rate in Hz (default 22050); opus allows 8000/12000/16000/24000/48000")
    private Integer sampleRate;

    @Schema(description = "Bit rate in kbps [6, 510], opus only (default 32)")
    private Integer bitRate;

    @Schema(description = "Volume [0, 100] (default 50)")
    private Integer volume;

    @Schema(description = "Speech rate [0.5, 2.0] (default 1.0)")
    private Double rate;

    @Schema(description = "Pitch [0.5, 2.0] (default 1.0)")
    private Double pitch;

    @Schema(description = "Interpret text as SSML")
    private Boolean enableSsml;

    @Schema(description = "Word-level timestamps (streaming only)")
    private Boolean wordTimestampEnabled;

    @Schema(description = "Random seed [0, 65535]")
    private Integer seed;

    @Schema(description = "Target language hint; only the first value takes effect")
    private List<String> languageHints;

    @Schema(description = "Instruction for dialect / emotion / role")
    private String instruction;

    @Schema(description = "Embed AIGC tag in wav/mp3/opus")
    private Boolean enableAigcTag;

    @Schema(description = "AIGC ContentPropagator (enableAigcTag only)")
    private String aigcPropagator;

    @Schema(description = "AIGC PropagateID (enableAigcTag only)")
    private String aigcPropagateId;

    @Schema(description = "Pronunciation / replacement fixes: {pronunciation:[{word:pinyin}], replace:[{word:text}]}")
    private Map<String, Object> hotFix;

    @Schema(description = "Convert Markdown to speakable text before synthesis")
    private Boolean enableMarkdownFilter;

    @Schema(description = "Return SSE when true (X-DashScope-SSE: enable)")
    private Boolean stream;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    /** Build the upstream request body; all synthesis parameters live inside {@code input}. */
    public Map<String, Object> toBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("text", text);
        input.put("voice", voice);
        put(input, "format", format);
        put(input, "sample_rate", sampleRate);
        put(input, "bit_rate", bitRate);
        put(input, "volume", volume);
        put(input, "rate", rate);
        put(input, "pitch", pitch);
        put(input, "enable_ssml", enableSsml);
        put(input, "word_timestamp_enabled", wordTimestampEnabled);
        put(input, "seed", seed);
        put(input, "language_hints", languageHints);
        put(input, "instruction", instruction);
        put(input, "enable_aigc_tag", enableAigcTag);
        put(input, "aigc_propagator", aigcPropagator);
        put(input, "aigc_propagate_id", aigcPropagateId);
        put(input, "hot_fix", hotFix);
        put(input, "enable_markdown_filter", enableMarkdownFilter);
        body.put("input", input);
        return body;
    }

    private static void put(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }
}
