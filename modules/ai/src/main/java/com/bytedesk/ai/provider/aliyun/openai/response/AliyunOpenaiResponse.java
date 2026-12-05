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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 阿里云百炼 Response 对象（创建 / 检索响应共用此结构）。
 *
 * <p>流式事件 {@code response.created / in_progress / completed / failed / incomplete} 中的
 * {@code response} 字段亦为同一结构。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-api-via-openai-responses
 * https://docs.bailian.console.aliyun.com/zh/model-studio/retrieve-a-response
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AliyunOpenaiResponse {

    /** 对象类型，固定为 response */
    public static final String OBJECT_RESPONSE = "response";

    public static final String STATUS_COMPLETED = "completed";

    public static final String STATUS_FAILED = "failed";

    public static final String STATUS_IN_PROGRESS = "in_progress";

    public static final String STATUS_CANCELLED = "cancelled";

    public static final String STATUS_QUEUED = "queued";

    public static final String STATUS_INCOMPLETE = "incomplete";

    /** 输出项类型：助手回答 */
    public static final String OUTPUT_TYPE_MESSAGE = "message";

    /** 输出项类型：思维链 */
    public static final String OUTPUT_TYPE_REASONING = "reasoning";

    /** 输出项类型：函数调用 */
    public static final String OUTPUT_TYPE_FUNCTION_CALL = "function_call";

    /** 输出项类型：自定义工具调用 */
    public static final String OUTPUT_TYPE_CUSTOM_TOOL_CALL = "custom_tool_call";

    /** 本次响应的唯一标识符，格式为 resp_xxx */
    private String id;

    /** 对象类型，固定为 response */
    private String object;

    /** 响应创建时的 Unix 时间戳（秒） */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 响应生成完成时的 Unix 时间戳（秒），未完成时为 null */
    @JsonProperty("completed_at")
    private Long completedAt;

    /** 响应状态：completed / failed / in_progress / cancelled / queued / incomplete */
    private String status;

    /** 用于生成响应的模型 ID */
    private String model;

    /** 回显原请求的 instructions */
    private String instructions;

    /** 模型未能生成响应时的错误对象 */
    private Map<String, Object> error;

    /** 响应未能完成的细节 */
    @JsonProperty("incomplete_details")
    private Map<String, Object> incompleteDetails;

    /** 模型生成的输出项数组 */
    private List<OutputItem> output;

    /** 回显原请求的 tools */
    private List<Map<String, Object>> tools;

    /** 回显原请求的 tool_choice */
    @JsonProperty("tool_choice")
    private String toolChoice;

    /** 回显原请求的 parallel_tool_calls */
    @JsonProperty("parallel_tool_calls")
    private Boolean parallelToolCalls;

    /** 回显原请求的 temperature */
    private Double temperature;

    /** 回显原请求的 top_p */
    @JsonProperty("top_p")
    private Double topP;

    /** 回显原请求的 store */
    private Boolean store;

    /** 服务等级，固定为 default */
    @JsonProperty("service_tier")
    private String serviceTier;

    /** 是否为后台异步执行的响应，百炼固定为 false */
    private Boolean background;

    /** 回显原请求的 metadata */
    private Map<String, String> metadata;

    /** Token 消耗信息 */
    private Usage usage;

    /** 内置工具使用统计，如 {"web_search":{"count":1}} */
    @JsonProperty("x_tools")
    private Map<String, Object> xTools;

    public boolean isCompleted() {
        return STATUS_COMPLETED.equals(status);
    }

    public boolean isFailed() {
        return STATUS_FAILED.equals(status);
    }

    /**
     * 拼接所有助手回答（type=message）中的文本，以换行分隔；无回答时返回空串。
     * 等价于 OpenAI SDK 的 {@code output_text} 便捷属性。
     */
    public String getOutputText() {
        if (output == null || output.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (OutputItem item : output) {
            if (item == null || !OUTPUT_TYPE_MESSAGE.equals(item.getType()) || item.getContent() == null) {
                continue;
            }
            for (OutputTextPart part : item.getContent()) {
                if (part == null || part.getText() == null) {
                    continue;
                }
                if (!sb.isEmpty()) {
                    sb.append('\n');
                }
                sb.append(part.getText());
            }
        }
        return sb.toString();
    }

    /**
     * 提取所有函数调用 / 自定义工具调用输出项，便于回传 function_call_output / custom_tool_call_output。
     */
    public List<OutputItem> getToolCalls() {
        List<OutputItem> calls = new ArrayList<>();
        if (output == null) {
            return calls;
        }
        for (OutputItem item : output) {
            if (item != null && (OUTPUT_TYPE_FUNCTION_CALL.equals(item.getType())
                    || OUTPUT_TYPE_CUSTOM_TOOL_CALL.equals(item.getType()))) {
                calls.add(item);
            }
        }
        return calls;
    }

    /**
     * 输出项：message / reasoning / function_call / custom_tool_call / web_search_call / code_interpreter_call /
     * web_extractor_call / web_search_image_call / image_search_call / mcp_call / file_search_call，按 type 区分。
     * 工具类输出项字段差异较大，未建模字段以 {@link #extra} 原样保留。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OutputItem {

        private String type;

        /** 输出项唯一标识，所有类型均包含 */
        private String id;

        /** 消息角色，固定为 assistant；仅 type=message 时存在 */
        private String role;

        /** completed / in_progress；reasoning 与 custom_tool_call 不返回此字段 */
        private String status;

        /** 消息内容数组；仅 type=message 时存在 */
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        private List<OutputTextPart> content;

        /** 推理摘要数组；仅 type=reasoning 时存在 */
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        private List<SummaryPart> summary;

        /** 加密的完整思维链（qwen4-max 多轮回传） */
        @JsonProperty("encrypted_content")
        private String encryptedContent;

        /** 工具或函数名称 */
        private String name;

        /** 工具所属命名空间 */
        private String namespace;

        /** 函数调用参数，JSON 字符串 */
        private String arguments;

        /** 自定义工具的自由文本输入 */
        private String input;

        /** 函数调用的唯一标识符 */
        @JsonProperty("call_id")
        private String callId;

        /** 模型生成并执行的代码；code_interpreter_call */
        private String code;

        /** 代码解释器容器 id；code_interpreter_call */
        @JsonProperty("container_id")
        private String containerId;

        /** 抽取目标描述；web_extractor_call */
        private String goal;

        /** 工具调用的输出结果，字符串格式 */
        private String output;

        /** MCP 服务标签；mcp_call */
        @JsonProperty("server_label")
        private String serverLabel;

        /** 未显式建模的字段（action / sources / urls / queries / results / outputs 等） */
        private Map<String, Object> extra;
    }

    /**
     * 输出文本片段
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OutputTextPart {

        /** 固定为 output_text */
        private String type;

        /** 模型生成的文本内容 */
        private String text;

        /** 文本注释数组，通常为空 */
        private List<Map<String, Object>> annotations;
    }

    /**
     * 推理摘要片段
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SummaryPart {

        /** 固定为 summary_text */
        private String type;

        /** 摘要文本 */
        private String text;
    }

    /**
     * Token 消耗信息
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Usage {

        @JsonProperty("input_tokens")
        private Integer inputTokens;

        @JsonProperty("input_tokens_details")
        private InputTokensDetails inputTokensDetails;

        @JsonProperty("output_tokens")
        private Integer outputTokens;

        @JsonProperty("output_tokens_details")
        private OutputTokensDetails outputTokensDetails;

        @JsonProperty("total_tokens")
        private Integer totalTokens;

        /** 计费明细（多模态 Token 拆分） */
        @JsonProperty("x_details")
        private List<Map<String, Object>> xDetails;

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class InputTokensDetails {

            @JsonProperty("cached_tokens")
            private Integer cachedTokens;
        }

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class OutputTokensDetails {

            @JsonProperty("reasoning_tokens")
            private Integer reasoningTokens;
        }
    }
}
