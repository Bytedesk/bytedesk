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

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;

/**
 * Kimi 列出文件响应
 * https://platform.kimi.com/docs/api/files-list
 *
 * <pre>
 * GET https://api.moonshot.cn/v1/files
 * </pre>
 *
 * <p>
 * 不携带版本头时列出整个组织的文件；托管智能体 API（携带 {@code kimi-api-version}）下
 * 列出当前项目的文件。本包不携带版本头，与 OpenAI 兼容格式一致。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotFileListResponse {

    /** 对象类型，固定为 list */
    private String object;

    /** 文件列表 */
    private List<MoonshotFileObject> data;

    public boolean isEmpty() {
        return data == null || data.isEmpty();
    }
}
