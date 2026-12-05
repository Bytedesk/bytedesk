/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.response;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 阿里云百炼 Response 流式事件（SSE）。
 *
 * <p>{@code stream=true} 时按 SSE 推送事件，每个 data 均为 JSON，按 {@code type} 区分。百炼兼容
 * OpenAI 事件流，文本增量事件为 {@code response.output_text.delta / done}；流结束以
 * {@code response.completed / failed / incomplete / cancelled} 及 {@code error} 为准。</p>
 *
 * <p>不同事件携带的字段差异较大，本类聚合了全部事件的字段集，未出现的字段为 null。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-api-via-openai-responses
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AliyunOpenaiResponseStreamEvent {

    // ────────────────────── 生命周期事件 ──────────────────────

    public static final String TYPE_RESPONSE_CREATED = "response.created";

    public static final String TYPE_RESPONSE_IN_PROGRESS = "response.in_progress";

    public static final String TYPE_RESPONSE_COMPLETED = "response.completed";

    public static final String TYPE_RESPONSE_FAILED = "response.failed";

    public static final String TYPE_RESPONSE_INCOMPLETE = "response.incomplete";

    /** 阿里云扩展：响应被取消 */
    public static final String TYPE_RESPONSE_CANCELLED = "response.cancelled";

    /** 阿里云扩展：请求排队中 */
    public static final String TYPE_RESPONSE_QUEUED = "response.queued";

    public static final String TYPE_ERROR = "error";

    // ────────────────────── 输出项 / 内容块事件 ──────────────────────

    public static final String TYPE_OUTPUT_ITEM_ADDED = "response.output_item.added";

    public static final String TYPE_OUTPUT_ITEM_DONE = "response.output_item.done";

    public static final String TYPE_CONTENT_PART_ADDED = "response.content_part.added";

    public static final String TYPE_CONTENT_PART_DONE = "response.content_part.done";

    // ────────────────────── 文本 / 推理 / 函数调用事件 ──────────────────────

    public static final String TYPE_OUTPUT_TEXT_DELTA = "response.output_text.delta";

    public static final String TYPE_OUTPUT_TEXT_DONE = "response.output_text.done";

    public static final String TYPE_FUNCTION_CALL_ARGUMENTS_DELTA = "response.function_call_arguments.delta";

    public static final String TYPE_FUNCTION_CALL_ARGUMENTS_DONE = "response.function_call_arguments.done";

    public static final String TYPE_REASONING_SUMMARY_PART_ADDED = "response.reasoning_summary_part.added";

    public static final String TYPE_REASONING_SUMMARY_TEXT_DELTA = "response.reasoning_summary_text.delta";

    public static final String TYPE_REASONING_SUMMARY_TEXT_DONE = "response.reasoning_summary_text.done";

    /** 终止事件集合：收到其中任一即表示流结束 */
    public static final List<String> TERMINAL_TYPES = List.of(
            TYPE_RESPONSE_COMPLETED, TYPE_RESPONSE_FAILED, TYPE_RESPONSE_INCOMPLETE,
            TYPE_RESPONSE_CANCELLED, TYPE_ERROR);

    /** 事件类型 */
    private String type;

    /** 事件序列号 */
    @JsonProperty("sequence_number")
    private Long sequenceNumber;

    /** 生命周期事件携带的 Response 对象 */
    private AliyunOpenaiResponse response;

    /** 被添加 / 完成的输出项索引 */
    @JsonProperty("output_index")
    private Integer outputIndex;

    /** 新增 / 完成的内容部分索引 */
    @JsonProperty("content_index")
    private Integer contentIndex;

    /** 所属输出项的唯一 ID */
    @JsonProperty("item_id")
    private String itemId;

    /** 新增 / 完成的输出项 */
    private AliyunOpenaiResponse.OutputItem item;

    /** 添加 / 完成的内容部分 */
    private Map<String, Object> part;

    /** 新增的文本片段（output_text.delta / reasoning_summary_text.delta）或函数参数增量 */
    private String delta;

    /** 完成的文本内容（output_text.done / reasoning_summary_text.done）或完整函数参数 */
    private String text;

    /** 错误事件携带的错误对象 */
    private Map<String, Object> error;

    public boolean isTerminal() {
        return type != null && TERMINAL_TYPES.contains(type);
    }

    public boolean isOutputTextDelta() {
        return TYPE_OUTPUT_TEXT_DELTA.equals(type);
    }

    public boolean isReasoningSummaryTextDelta() {
        return TYPE_REASONING_SUMMARY_TEXT_DELTA.equals(type);
    }

    public boolean isFunctionCallArgumentsDelta() {
        return TYPE_FUNCTION_CALL_ARGUMENTS_DELTA.equals(type);
    }

    /**
     * 是否为文本类增量事件（输出文本 / 推理摘要 / 函数参数），可直接取 {@link #getDelta()}。
     */
    public boolean isDelta() {
        return isOutputTextDelta() || isReasoningSummaryTextDelta() || isFunctionCallArgumentsDelta();
    }
}
