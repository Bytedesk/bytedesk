/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:35:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.asr;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * Qwen-Audio-ASR 请求（规划 N1）：{@code POST /api/v1/services/aigc/multimodal-generation/generation}。
 *
 * <p>音频在最后一条 {@code user} 消息中；可选上下文消息（user → input_text / assistant → text）在前。
 * {@code parameters.format} 必填。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-asr-http-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "DashScope Qwen-Audio-ASR Request")
public class DashscopeAsrRequest {

    @Schema(description = "Model name, e.g. qwen-audio-3.1-asr-flash")
    private String model;

    @Schema(description = "Audio: url or data (base64 data URI); format is required")
    private AudioInput audio;

    @Schema(description = "Prior context turns (user / assistant)")
    private List<ContextMessage> context;

    @Schema(description = "Language hints (max 4)")
    private List<String> languageHints;

    @Schema(description = "Enable speaker diarization (qwen-audio-3.1-asr-flash only)")
    private Boolean speakerDiarizationEnabled;

    @Schema(description = "Keep dialect expressions (qwen-audio-3.1-asr-flash only)")
    private Boolean keepDialect;

    @Schema(description = "Pre-compiled vocabulary id")
    private String vocabularyId;

    @Schema(description = "Instant hot words: word → weight")
    private Map<String, Integer> vocabulary;

    @Schema(description = "Return SSE when true (X-DashScope-SSE: enable)")
    private Boolean stream;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    /** Audio input; exactly one of url / data. */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "ASR audio input")
    public static class AudioInput {

        @Schema(description = "Public HTTP(S) URL of the audio file")
        private String url;

        @Schema(description = "Base64 data URI (data:audio/wav;base64,...)")
        private String data;

        @Schema(description = "Actual audio format: wav | mp3 | opus ... (required)")
        private String format;

        @Schema(description = "Sample rate in Hz, e.g. 16000")
        private Integer sampleRate;

        public AudioInput() {
        }

        public AudioInput(String url, String data, String format, Integer sampleRate) {
            this.url = url;
            this.data = data;
            this.format = format;
            this.sampleRate = sampleRate;
        }
    }

    /** Context message. */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "ASR context message")
    public static class ContextMessage {

        @Schema(description = "user | assistant", allowableValues = {"user", "assistant"})
        private String role;

        @Schema(description = "Context text (≤ 400 chars per turn)")
        private String content;

        public ContextMessage() {
        }

        public ContextMessage(String role, String content) {
            this.role = role;
            this.content = content;
        }
    }

    /** Build the upstream request body. */
    public Map<String, Object> toBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        List<Map<String, Object>> messages = new ArrayList<>();
        if (context != null) {
            for (ContextMessage message : context) {
                String type = "assistant".equals(message.getRole()) ? "text" : "input_text";
                messages.add(Map.of("role", message.getRole(),
                        "content", List.of(Map.of("type", type, "text", message.getContent()))));
            }
        }
        Map<String, Object> audioObj = new LinkedHashMap<>();
        audioObj.put("data", audio.getUrl() != null && !audio.getUrl().isBlank() ? audio.getUrl() : audio.getData());
        messages.add(Map.of("role", "user", "content", List.of(Map.of("type", "input_audio", "input_audio", audioObj))));
        body.put("messages", messages);
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("format", audio.getFormat());
        if (audio.getSampleRate() != null) {
            parameters.put("sample_rate", String.valueOf(audio.getSampleRate()));
        }
        if (speakerDiarizationEnabled != null) {
            parameters.put("speaker_diarization_enabled", speakerDiarizationEnabled);
        }
        if (keepDialect != null) {
            parameters.put("keep_dialect", keepDialect);
        }
        if (languageHints != null && !languageHints.isEmpty()) {
            parameters.put("language_hints", languageHints);
        }
        if (vocabularyId != null) {
            parameters.put("vocabulary_id", vocabularyId);
        }
        if (vocabulary != null && !vocabulary.isEmpty()) {
            parameters.put("vocabulary", vocabulary);
        }
        body.put("parameters", parameters);
        return body;
    }
}
