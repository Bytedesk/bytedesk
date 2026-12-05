/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;

/**
 * 阿里云百炼 删除 Response 响应。
 *
 * <pre>
 * DELETE https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/responses/{response_id}
 * </pre>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/delete-a-response
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AliyunOpenaiResponseDeleted {

    /** 被删除的 Response ID */
    private String id;

    /** 是否删除成功 */
    private Boolean deleted;

    public boolean isDeleted() {
        return Boolean.TRUE.equals(deleted);
    }
}
