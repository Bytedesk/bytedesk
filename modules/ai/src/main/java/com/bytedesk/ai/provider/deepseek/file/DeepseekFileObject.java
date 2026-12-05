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
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek Files API 文件对象。
 *
 * <p>
 * https://api-docs.deepseek.com/zh-cn/api/retrieve-file/
 * </p>
 * <pre>
 * {
 *   "id": "file-api-0a1b2c3d4e5f60718293a4b5c6d7e8f9",
 *   "object": "file",
 *   "bytes": 102400,
 *   "created_at": 1700000000,
 *   "filename": "image.jpg",
 *   "purpose": "user_data",
 *   "expires_at": 1700003600
 * }
 * </pre>
 * {@code expires_at} 仅在上传时设置了有效期才会出现。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekFileObject {

    /** 文件标识符，形如 file-api-...，可在对话补全请求中引用 */
    private String id;

    /** 对象类型，固定为 file */
    private String object;

    /** 文件大小（字节） */
    private Long bytes;

    /** 创建时的 Unix 时间戳（秒） */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 文件名 */
    private String filename;

    /** 文件用途：user_data / text_recognition / rich_layout_recognition */
    private String purpose;

    /** 过期时间 Unix 时间戳（秒），仅设置了有效期时出现 */
    @JsonProperty("expires_at")
    private Long expiresAt;
}
