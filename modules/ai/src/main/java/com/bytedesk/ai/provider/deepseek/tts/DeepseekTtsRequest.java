/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.tts;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.Data;

/**
 * DeepSeek 语音合成请求
 * https://api-docs.deepseek.com/zh-cn/api/tts/
 *
 * <pre>
 * {"text": "Hello from DeepSeek.", "voice_id": "stella", "format": "wav"}
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DeepseekTtsRequest {

    /** 音色：女声 */
    public static final String VOICE_STELLA = "stella";

    /** 音色：男声 */
    public static final String VOICE_TIDE = "tide";

    /** 官方：wav 返回完整 WAV 文件 */
    public static final String FORMAT_WAV = "wav";

    /** 官方：pcm 返回 24 kHz / 16 bit 有符号 / 单声道裸 PCM */
    public static final String FORMAT_PCM = "pcm";

    /** pcm 采样率 */
    public static final int PCM_SAMPLE_RATE = 24_000;

    /** 官方：请求体最大 64 KiB */
    public static final int MAX_BODY_BYTES = 64 * 1024;

    /** 要朗读的文本，必填，不能为空 */
    private String text;

    /** 音色 stella / tide，默认 stella */
    @com.fasterxml.jackson.annotation.JsonProperty("voice_id")
    private String voiceId;

    /** 音频格式 wav / pcm，默认 wav */
    private String format;

    /** 朗读前是否去掉 Markdown 格式，默认 true */
    @com.fasterxml.jackson.annotation.JsonProperty("filter_markdown")
    private Boolean filterMarkdown;
}
