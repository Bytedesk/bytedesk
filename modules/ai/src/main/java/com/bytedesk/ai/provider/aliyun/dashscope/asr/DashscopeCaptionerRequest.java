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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 音频打标 Captioner 请求（规划 N5）：与 Filetrans 同端点，{@code input.file_url}（单数）。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-asr-captioner-http-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "DashScope audio captioner request")
public class DashscopeCaptionerRequest {

    @Schema(description = "Model name, e.g. qwen-audio-3.1-captioner")
    private String model;

    @Schema(description = "Single audio/video file HTTP(S) URL")
    private String fileUrl;

    @Schema(description = "channel_id: input channel indexes starting at 0 (single-channel only for separation)")
    private List<Integer> channelId;

    @Schema(description = "Enable vocal/background separation")
    private Boolean audioSeparationEnabled;

    @Schema(description = "Max speakers allowed for separation (e.g. 3)")
    private Integer audioSeparationMaxSpk;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    /** Build the upstream request body. */
    public Map<String, Object> toBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("input", Map.of("file_url", fileUrl));
        Map<String, Object> parameters = new LinkedHashMap<>();
        if (channelId != null) {
            parameters.put("channel_id", channelId);
        }
        if (audioSeparationEnabled != null) {
            parameters.put("audio_separation_enabled", audioSeparationEnabled);
        }
        if (audioSeparationMaxSpk != null) {
            parameters.put("audio_separation_max_spk", audioSeparationMaxSpk);
        }
        if (!parameters.isEmpty()) {
            body.put("parameters", parameters);
        }
        return body;
    }
}
