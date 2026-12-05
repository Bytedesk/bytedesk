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
package com.bytedesk.ai.provider.moonshot.response;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi Response 流式事件（SSE）
 * https://platform.kimi.com/docs/api/responses
 *
 * <p>
 * {@code stream=true} 时按 SSE 推送事件，帧形如 {@code event: <type>} 加 {@code data: <json>}，
 * 每个 data 均为 JSON，按 {@code type} 区分，均含 {@code sequence_number}。流结束以
 * {@code response.completed / incomplete / failed / error} 为准。
 * </p>
 *
 * <p>
 * 与智谱 Response 事件的差异：Kimi 推理事件为 {@code response.reasoning_summary_*}（非 reasoning_text），
 * 另有 {@code response.custom_tool_call_input.*} 自定义工具输入事件。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotResponseStreamEvent {

    // ────────────────────── 生命周期事件 ──────────────────────

    /** 响应被创建时触发 */
    public static final String TYPE_RESPONSE_CREATED = "response.created";

    /** 响应进行中时触发 */
    public static final String TYPE_RESPONSE_IN_PROGRESS = "response.in_progress";

    /** 响应已完成时触发 */
    public static final String TYPE_RESPONSE_COMPLETED = "response.completed";

    /** 响应以未完成状态结束时触发 */
    public static final String TYPE_RESPONSE_INCOMPLETE = "response.incomplete";

    /** 响应失败时触发 */
    public static final String TYPE_RESPONSE_FAILED = "response.failed";

    /** 流式过程中发生错误 */
    public static final String TYPE_ERROR = "error";

    // ────────────────────── 输出项 / 内容块事件 ──────────────────────

    /** 添加了新的输出项 */
    public static final String TYPE_OUTPUT_ITEM_ADDED = "response.output_item.added";

    /** 输出项已完成 */
    public static final String TYPE_OUTPUT_ITEM_DONE = "response.output_item.done";

    /** 有新的内容部分被添加 */
    public static final String TYPE_CONTENT_PART_ADDED = "response.content_part.added";

    /** 内容部分添加完成 */
    public static final String TYPE_CONTENT_PART_DONE = "response.content_part.done";

    // ────────────────────── 文本 / 推理 / 函数调用 / 自定义工具事件 ──────────────────────

    /** 有新增文本片段 */
    public static final String TYPE_OUTPUT_TEXT_DELTA = "response.output_text.delta";

    /** 文本内容完成 */
    public static final String TYPE_OUTPUT_TEXT_DONE = "response.output_text.done";

    /** 推理摘要片段被添加 */
    public static final String TYPE_REASONING_SUMMARY_PART_ADDED = "response.reasoning_summary_part.added";

    /** 推理摘要片段添加完成 */
    public static final String TYPE_REASONING_SUMMARY_PART_DONE = "response.reasoning_summary_part.done";

    /** 推理摘要文本片段 */
    public static final String TYPE_REASONING_SUMMARY_TEXT_DELTA = "response.reasoning_summary_text.delta";

    /** 推理摘要文本完成 */
    public static final String TYPE_REASONING_SUMMARY_TEXT_DONE = "response.reasoning_summary_text.done";

    /** 函数调用参数片段 */
    public static final String TYPE_FUNCTION_CALL_ARGUMENTS_DELTA = "response.function_call_arguments.delta";

    /** 函数调用参数完成 */
    public static final String TYPE_FUNCTION_CALL_ARGUMENTS_DONE = "response.function_call_arguments.done";

    /** 自定义工具输入片段 */
    public static final String TYPE_CUSTOM_TOOL_CALL_INPUT_DELTA = "response.custom_tool_call_input.delta";

    /** 自定义工具输入完成 */
    public static final String TYPE_CUSTOM_TOOL_CALL_INPUT_DONE = "response.custom_tool_call_input.done";

    // ────────────────────── 联网搜索事件 ──────────────────────

    /** 联网搜索进行中 */
    public static final String TYPE_WEB_SEARCH_IN_PROGRESS = "response.web_search_call.in_progress";

    /** 联网搜索中 */
    public static final String TYPE_WEB_SEARCH_SEARCHING = "response.web_search_call.searching";

    /** 联网搜索完成 */
    public static final String TYPE_WEB_SEARCH_COMPLETED = "response.web_search_call.completed";

    /** 终止事件集合：收到其中任一即表示流结束 */
    public static final List<String> TERMINAL_TYPES = List.of(
            TYPE_RESPONSE_COMPLETED, TYPE_RESPONSE_INCOMPLETE, TYPE_RESPONSE_FAILED, TYPE_ERROR);

    /** 事件类型 */
    private String type;

    /** 事件序列号，从 0 开始单调递增 */
    @JsonProperty("sequence_number")
    private Long sequenceNumber;

    /** 生命周期事件携带的 Response 对象 */
    private MoonshotResponse response;

    /** 被添加 / 完成的输出项索引 */
    @JsonProperty("output_index")
    private Integer outputIndex;

    /** 新增 / 完成的内容部分索引 */
    @JsonProperty("content_index")
    private Integer contentIndex;

    /** 所属输出项的唯一 ID */
    @JsonProperty("item_id")
    private String itemId;

    /** 添加 / 完成的输出项 */
    private MoonshotResponse.OutputItem item;

    /** 添加 / 完成的内容部分 */
    private Map<String, Object> part;

    /** 添加 / 完成的推理摘要部分 */
    @JsonProperty("summary_index")
    private Integer summaryIndex;

    /** 新增的文本片段（output_text.delta / reasoning_summary_text.delta / 函数参数 / 自定义工具输入） */
    private String delta;

    /** 完成的文本内容（output_text.done / reasoning_summary_text.done）或完整函数参数 / 自定义工具输入 */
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

    public boolean isCustomToolCallInputDelta() {
        return TYPE_CUSTOM_TOOL_CALL_INPUT_DELTA.equals(type);
    }

    /**
     * 是否为增量类事件（输出文本 / 推理摘要 / 函数参数 / 自定义工具输入），可直接取 {@link #getDelta()}。
     */
    public boolean isDelta() {
        return isOutputTextDelta() || isReasoningSummaryTextDelta() || isFunctionCallArgumentsDelta()
                || isCustomToolCallInputDelta();
    }
}
