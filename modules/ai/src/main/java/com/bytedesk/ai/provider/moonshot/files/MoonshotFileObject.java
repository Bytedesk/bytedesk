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
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi 文件对象
 * https://platform.kimi.com/docs/api/files-retrieve
 *
 * <p>
 * 上传 / 列出 / 获取文件信息均返回此对象。兼容 OpenAI {@code /v1/files} 的
 * {@code purpose} 取值：{@code file-extract}（抽取文本类文件内容）、{@code image}（视觉理解）、
 * {@code video}（视频理解）、{@code batch}（批处理 JSONL）。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotFileObject {

    /** 用途：抽取文本类文件（pdf / doc / txt 等）的内容，不支持图片 */
    public static final String PURPOSE_FILE_EXTRACT = "file-extract";

    /** 用途：上传图片，用于视觉理解 */
    public static final String PURPOSE_IMAGE = "image";

    /** 用途：上传视频，用于视频理解 */
    public static final String PURPOSE_VIDEO = "video";

    /** 用途：上传 JSONL 文件，用于批处理任务 */
    public static final String PURPOSE_BATCH = "batch";

    /** 文件唯一标识符 */
    private String id;

    /** 对象类型，固定为 file */
    private String object;

    /** 文件大小（字节） */
    private Long bytes;

    /** 文件创建时的 Unix 时间戳 */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 原始文件名 */
    private String filename;

    /** 上传文件时指定的用途 */
    private String purpose;

    /** 文件处理状态，例如 ready / error */
    private String status;

    /** 处理失败或返回警告时的额外状态详情 */
    @JsonProperty("status_details")
    private String statusDetails;
}
