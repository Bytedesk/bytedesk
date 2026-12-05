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
package com.bytedesk.ai.provider.moonshot.batch;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi 批处理任务对象
 * https://platform.kimi.com/docs/api/batch-retrieve
 *
 * <pre>
 * GET https://api.moonshot.cn/v1/batches/{batch_id}
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotBatch {

    /** 对象类型，固定为 batch */
    public static final String OBJECT_BATCH = "batch";

    /** 状态：校验中 */
    public static final String STATUS_VALIDATING = "validating";

    /** 状态：校验失败 */
    public static final String STATUS_FAILED = "failed";

    /** 状态：执行中 */
    public static final String STATUS_IN_PROGRESS = "in_progress";

    /** 状态：准备结果中 */
    public static final String STATUS_FINALIZING = "finalizing";

    /** 状态：已完成 */
    public static final String STATUS_COMPLETED = "completed";

    /** 状态：已过期 */
    public static final String STATUS_EXPIRED = "expired";

    /** 状态：取消中 */
    public static final String STATUS_CANCELLING = "cancelling";

    /** 状态：已取消 */
    public static final String STATUS_CANCELLED = "cancelled";

    /** 批处理任务的唯一标识符 */
    private String id;

    /** 对象类型，固定为 batch */
    private String object;

    /** 请求端点 */
    private String endpoint;

    /** 输入文件 ID */
    @JsonProperty("input_file_id")
    private String inputFileId;

    /** 任务处理时间窗口 */
    @JsonProperty("completion_window")
    private String completionWindow;

    /** 当前状态：validating / failed / in_progress / finalizing / completed / expired / cancelling / cancelled */
    private String status;

    /** 处理成功的结果文件 ID */
    @JsonProperty("output_file_id")
    private String outputFileId;

    /** 处理失败的错误文件 ID */
    @JsonProperty("error_file_id")
    private String errorFileId;

    /** 创建时间（Unix 时间戳） */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 开始执行时间（Unix 时间戳） */
    @JsonProperty("in_progress_at")
    private Long inProgressAt;

    /** 过期时间（Unix 时间戳） */
    @JsonProperty("expires_at")
    private Long expiresAt;

    /** 开始准备结果的时间（Unix 时间戳） */
    @JsonProperty("finalizing_at")
    private Long finalizingAt;

    /** 完成时间（Unix 时间戳） */
    @JsonProperty("completed_at")
    private Long completedAt;

    /** 校验失败时间（Unix 时间戳） */
    @JsonProperty("failed_at")
    private Long failedAt;

    /** 发起取消时间（Unix 时间戳） */
    @JsonProperty("cancelling_at")
    private Long cancellingAt;

    /** 取消完成时间（Unix 时间戳） */
    @JsonProperty("cancelled_at")
    private Long cancelledAt;

    /** 请求计数 */
    @JsonProperty("request_counts")
    private RequestCounts requestCounts;

    /** 自定义元数据 */
    private Map<String, String> metadata;

    public boolean isCompleted() {
        return STATUS_COMPLETED.equals(status);
    }

    public boolean isTerminal() {
        return STATUS_COMPLETED.equals(status) || STATUS_FAILED.equals(status)
                || STATUS_EXPIRED.equals(status) || STATUS_CANCELLED.equals(status);
    }

    /**
     * 请求计数
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RequestCounts {

        /** 已完成的请求数量 */
        private Integer completed;

        /** 失败的请求数量 */
        private Integer failed;

        /** 总请求数量 */
        private Integer total;
    }
}
