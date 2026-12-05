/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.response;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 Response 流式事件（SSE）
 * https://docs.bigmodel.cn/api-reference/response/创建-response
 *
 * <p>
 * {@code stream=true} 时按 SSE 推送事件，每个 data 均为 JSON，按 {@code type} 区分，均含
 * {@code sequence_number}。流结束以 {@code response.completed / failed / incomplete / error} 为准，
 * 官方不发送 {@code data: [DONE]}。
 * </p>
 *
 * <p>
 * 不同事件携带的字段差异较大（delta / text / item / part / response 等），本类聚合了全部事件的
 * 字段集，未出现的字段为 null，调用方按 {@code type} 读取对应字段即可。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiResponseStreamEvent {

    // ────────────────────── 生命周期事件 ──────────────────────

    /** 响应被创建时触发 */
    public static final String TYPE_RESPONSE_CREATED = "response.created";

    /** 响应进行中时触发 */
    public static final String TYPE_RESPONSE_IN_PROGRESS = "response.in_progress";

    /** 响应已完成时触发 */
    public static final String TYPE_RESPONSE_COMPLETED = "response.completed";

    /** 响应失败时触发 */
    public static final String TYPE_RESPONSE_FAILED = "response.failed";

    /** 响应以未完成状态结束时触发 */
    public static final String TYPE_RESPONSE_INCOMPLETE = "response.incomplete";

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

    // ────────────────────── 文本 / 推理 / 函数调用事件 ──────────────────────

    /** 有新增文本片段 */
    public static final String TYPE_OUTPUT_TEXT_DELTA = "response.output_text.delta";

    /** 文本内容完成 */
    public static final String TYPE_OUTPUT_TEXT_DONE = "response.output_text.done";

    /** 函数调用参数片段 */
    public static final String TYPE_FUNCTION_CALL_ARGUMENTS_DELTA = "response.function_call_arguments.delta";

    /** 函数调用参数完成 */
    public static final String TYPE_FUNCTION_CALL_ARGUMENTS_DONE = "response.function_call_arguments.done";

    /** 推理文本片段 */
    public static final String TYPE_REASONING_TEXT_DELTA = "response.reasoning_text.delta";

    /** 推理文本完成 */
    public static final String TYPE_REASONING_TEXT_DONE = "response.reasoning_text.done";

    // ────────────────────── 联网搜索事件 ──────────────────────

    /** 联网搜索进行中 */
    public static final String TYPE_WEB_SEARCH_IN_PROGRESS = "response.web_search_call.in_progress";

    /** 联网搜索中 */
    public static final String TYPE_WEB_SEARCH_SEARCHING = "response.web_search_call.searching";

    /** 联网搜索完成 */
    public static final String TYPE_WEB_SEARCH_COMPLETED = "response.web_search_call.completed";

    /** 终止事件集合：收到其中任一即表示流结束 */
    public static final List<String> TERMINAL_TYPES = List.of(
            TYPE_RESPONSE_COMPLETED, TYPE_RESPONSE_FAILED, TYPE_RESPONSE_INCOMPLETE, TYPE_ERROR);

    /** 事件类型 */
    private String type;

    /** 事件序列号 */
    @JsonProperty("sequence_number")
    private Long sequenceNumber;

    /** 生命周期事件携带的 Response 对象 */
    private ZhipuaiResponse response;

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
    private ZhipuaiResponse.OutputItem item;

    /** 添加 / 完成的内容部分 */
    private Map<String, Object> part;

    /** 新增的文本片段（output_text.delta / reasoning_text.delta）或函数参数增量 */
    private String delta;

    /** 完成的文本内容（output_text.done / reasoning_text.done）或完整函数参数 */
    private String text;

    /** 错误事件携带的错误对象 */
    private Map<String, Object> error;

    public boolean isTerminal() {
        return type != null && TERMINAL_TYPES.contains(type);
    }

    public boolean isOutputTextDelta() {
        return TYPE_OUTPUT_TEXT_DELTA.equals(type);
    }

    public boolean isReasoningTextDelta() {
        return TYPE_REASONING_TEXT_DELTA.equals(type);
    }

    public boolean isFunctionCallArgumentsDelta() {
        return TYPE_FUNCTION_CALL_ARGUMENTS_DELTA.equals(type);
    }

    /**
     * 是否为文本类增量事件（输出文本 / 推理文本 / 函数参数），可直接取 {@link #getDelta()}。
     */
    public boolean isDelta() {
        return isOutputTextDelta() || isReasoningTextDelta() || isFunctionCallArgumentsDelta();
    }
}
