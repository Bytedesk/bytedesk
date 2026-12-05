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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi Response 对象
 * https://platform.kimi.com/docs/api/responses
 *
 * <p>
 * 创建（同步）接口返回此对象；流式事件 {@code response.created / in_progress / completed /
 * incomplete / failed} 中的 {@code response} 字段亦为同一结构。
 * </p>
 * <p>
 * 与 OpenAI / 智谱 Response 的差异：{@code store} 固定为 false，{@code previous_response_id}
 * 固定为 null，不支持服务端多轮，需调用方把上一轮 {@code output} 原样追加到下一轮 {@code input}。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotResponse {

    /** 对象类型，固定为 response */
    public static final String OBJECT_RESPONSE = "response";

    /** 生成状态：进行中 */
    public static final String STATUS_IN_PROGRESS = "in_progress";

    /** 生成状态：已完成 */
    public static final String STATUS_COMPLETED = "completed";

    /** 生成状态：未完成（如达到 max_output_tokens 或 content_filter） */
    public static final String STATUS_INCOMPLETE = "incomplete";

    /** 生成状态：失败 */
    public static final String STATUS_FAILED = "failed";

    /** 输出项类型：推理 */
    public static final String OUTPUT_TYPE_REASONING = "reasoning";

    /** 输出项类型：助手回答 */
    public static final String OUTPUT_TYPE_MESSAGE = "message";

    /** 输出项类型：函数调用 */
    public static final String OUTPUT_TYPE_FUNCTION_CALL = "function_call";

    /** 输出项类型：自定义工具调用 */
    public static final String OUTPUT_TYPE_CUSTOM_TOOL_CALL = "custom_tool_call";

    /** 输出项类型：联网搜索调用 */
    public static final String OUTPUT_TYPE_WEB_SEARCH_CALL = "web_search_call";

    /** 响应的唯一标识符 */
    private String id;

    /** 对象类型，固定为 response */
    private String object;

    /** 响应创建时的 Unix 时间戳 */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 响应结束时的 Unix 时间戳；in_progress / failed 时为 null */
    @JsonProperty("completed_at")
    private Long completedAt;

    /** 响应状态：in_progress / completed / incomplete / failed */
    private String status;

    /** 产生本次响应的模型 */
    private String model;

    /** 输出 item 数组，顺序为 web_search_call（如有）、reasoning、message、工具调用 */
    private List<OutputItem> output;

    /** token 用量 */
    private Usage usage;

    /** status 为 incomplete 时给出原因 */
    @JsonProperty("incomplete_details")
    private IncompleteDetails incompleteDetails;

    /** status 为 failed 时给出错误信息 */
    private ResponseError error;

    /** 回显的系统指令 */
    private String instructions;

    /** 回显的推理配置 */
    private MoonshotResponseCreateRequest.Reasoning reasoning;

    /** 回显的输出文本配置 */
    private MoonshotResponseCreateRequest.TextFormat text;

    /** 回显的工具列表 */
    private List<Map<String, Object>> tools;

    /** 回显的工具调用行为 */
    @JsonProperty("tool_choice")
    private String toolChoice;

    /** 回显的最大输出 tokens */
    @JsonProperty("max_output_tokens")
    private Integer maxOutputTokens;

    /** 回显的采样温度 */
    private Double temperature;

    /** 回显的核采样 */
    @JsonProperty("top_p")
    private Double topP;

    /** 自定义元数据 */
    private Map<String, Object> metadata;

    /** 是否允许并行工具调用 */
    @JsonProperty("parallel_tool_calls")
    private Boolean parallelToolCalls;

    /** 服务层级 */
    @JsonProperty("service_tier")
    private String serviceTier;

    /** 固定为 false（Kimi 不支持服务端存储） */
    private Boolean store;

    /** 固定为 null（Kimi 不支持服务端多轮） */
    @JsonProperty("previous_response_id")
    private String previousResponseId;

    /** 服务端实际应用的上下文缓存写入选项 */
    @JsonProperty("prompt_cache_options")
    private MoonshotResponseCreateRequest.PromptCacheOptions promptCacheOptions;

    public boolean isInProgress() {
        return STATUS_IN_PROGRESS.equals(status);
    }

    public boolean isCompleted() {
        return STATUS_COMPLETED.equals(status);
    }

    public boolean isIncomplete() {
        return STATUS_INCOMPLETE.equals(status);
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
     * 提取所有推理文本（type=reasoning）中的 summary，以换行分隔；无推理时返回空串。
     */
    public String getReasoningText() {
        if (output == null || output.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (OutputItem item : output) {
            if (item == null || !OUTPUT_TYPE_REASONING.equals(item.getType()) || item.getSummary() == null) {
                continue;
            }
            for (SummaryPart part : item.getSummary()) {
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
        return filterOutput(OUTPUT_TYPE_FUNCTION_CALL);
    }

    /**
     * 提取所有自定义工具调用输出项（type=custom_tool_call）。
     */
    public List<OutputItem> getCustomToolCalls() {
        return filterOutput(OUTPUT_TYPE_CUSTOM_TOOL_CALL);
    }

    /**
     * 提取所有联网搜索调用输出项（type=web_search_call）。
     */
    public List<OutputItem> getWebSearchCalls() {
        return filterOutput(OUTPUT_TYPE_WEB_SEARCH_CALL);
    }

    private List<OutputItem> filterOutput(String type) {
        List<OutputItem> items = new ArrayList<>();
        if (output == null) {
            return items;
        }
        for (OutputItem item : output) {
            if (item != null && type.equals(item.getType())) {
                items.add(item);
            }
        }
        return items;
    }

    /**
     * 输出项：推理 / 助手回答 / 函数调用 / 自定义工具调用 / 联网搜索调用，按 type 区分
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OutputItem {

        /** reasoning / message / function_call / custom_tool_call / web_search_call */
        private String type;

        /** 此输出项的唯一标识 */
        private String id;

        /** 消息角色，助手回答固定为 assistant */
        private String role;

        /** 输出项状态：in_progress / completed */
        private String status;

        /**
         * 模型回答内容（type=message）。官方定义为数组，
         * 单个对象时由 Jackson 自动包装。
         */
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        private List<OutputTextPart> content;

        /** 推理摘要（type=reasoning） */
        private List<SummaryPart> summary;

        /** 加密推理内容，固定为 null */
        @JsonProperty("encrypted_content")
        private String encryptedContent;

        /** 回传结果时在 function_call_output 中使用的调用 ID */
        @JsonProperty("call_id")
        private String callId;

        /** 要运行的函数名称 */
        private String name;

        /** 工具所属的命名空间（调用命名空间工具时返回） */
        private String namespace;

        /** 传递给函数的参数 JSON 字符串 */
        private String arguments;

        /** 自定义工具的自由文本输入 */
        private String input;

        /** 联网搜索执行的操作 */
        private WebSearchAction action;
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

        /** 引用标注（如联网搜索来源） */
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

        /** 推理文本 */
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

        /** 实际使用的搜索关键词（单数 query） */
        private String query;

        /** 搜索命中的网页来源（仅在 include 包含 web_search_call.action.sources 时返回） */
        private List<Source> sources;

        /** 图片搜索结果（仅在 include 包含 web_search_call.results 且 search_content_types 含 image 时返回） */
        private List<ImageResult> results;
    }

    /**
     * 搜索命中的网页来源
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Source {

        /** 固定为 url */
        private String type;

        /** 网页链接 */
        private String url;

        /** 网页标题 */
        private String title;
    }

    /**
     * 图片搜索结果
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ImageResult {

        /** 固定为 image_result */
        private String type;

        @JsonProperty("image_url")
        private String imageUrl;

        @JsonProperty("thumbnail_url")
        private String thumbnailUrl;

        @JsonProperty("source_website_url")
        private String sourceWebsiteUrl;

        /** 图片说明文字，仅在开启 caption 时返回 */
        private String caption;
    }

    /**
     * 未完成细节
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class IncompleteDetails {

        /** max_output_tokens / content_filter */
        private String reason;
    }

    /**
     * 错误对象
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ResponseError {

        /** 错误码 */
        private String code;

        /** 错误描述 */
        private String message;
    }

    /**
     * token 用量
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Usage {

        /** 输入 token 数量，含命中缓存的部分 */
        @JsonProperty("input_tokens")
        private Integer inputTokens;

        /** 输入 token 明细 */
        @JsonProperty("input_tokens_details")
        private InputTokensDetails inputTokensDetails;

        /** 输出 token 数量，含推理 token */
        @JsonProperty("output_tokens")
        private Integer outputTokens;

        /** 输出 token 明细 */
        @JsonProperty("output_tokens_details")
        private OutputTokensDetails outputTokensDetails;

        /** 总 token 数量 */
        @JsonProperty("total_tokens")
        private Integer totalTokens;

        /**
         * 输入 token 明细：cached_tokens + cache_write_tokens 与未缓存部分互斥，三者之和等于 input_tokens
         */
        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class InputTokensDetails {

            /** 命中上下文缓存的 token 数量 */
            @JsonProperty("cached_tokens")
            private Integer cachedTokens;

            /** 写入上下文缓存的 token 数量 */
            @JsonProperty("cache_write_tokens")
            private Integer cacheWriteTokens;
        }

        /**
         * 输出 token 明细
         */
        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class OutputTokensDetails {

            /** 推理消耗的 token 数量 */
            @JsonProperty("reasoning_tokens")
            private Integer reasoningTokens;
        }
    }
}
