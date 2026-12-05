/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:34:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.voice;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 音色复刻 请求参数
 * https://docs.bigmodel.cn/api-reference/模型-api/音色复刻
 *
 * <pre>
 * POST https://open.bigmodel.cn/api/paas/v4/voice/clone
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ZhipuaiVoiceCloneRequest {

    /** 音色复刻默认模型编码 */
    public static final String DEFAULT_MODEL = "glm-tts-clone";

    /** 示例音频文件大小上限（字节），官方限制不超过 10M */
    public static final long MAX_SAMPLE_FILE_BYTES = 10L * 1024 * 1024;

    /** 建议示例音频最短时长（秒） */
    public static final int MIN_SAMPLE_DURATION_SECONDS = 3;

    /** 建议示例音频最长时长（秒） */
    public static final int MAX_SAMPLE_DURATION_SECONDS = 30;

    /** 请求唯一标识符长度范围（字符） */
    public static final int REQUEST_ID_MIN_LENGTH = 6;
    public static final int REQUEST_ID_MAX_LENGTH = 64;

    /** 模型，官方固定为 {@code glm-tts-clone} */
    private String model = DEFAULT_MODEL;

    /** 指定唯一的音色名称（必填） */
    @JsonProperty("voice_name")
    private String voiceName;

    /** 示例音频的文本内容，选填 */
    private String text;

    /** 生成试听音频的目标文本内容（必填） */
    private String input;

    /**
     * 示例音频的 file_id，通过文件接口上传获取（必填）。
     * 大小限制不超过 10M，建议音频时长在 3 秒到 30 秒之间
     */
    @JsonProperty("file_id")
    private String fileId;

    /** 请求唯一标识符，长度 6~64 个字符，建议使用 UUID；未提供时平台自动生成 */
    @JsonProperty("request_id")
    private String requestId;
}
