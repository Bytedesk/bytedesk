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
 * 文件删除结果（E13）。
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun File Deleted")
public class DashscopeFileDeleted {

    @Schema(description = "Deleted file id")
    private String id;

    @Schema(description = "object: file")
    private String object;

    @Schema(description = "true when deleted")
    private Boolean deleted;

    @Schema(description = "Upstream request id (DashScope native only)")
    private String requestId;
}
