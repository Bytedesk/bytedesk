/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 12:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Responses API 流式事件摘要（SSE 透传用）
 *
 * <p>方舟流式事件共 60+ 种，按用途归为以下类别（{@link #category}），便于前端按需订阅：</p>
 * <ul>
 * <li>{@code lifecycle}：response.created / in_progress / completed / incomplete / failed；</li>
 * <li>{@code text}：response.output_text.delta / done；</li>
 * <li>{@code reasoning}：response.reasoning_summary_text.* / reasoning_text.* / reasoning_raw_text.*；</li>
 * <li>{@code function_call}：response.function_call_arguments.delta / done；</li>
 * <li>{@code transcription}：response.transcription_text.delta / done、transcription_part.added / done；</li>
 * <li>{@code tool}：web_search / knowledge_search / image_process / mcp / doubao_app / agent_tool_call 等内置工具事件；</li>
 * <li>{@code error}：服务端错误事件（code / message / param）。</li>
 * </ul>
 *
 * <ul>
 * <li>生命周期：https://console.volcengine.com/ark/region:cn-beijing/docs/response-lifecycle</li>
 * <li>工具调用事件：https://console.volcengine.com/ark/region:cn-beijing/docs/streaming-responses-tools</li>
 * <li>语音转写与错误事件：https://console.volcengine.com/ark/region:cn-beijing/docs/audio-and-errors</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark Responses API stream event")
public class ArkResponseStreamEvent {

    public static final String CATEGORY_LIFECYCLE = "lifecycle";
    public static final String CATEGORY_TEXT = "text";
    public static final String CATEGORY_REASONING = "reasoning";
    public static final String CATEGORY_FUNCTION_CALL = "function_call";
    public static final String CATEGORY_TRANSCRIPTION = "transcription";
    public static final String CATEGORY_TOOL = "tool";
    public static final String CATEGORY_ERROR = "error";

    /** 事件类别：lifecycle / text / reasoning / function_call / transcription / tool / error */
    private String category;

    /** 原始事件类型，如 response.output_text.delta */
    private String type;

    /** 序列号（事件顺序） */
    @JsonProperty("sequence_number")
    private Long sequenceNumber;

    /** 所属输出项 id（若有） */
    @JsonProperty("item_id")
    private String itemId;

    /** 输出项索引（若有） */
    @JsonProperty("output_index")
    private Long outputIndex;

    /** 增量文本（text / reasoning / function_call / transcription 类事件） */
    private String delta;

    /** 转写索引（transcription 类事件） */
    @JsonProperty("transcription_index")
    private Long transcriptionIndex;

    /** 片段起始时间（毫秒，transcription 类事件） */
    @JsonProperty("start_time")
    private Long startTime;

    /** 片段结束时间（毫秒，transcription 类事件） */
    @JsonProperty("end_time")
    private Long endTime;

    /** 错误码（error 类事件） */
    private String code;

    /** 错误信息（error 类事件） */
    private String message;

    /** 出错参数名（error 类事件） */
    private String param;

    /** 原始事件 JSON（snake_case，保留全部字段） */
    private Object raw;
}
