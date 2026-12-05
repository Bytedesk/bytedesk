/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.tts;

import java.util.Set;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 文本转语音 请求
 * https://docs.bigmodel.cn/api-reference/模型-api/文本转语音
 *
 * <p>
 * 请求体为 JSON。{@code model} / {@code input} / {@code voice} 为必填；其余字段为空时不序列化，
 * 由智谱平台按官方默认值处理。
 * </p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ZhipuaiTtsRequest {

    /** 模型编码（官方当前唯一可选值） */
    public static final String DEFAULT_MODEL = "glm-tts";

    /** 默认音色：彤彤 */
    public static final String DEFAULT_VOICE = "tongtong";

    /** 官方系统音色（支持系统音色以及复刻音色，复刻音色 id 由音色复刻接口返回） */
    public static final Set<String> SYSTEM_VOICES = Set.of(
            "tongtong", "chuichui", "xiaochen", "jam", "kazi", "douji", "luodo");

    /** 音频输出格式：wav */
    public static final String FORMAT_WAV = "wav";

    /** 音频输出格式：pcm（默认） */
    public static final String FORMAT_PCM = "pcm";

    /** 官方支持的音频输出格式 */
    public static final Set<String> RESPONSE_FORMATS = Set.of(FORMAT_WAV, FORMAT_PCM);

    /** 流式返回编码格式：base64（默认） */
    public static final String ENCODE_BASE64 = "base64";

    /** 流式返回编码格式：hex */
    public static final String ENCODE_HEX = "hex";

    /** 官方支持的流式返回编码格式 */
    public static final Set<String> ENCODE_FORMATS = Set.of(ENCODE_BASE64, ENCODE_HEX);

    /** input 最大长度（字符） */
    public static final int MAX_INPUT_LENGTH = 1024;

    /** 语速默认值 */
    public static final double DEFAULT_SPEED = 1.0;

    /** 语速最小值 */
    public static final double MIN_SPEED = 0.5;

    /** 语速最大值 */
    public static final double MAX_SPEED = 2.0;

    /** 音量默认值 */
    public static final double DEFAULT_VOLUME = 1.0;

    /** 音量最大值（取值范围为 (0, 10]，不含 0） */
    public static final double MAX_VOLUME = 10.0;

    /** 要使用的 TTS 模型，固定 {@code glm-tts} */
    private String model;

    /** 要转换为语音的文本，最多 1024 字符 */
    private String input;

    /** 生成音频时使用的音色，默认 {@code tongtong} */
    private String voice;

    /**
     * 是否启用流式输出：true 时模型通过标准 Event Stream 逐块返回生成的音频内容，
     * 此时 {@code response_format} 仅支持 {@code pcm}
     */
    private Boolean stream;

    /** 语速，默认 1.0，取值范围 [0.5, 2] */
    private Double speed;

    /** 音量，默认 1.0，取值范围 (0, 10] */
    private Double volume;

    /** 音频输出格式：wav / pcm，默认 pcm */
    @JsonProperty("response_format")
    private String responseFormat;

    /** 仅流式返回时生效，决定返回的编码格式：base64 / hex，默认 base64 */
    @JsonProperty("encode_format")
    private String encodeFormat;

    /** 是否添加 AI 生成水印，默认 true；关闭仅对已完成去水印动作的用户生效 */
    @JsonProperty("watermark_enabled")
    private Boolean watermarkEnabled;
}
