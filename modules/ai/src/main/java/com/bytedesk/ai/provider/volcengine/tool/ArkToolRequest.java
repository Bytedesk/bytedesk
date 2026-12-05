/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 11:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.tool;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 工具调用请求：在 Responses API 请求上附加 {@code tools[]} 与 {@code max_tool_calls}
 *
 * <p>请求体其余字段与 {@code ArkResponseRequest} 一致（input / input_items / instructions /
 * previous_response_id / store / max_output_tokens / thinking / reasoning / stream 等），
 * 由 {@code ArkToolService} 透传给 Responses API。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark tool-calling request (Responses API + tools[])")
public class ArkToolRequest {

    /** 模型编码或接入点 ID，默认 doubao-seed-2-1-pro-260915 */
    private String model;

    /** 纯文本输入 */
    private String input;

    /** 结构化输入项（消息 / function_call_output / mcp_approval_response 等） */
    @JsonProperty("input_items")
    private List<com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.InputItem> inputItems;

    /** 系统指令 */
    private String instructions;

    /** 上一轮 Response id（多轮 / 工具结果回传 / MCP 审批） */
    @JsonProperty("previous_response_id")
    private String previousResponseId;

    /** 是否持久化，默认 true */
    private Boolean store;

    /** 最大输出 token 数 */
    @JsonProperty("max_output_tokens")
    private Long maxOutputTokens;

    /** 深度思考开关：enabled / disabled / auto */
    @JsonProperty("thinking_type")
    private String thinkingType;

    /** 思考长度：none / minimal / low / medium / high / xhigh / max */
    private String effort;

    /** 工具列表（可混合：自定义函数 + 内置工具 + MCP） */
    private List<ArkToolDefinition> tools;

    /** 工具选择：auto / none / required 或 {"type":"function","name":"..."} */
    @JsonProperty("tool_choice")
    private Object toolChoice;

    /**
     * 一次完整响应中最多执行的工具调用轮次，取值 1~10，默认 3
     * （知识库搜索文档建议设为 1 以限制搜索轮次）
     */
    @JsonProperty("max_tool_calls")
    private Long maxToolCalls;

    /** 是否流式输出 */
    private Boolean stream;
}
