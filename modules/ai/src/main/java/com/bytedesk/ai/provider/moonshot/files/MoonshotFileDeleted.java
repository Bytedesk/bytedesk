/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.files;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;

/**
 * Kimi 删除文件响应
 * https://platform.kimi.com/docs/api/files-delete
 *
 * <pre>
 * DELETE https://api.moonshot.cn/v1/files/{file_id}
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotFileDeleted {

    /** 已删除文件的标识符 */
    private String id;

    /** 对象类型，固定为 file */
    private String object;

    /** 文件是否删除成功 */
    private Boolean deleted;

    public boolean isDeleted() {
        return Boolean.TRUE.equals(deleted);
    }
}
