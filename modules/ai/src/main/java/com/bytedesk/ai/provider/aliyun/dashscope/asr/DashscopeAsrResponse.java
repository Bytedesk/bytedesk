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

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * Qwen-Audio-ASR 非流式响应（{@code output} + {@code usage} + {@code request_id} 透传）。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-asr-http-api
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "DashScope Qwen-Audio-ASR Response")
public class DashscopeAsrResponse {

    @Schema(description = "Cumulative recognized text")
    private String text;

    @Schema(description = "Current sentence details (sentence_id / begin_time / end_time / text / words ...)")
    private Map<String, Object> sentence;

    @Schema(description = "Sentence list when speaker diarization is enabled (qwen-audio-3.1-asr-flash)")
    private List<Map<String, Object>> sentences;

    @Schema(description = "Usage: duration / input_tokens / output_tokens / total_tokens")
    private Map<String, Object> usage;

    @Schema(description = "Upstream request id")
    private String requestId;
}
