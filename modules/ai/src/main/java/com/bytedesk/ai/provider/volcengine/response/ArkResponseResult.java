/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.response;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 火山引擎方舟 Responses API 结果（由 {@code Response} 提炼）
 *
 * <p>{@code output[]} 可能包含三类项：</p>
 * <ul>
 * <li>{@code message} → 合并 {@code output_text} 为 {@link #text}；</li>
 * <li>{@code reasoning} → 合并 {@code summary[].text} 为 {@link #reasoningSummary}（深度思考摘要）；</li>
 * <li>{@code function_call} → 收集到 {@link #functionCalls}（含 call_id / name / arguments，
 *     需在下一轮以 {@code function_call_output} 回传）。</li>
 * </ul>
 *
 * <p>生命周期状态（{@link #status}）：{@code in_progress} → {@code completed} /
 * {@code incomplete}（附 {@link #incompleteDetails}）/ {@code failed}（附 {@link #error}），
 * 见 https://console.volcengine.com/ark/region:cn-beijing/docs/response-lifecycle 。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark Responses API result")
public class ArkResponseResult {

    /** Response 唯一 id，可作为下一轮 previous_response_id */
    private String id;

    /** 实际使用的模型 */
    private String model;

    /** 响应状态：completed / incomplete / failed / in_progress */
    private String status;

    /** 创建时间（Unix 秒） */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 上一轮 Response id（创建时若传入 previous_response_id 则回显） */
    @JsonProperty("previous_response_id")
    private String previousResponseId;

    /** 状态为 failed 时的错误信息（code / message） */
    private ResponseError error;

    /** 状态为 incomplete 时的未完成原因 */
    @JsonProperty("incomplete_details")
    private IncompleteDetails incompleteDetails;

    /** 模型输出文本（output_text 合并） */
    private String text;

    /** 深度思考内容摘要（reasoning.summary[].text 合并） */
    @JsonProperty("reasoning_summary")
    private String reasoningSummary;

    /** 思考内容加密原文（多轮工具调用时可手动回传） */
    @JsonProperty("encrypted_content")
    private String encryptedContent;

    /** 工具调用列表（模型请求调用自定义函数时返回） */
    @JsonProperty("function_calls")
    private List<FunctionCall> functionCalls;

    /**
     * 原始输出项摘要（内置工具 web_search / knowledge_search / image_process / mcp 等的调用记录）。
     * 每项含 {@code type}（如 web_search_call）、{@code id} 与 {@code data}（该项原始 JSON）。
     */
    @JsonProperty("output_items")
    private List<OutputItem> outputItems;

    /** token 用量 */
    private Usage usage;

    /** 过期时间（Unix 秒），store=true 时返回 */
    @JsonProperty("expire_at")
    private Long expireAt;

    /** 是否有工具调用（便捷判断） */
    public boolean hasFunctionCalls() {
        return functionCalls != null && !functionCalls.isEmpty();
    }

    /**
     * 输出项摘要（用于内置工具调用记录）
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class OutputItem {

        /** 项类型：web_search_call / knowledge_search_call / image_process_call / mcp_call / mcp_approval_request 等 */
        private String type;

        /** 项 id（mcp_approval_request 的审批 id 即此项 id） */
        private String id;

        /** 该项原始 JSON（保留 action / queries / arguments / output / error 等全部字段） */
        private Object data;

        /** 状态（若有） */
        private String status;
    }

    /**
     * 工具调用项
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FunctionCall {

        /** 项 id */
        private String id;

        /** 调用 id，回传结果时放入 function_call_output.call_id */
        @JsonProperty("call_id")
        private String callId;

        /** 函数名 */
        private String name;

        /** 调用参数（JSON 字符串） */
        private String arguments;
    }

    /**
     * 失败信息（对应 Responses API {@code error}，status=failed 时返回）
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ResponseError {

        /** 错误码 */
        private String code;

        /** 错误描述 */
        private String message;
    }

    /**
     * 未完成详情（对应 Responses API {@code incomplete_details}，status=incomplete 时返回）
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class IncompleteDetails {

        /** 未完成原因，如 max_output_tokens / content_filter */
        private String reason;
    }

    /**
     * token 用量（对应 Responses API {@code usage}）
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Usage {

        /** 输入 token 数 */
        @JsonProperty("input_tokens")
        private Long inputTokens;

        /** 输出 token 数 */
        @JsonProperty("output_tokens")
        private Long outputTokens;

        /** 总 token 数 */
        @JsonProperty("total_tokens")
        private Long totalTokens;

        /** 缓存命中的输入 token 数 */
        @JsonProperty("cached_tokens")
        private Long cachedTokens;

        /** 思考内容 token 数（计费仍按原始思考内容计算） */
        @JsonProperty("reasoning_tokens")
        private Long reasoningTokens;
    }
}
