/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:35:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.asr;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 异步音频任务提交 / 查询响应（规划 N2 / N5）。
 *
 * <p>Filetrans 查询为 {@code output.results[]}（含子任务状态）；Captioner 查询为扁平的
 * {@code output.file_url / subtask_status / transcription_url}。本类覆盖两种形态，原样透传。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "DashScope async audio task")
public class DashscopeAudioTaskResponse {

    @Schema(description = "Upstream task id")
    private String taskId;

    @Schema(description = "PENDING | RUNNING | SUCCEEDED | FAILED | CANCELED | UNKNOWN")
    private String taskStatus;

    @Schema(description = "Submit time (query only)")
    private String submitTime;

    @Schema(description = "Scheduled time (query only)")
    private String scheduledTime;

    @Schema(description = "End time (query only)")
    private String endTime;

    @Schema(description = "Filetrans: per-file subtask results; Captioner: absent")
    private List<Map<String, Object>> results;

    @Schema(description = "Captioner: processed file url")
    private String fileUrl;

    @Schema(description = "Captioner: file processing status")
    private String subtaskStatus;

    @Schema(description = "Captioner: result download url (24h)")
    private String transcriptionUrl;

    @Schema(description = "Error code when the task failed")
    private String code;

    @Schema(description = "Error message when the task failed")
    private String message;

    @Schema(description = "Usage (query, on success)")
    private Map<String, Object> usage;

    @Schema(description = "Upstream request id")
    private String requestId;

    /** True when the task and every file subtask succeeded; a partial failure is not a success. */
    @Schema(description = "True when every file subtask succeeded")
    public boolean isAllSubtasksSucceeded() {
        if (!"SUCCEEDED".equals(taskStatus)) {
            return false;
        }
        if (results != null) {
            for (Map<String, Object> result : results) {
                if (!"SUCCEEDED".equals(String.valueOf(result.get("subtask_status")))) {
                    return false;
                }
            }
        }
        return subtaskStatus == null || "SUCCEEDED".equals(subtaskStatus);
    }
}
