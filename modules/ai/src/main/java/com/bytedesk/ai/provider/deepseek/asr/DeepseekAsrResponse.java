/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.asr;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek 语音识别响应
 * https://api-docs.deepseek.com/zh-cn/api/asr/
 *
 * <pre>
 * {"request_id": "...", "text": "今天上海的天气怎么样？", "duration_ms": 3200}
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekAsrResponse {

    /** 请求 ID */
    @JsonProperty("request_id")
    private String requestId;

    /** 识别出的文本 */
    private String text;

    /** 音频时长（毫秒） */
    @JsonProperty("duration_ms")
    private Long durationMs;
}
