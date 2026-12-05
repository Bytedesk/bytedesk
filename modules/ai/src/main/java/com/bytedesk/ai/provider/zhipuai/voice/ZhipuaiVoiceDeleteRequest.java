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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 删除音色 请求参数
 * https://docs.bigmodel.cn/api-reference/模型-api/删除音色
 *
 * <pre>
 * POST https://open.bigmodel.cn/api/paas/v4/voice/delete
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ZhipuaiVoiceDeleteRequest {

    /** 要删除的音色（必填） */
    private String voice;

    /** 请求 ID */
    @JsonProperty("request_id")
    private String requestId;
}
