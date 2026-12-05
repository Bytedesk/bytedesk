/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.asr;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 语音转文本 响应
 * https://docs.bigmodel.cn/api-reference/模型-api/语音转文本
 *
 * <p>
 * 同步模式（stream=false）返回完整转录内容；流式模式（stream=true）每个 SSE data 帧也使用本结构，
 * 此时携带 {@code type} 与 {@code delta}，以 {@code data: [DONE]} 结束。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiAsrResponse {

    /** 模型编码（官方当前唯一可选值） */
    public static final String DEFAULT_MODEL = "glm-asr-2512";

    /** 流式事件类型：正在转录 */
    public static final String TYPE_TEXT_DELTA = "transcript.text.delta";

    /** 流式事件类型：转录完成 */
    public static final String TYPE_TEXT_DONE = "transcript.text.done";

    /** 流式结束标记 */
    public static final String STREAM_DONE = "[DONE]";

    /** 任务 ID */
    private String id;

    /** 请求创建时间，秒级 Unix 时间戳 */
    private Long created;

    /** 请求标识符 */
    @JsonProperty("request_id")
    private String requestId;

    /** 模型名称 */
    private String model;

    /** 音频转录的完整内容（同步模式） */
    private String text;

    /** 音频转录事件类型（流式模式）：transcript.text.delta / transcript.text.done */
    private String type;

    /** 模型增量返回的音频转录信息（流式模式） */
    private String delta;

    /** 是否为流式的文本增量帧 */
    @JsonIgnore
    public boolean isTextDelta() {
        return TYPE_TEXT_DELTA.equals(type);
    }

    /** 是否为流式的转录完成帧 */
    @JsonIgnore
    public boolean isTextDone() {
        return TYPE_TEXT_DONE.equals(type);
    }
}
