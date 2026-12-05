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

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 Response 对象
 * https://docs.bigmodel.cn/api-reference/response/创建-response
 * https://docs.bigmodel.cn/api-reference/response/查询-response
 *
 * <p>
 * 创建（同步）与查询接口均返回此对象；流式事件 {@code response.created / in_progress / completed /
 * failed / incomplete} 中的 {@code response} 字段亦为同一结构。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiResponse {

    /** 对象类型，固定为 response */
    public static final String OBJECT_RESPONSE = "response";

    /** 生成状态：已完成 */
    public static final String STATUS_COMPLETED = "completed";

    /** 生成状态：失败 */
    public static final String STATUS_FAILED = "failed";

    /** 生成状态：进行中 */
    public static final String STATUS_IN_PROGRESS = "in_progress";

    /** 生成状态：未完成（如达到 max_output_tokens） */
    public static final String STATUS_INCOMPLETE = "incomplete";

    /** 输出项类型：助手回答 */
    public static final String OUTPUT_TYPE_MESSAGE = "message";

    /** 输出项类型：思维链输出 */
    public static final String OUTPUT_TYPE_REASONING = "reasoning";

    /** 输出项类型：函数调用 */
    public static final String OUTPUT_TYPE_FUNCTION_CALL = "function_call";

    /** 输出项类型：联网搜索调用 */
    public static final String OUTPUT_TYPE_WEB_SEARCH_CALL = "web_search_call";

    /** 本次请求的唯一标识 */
    private String id;

    /** 对象类型，固定为 response */
    private String object;

    /** 请求创建时间，Unix 秒时间戳 */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 模型名称 */
    private String model;

    /** 系统指令 */
    private String instructions;

    /** 模型输出最大 token 数，包含回答和思维链 */
    @JsonProperty("max_output_tokens")
    private Integer maxOutputTokens;

    /** 生成状态：completed / failed / in_progress / incomplete */
    private String status;

    /** 采样温度 */
    private Double temperature;

    /** 核采样概率阈值 */
    @JsonProperty("top_p")
    private Double topP;

    /** 模型文本输出格式 */
    private ZhipuaiResponseCreateRequest.TextFormat text;

    /** 同入参 tools */
    private List<java.util.Map<String, Object>> tools;

    /** 模型未能生成响应时的错误对象 */
    private ResponseError error;

    /** 响应未能完成的细节 */
    @JsonProperty("incomplete_details")
    private IncompleteDetails incompleteDetails;

    /** 本轮输出：回答、思维链、工具调用、联网搜索 */
    private List<OutputItem> output;

    /** token 用量 */
    private Usage usage;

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
     * 提取所有函数调用输出项（type=function_call），便于 Agent 执行工具后回传 function_call_output。
     */
    public List<OutputItem> getFunctionCalls() {
        List<OutputItem> calls = new ArrayList<>();
        if (output == null) {
            return calls;
        }
        for (OutputItem item : output) {
            if (item != null && OUTPUT_TYPE_FUNCTION_CALL.equals(item.getType())) {
                calls.add(item);
            }
        }
        return calls;
    }

    /**
     * 输出项：助手回答 / 思维链 / 函数调用 / 联网搜索调用，按 type 区分
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OutputItem {

        /** message / reasoning / function_call / web_search_call */
        private String type;

        /** 消息角色，助手回答固定为 assistant */
        private String role;

        /** 输出消息状态 */
        private String status;

        /** 此输出项的唯一标识 */
        private String id;

        /**
         * 模型回答内容。官方定义为单个 output_text 或其数组，
         * 此处统一接收为数组，单个对象时由 Jackson 自动包装。
         */
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        private List<OutputTextPart> content;

        /** 待执行函数所属命名空间 */
        private String namespace;

        /** 要运行的函数名称 */
        private String name;

        /** 模型生成的函数调用唯一 ID */
        @JsonProperty("call_id")
        private String callId;

        /** 传递给函数的参数 JSON 字符串 */
        private String arguments;

        /** 联网搜索调用中执行的操作 */
        private WebSearchAction action;

        /** 联网搜索结果 */
        private List<java.util.Map<String, Object>> result;
    }

    /**
     * 输出文本片段
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OutputTextPart {

        /** 固定为 output_text */
        private String type;

        /** 模型回答的文本内容 */
        private String text;
    }

    /**
     * 联网搜索操作
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class WebSearchAction {

        /** 操作类型，固定为 search */
        private String type;

        /** 本次搜索关键词 */
        private List<String> queries;

        /** 联网搜索的附加内容源 */
        private List<String> source;
    }

    /**
     * 错误对象
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ResponseError {

        /** 错误码，例如 invalid_request */
        private String code;

        /** 错误描述 */
        private String message;
    }

    /**
     * 未完成细节
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class IncompleteDetails {

        /** 响应未能完成的原因 */
        private String reason;
    }

    /**
     * token 用量
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Usage {

        /** 输入 token 数量 */
        @JsonProperty("input_tokens")
        private Integer inputTokens;

        /** 输入 token 明细 */
        @JsonProperty("input_tokens_details")
        private InputTokensDetails inputTokensDetails;

        /** 模型输出 tokens 数量 */
        @JsonProperty("output_tokens")
        private Integer outputTokens;

        /** 输出 tokens 明细 */
        @JsonProperty("output_tokens_details")
        private OutputTokensDetails outputTokensDetails;

        /**
         * 输入 token 明细
         */
        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class InputTokensDetails {

            /** 缓存 tokens */
            @JsonProperty("cached_tokens")
            private Integer cachedTokens;
        }

        /**
         * 输出 tokens 明细
         */
        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class OutputTokensDetails {

            /** 模型思考的 tokens 数量 */
            @JsonProperty("reasoning_tokens")
            private Integer reasoningTokens;
        }
    }
}
