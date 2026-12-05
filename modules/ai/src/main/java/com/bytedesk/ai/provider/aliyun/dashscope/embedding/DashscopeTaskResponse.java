/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.embedding;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * DashScope 异步任务状态（E3 批量向量 / E9 图像翻译共用）。
 *
 * <p>task_id 与结果 URL 有效期均为 24 小时；状态取值 PENDING | RUNNING | SUCCEEDED | FAILED | CANCELED | UNKNOWN。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun DashScope Async Task")
public class DashscopeTaskResponse {

    @Schema(description = "Task id, valid for 24h")
    private String taskId;

    @Schema(description = "PENDING | RUNNING | SUCCEEDED | FAILED | CANCELED | UNKNOWN")
    private String taskStatus;

    @Schema(description = "Result url (batch embeddings: .gz jsonl, valid 24h; image translation: translated image)")
    private String url;

    @Schema(description = "Image translation: same as url")
    private String imageUrl;

    @Schema(description = "Failure code when task_status=FAILED")
    private String code;

    @Schema(description = "Failure message when task_status=FAILED")
    private String message;

    @Schema(description = "Upstream request id")
    private String requestId;
}
