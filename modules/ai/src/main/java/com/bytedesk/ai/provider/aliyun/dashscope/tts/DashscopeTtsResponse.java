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

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 语音合成 / 音频生成非流式响应（{@code output.audio} + {@code usage} + {@code request_id} 透传）。
 *
 * <p>{@code output.audio.url} 有效期 24 小时；后端不下载文件。流式时音频块在 SSE 事件中原样透传，
 * 不在本类中出现。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "DashScope TTS / audio generation response")
public class DashscopeTtsResponse {

    @Schema(description = "finish_reason: stop when synthesis completed")
    private String finishReason;

    @Schema(description = "Audio url (24h)")
    private String url;

    @Schema(description = "Audio id")
    private String audioId;

    @Schema(description = "url expiry timestamp")
    private Long expiresAt;

    @Schema(description = "Generated audio duration in seconds (audio generation only)")
    private Double duration;

    @Schema(description = "Usage: characters / input_tokens / output_tokens / total_tokens / duration")
    private Map<String, Object> usage;

    @Schema(description = "Upstream request id")
    private String requestId;
}
