/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;

/**
 * 智谱 删除 Response 响应
 * https://docs.bigmodel.cn/api-reference/response/删除-response
 *
 * <pre>
 * DELETE https://open.bigmodel.cn/api/v1/responses/{response_id}
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiResponseDeleted {

    /** 被删除的响应 ID */
    private String id;

    /** 对象类型，固定为 response */
    private String object;

    /** 固定为 true，表示删除成功 */
    private Boolean deleted;

    public boolean isDeleted() {
        return Boolean.TRUE.equals(deleted);
    }
}
