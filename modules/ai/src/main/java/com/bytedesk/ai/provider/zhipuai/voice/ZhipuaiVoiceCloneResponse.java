/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:34:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.voice;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 音色复刻 响应
 * https://docs.bigmodel.cn/api-reference/模型-api/音色复刻
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiVoiceCloneResponse {

    /** 音色 */
    private String voice;

    /** 音频试听文件 ID */
    @JsonProperty("file_id")
    private String fileId;

    /** 文件 purpose，固定为 {@code voice-clone-output} */
    @JsonProperty("file_purpose")
    private String filePurpose;

    /** 请求 ID */
    @JsonProperty("request_id")
    private String requestId;
}
