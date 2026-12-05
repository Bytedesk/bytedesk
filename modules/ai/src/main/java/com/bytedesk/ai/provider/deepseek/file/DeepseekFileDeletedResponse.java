/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.file;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;

/**
 * DeepSeek Files API 删除响应。
 *
 * <p>
 * https://api-docs.deepseek.com/zh-cn/api/delete-file/
 * </p>
 * <pre>
 * {"id": "file-api-...", "object": "file", "deleted": true}
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekFileDeletedResponse {

    /** 被删除文件的 ID */
    private String id;

    /** 对象类型，固定为 file */
    private String object;

    /** 文件是否被成功删除 */
    private Boolean deleted;
}
