/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.file;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 持久文件对象（E12 / E13 共用）。字段命名按 OpenAI 兼容接口；DashScope 原生返回 snake_case 时由 Service 映射。
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun File Object")
public class DashscopeFileObject {

    @Schema(description = "File id, e.g. file-fe-xxx")
    private String id;

    @Schema(description = "object: file")
    private String object;

    @Schema(description = "Size in bytes")
    private Long bytes;

    @Schema(description = "Created unix timestamp (seconds)")
    private Long createdAt;

    @Schema(description = "Original filename")
    private String filename;

    @Schema(description = "Purpose: file-extract | batch | fine-tune | batch_output")
    private String purpose;

    @Schema(description = "uploaded | processing | processed | error")
    private String status;

    @Schema(description = "Upstream request id (DashScope native only)")
    private String requestId;
}
