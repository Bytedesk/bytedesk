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
 * ASR-Filetrans 请求（规划 N2）：{@code POST /api/v1/services/audio/asr/transcription}，
 * {@code X-DashScope-Async: enable}，{@code parameters} 必传（可为空对象）。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-asr-filetrans-http-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "DashScope ASR-Filetrans Request")
public class DashscopeAsrFiletransRequest {

    @Schema(description = "Model name, e.g. qwen-audio-3.1-asr-flash-filetrans")
    private String model;

    @Schema(description = "Audio/video file URLs (one HTTP(S) URL per submission)")
    private List<String> fileUrls;

    @Schema(description = "Optional conversation context (user / assistant)")
    private List<DashscopeAsrRequest.ContextMessage> context;

    @Schema(description = "channel_id: track indexes starting at 0 (default [0])")
    private List<Integer> channelId;

    @Schema(description = "Enable speaker diarization (single-channel audio only)")
    private Boolean diarizationEnabled;

    @Schema(description = "Estimated speaker count, 2..100 (only with diarizationEnabled)")
    private Integer speakerCount;

    @Schema(description = "Keep dialect expressions (qwen-audio-3.1-asr-flash-filetrans only)")
    private Boolean keepDialect;

    @Schema(description = "Language hints (max 4)")
    private List<String> languageHints;

    @Schema(description = "Pre-compiled vocabulary id")
    private String vocabularyId;

    @Schema(description = "Instant hot words: word → weight")
    private Map<String, Integer> vocabulary;

    @Schema(description = "special_word_filter: JSON string with filter_with_signed / filter_with_empty / system_reserved_filter")
    private String specialWordFilter;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    /** Build the upstream request body; parameters is always present (an empty object is required when unused). */
    public Map<String, Object> toBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("file_urls", fileUrls);
        if (context != null && !context.isEmpty()) {
            List<Map<String, Object>> contextList = new ArrayList<>();
            for (DashscopeAsrRequest.ContextMessage message : context) {
                String type = "assistant".equals(message.getRole()) ? "text" : "input_text";
                contextList.add(Map.of("role", message.getRole(),
                        "content", List.of(Map.of("type", type, "text", message.getContent()))));
            }
            input.put("context", contextList);
        }
        body.put("input", input);
        Map<String, Object> parameters = new LinkedHashMap<>();
        if (channelId != null) {
            parameters.put("channel_id", channelId);
        }
        if (diarizationEnabled != null) {
            parameters.put("diarization_enabled", diarizationEnabled);
        }
        if (speakerCount != null) {
            parameters.put("speaker_count", speakerCount);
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
        if (specialWordFilter != null) {
            parameters.put("special_word_filter", specialWordFilter);
        }
        body.put("parameters", parameters);
        return body;
    }
}
