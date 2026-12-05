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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 阿里云百炼 创建 Response 请求参数（OpenAI 兼容 Responses API）。
 *
 * <pre>
 * POST https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/responses
 * </pre>
 *
 * <p>与智谱 / OpenAI 的差异：{@code store} 默认 {@code true}（只有 store=true 的响应才能被
 * 查询、删除及 previous_response_id 引用）；支持阿里云扩展参数 {@code enable_thinking}、
 * {@code prompt_cache_options}；内置工具包含 {@code web_search / web_extractor / code_interpreter /
 * web_search_image / image_search / file_search / mcp}。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-api-via-openai-responses
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AliyunOpenaiResponseCreateRequest {

    /** 默认模型 */
    public static final String DEFAULT_MODEL = "qwen3.8-flash";

    /** 采样温度下限（开区间） */
    public static final double TEMPERATURE_MIN = 0.0;

    /** 采样温度上限（开区间，取值范围 [0, 2)） */
    public static final double TEMPERATURE_MAX = 2.0;

    /** 核采样下限（开区间） */
    public static final double TOP_P_MIN = 0.0;

    /** 核采样上限（闭区间 (0, 1.0]） */
    public static final double TOP_P_MAX = 1.0;

    /** max_output_tokens 最小值 */
    public static final int MAX_OUTPUT_TOKENS_MIN = 16;

    /** tool_choice 字符串模式白名单 */
    public static final Set<String> TOOL_CHOICES = Set.of("auto", "none", "required");

    /** reasoning.effort 白名单（实际档位因模型而异，百炼会做映射） */
    public static final Set<String> REASONING_EFFORTS = Set.of(
            "none", "minimal", "low", "medium", "high", "xhigh", "max");

    /** text.format.type 白名单 */
    public static final Set<String> TEXT_FORMATS = Set.of("text", "json_object", "json_schema");

    /** 输入项类型：消息（user / system / assistant / developer） */
    public static final String INPUT_TYPE_MESSAGE = "message";

    /** 输入项类型：函数调用 */
    public static final String INPUT_TYPE_FUNCTION_CALL = "function_call";

    /** 输入项类型：函数调用结果 */
    public static final String INPUT_TYPE_FUNCTION_CALL_OUTPUT = "function_call_output";

    /** 输入项类型：自定义工具调用 */
    public static final String INPUT_TYPE_CUSTOM_TOOL_CALL = "custom_tool_call";

    /** 输入项类型：自定义工具调用结果 */
    public static final String INPUT_TYPE_CUSTOM_TOOL_CALL_OUTPUT = "custom_tool_call_output";

    /** 输入项类型：思维链 */
    public static final String INPUT_TYPE_REASONING = "reasoning";

    /** 输入项类型：联网搜索调用 */
    public static final String INPUT_TYPE_WEB_SEARCH_CALL = "web_search_call";

    /** 输入项 type 白名单 */
    public static final Set<String> INPUT_TYPES = Set.of(
            INPUT_TYPE_MESSAGE, INPUT_TYPE_FUNCTION_CALL, INPUT_TYPE_FUNCTION_CALL_OUTPUT,
            INPUT_TYPE_CUSTOM_TOOL_CALL, INPUT_TYPE_CUSTOM_TOOL_CALL_OUTPUT, INPUT_TYPE_REASONING,
            INPUT_TYPE_WEB_SEARCH_CALL);

    /** 工具类型白名单 */
    public static final Set<String> TOOL_TYPES = Set.of(
            "function", "custom", "namespace", "web_search", "web_extractor", "code_interpreter",
            "web_search_image", "image_search", "file_search", "mcp");

    /** 模型名称，必填 */
    @Builder.Default
    private String model = DEFAULT_MODEL;

    /** 可选：按 provider uid 取 apiKey / baseUrl；为空时走全局 spring.ai.aliyun_openai.* 配置 */
    private String providerUid;

    /**
     * 模型输入，必填：纯文本字符串，或输入项数组。
     * <p>
     * 为兼容两种形态声明为 {@code Object}：传 {@link String} 时序列化为 JSON 字符串，
     * 传 {@code List<Map<String, Object>>} 时序列化为输入项数组。
     */
    private Object input;

    /** 系统指令，插入到上下文起始位置 */
    private String instructions;

    /** 是否 SSE 流式返回，默认 false */
    @Builder.Default
    private Boolean stream = Boolean.FALSE;

    /** 是否储存本次响应，默认 true（阿里云与 OpenAI 一致；store=false 时不可查询/删除/多轮引用） */
    @Builder.Default
    private Boolean store = Boolean.TRUE;

    /** 采样温度 [0, 2) */
    private Double temperature;

    /** 核采样 (0, 1.0] */
    @JsonProperty("top_p")
    private Double topP;

    /** 最大输出 tokens，最小 16 */
    @JsonProperty("max_output_tokens")
    private Integer maxOutputTokens;

    /** 上一轮响应 id，用于多轮；有效期 7 天，不能与 conversation 同时使用 */
    @JsonProperty("previous_response_id")
    private String previousResponseId;

    /** 会话 id（Conversations API），不能与 previous_response_id 同时使用 */
    private String conversation;

    /** 可调用工具 */
    private List<Map<String, Object>> tools;

    /** auto / none / required，或对象模式 {"type":"allowed_tools","mode":...,"tools":[...]} */
    @JsonProperty("tool_choice")
    private Object toolChoice;

    /** 是否允许并行工具调用 */
    @JsonProperty("parallel_tool_calls")
    private Boolean parallelToolCalls;

    /** 思考强度配置 */
    private Reasoning reasoning;

    /** 是否开启思考模式（阿里云扩展，建议用 reasoning.effort 替代） */
    @JsonProperty("enable_thinking")
    private Boolean enableThinking;

    /** 文本输出格式 */
    private TextFormat text;

    /** 显式缓存配置（仅 qwen4-max） */
    @JsonProperty("prompt_cache_options")
    private PromptCacheOptions promptCacheOptions;

    /** 自定义元数据，原样回显 */
    private Map<String, String> metadata;

    /** Session 缓存开关（请求头 x-dashscope-session-cache） */
    @JsonProperty("session_cache")
    private Boolean sessionCache;

    public AliyunOpenaiResponseCreateRequest setInputText(String text) {
        this.input = text;
        return this;
    }

    public AliyunOpenaiResponseCreateRequest setInputItems(List<Map<String, Object>> items) {
        this.input = items;
        return this;
    }

    public static Map<String, Object> message(String role, List<Map<String, Object>> contentParts) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_MESSAGE);
        item.put("role", role);
        item.put("content", contentParts);
        return item;
    }

    public static Map<String, Object> userMessage(String text) {
        return message("user", List.of(inputText(text)));
    }

    public static Map<String, Object> inputText(String text) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "input_text");
        part.put("text", text);
        return part;
    }

    public static Map<String, Object> inputImage(String imageUrl) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "input_image");
        part.put("image_url", imageUrl);
        return part;
    }

    /** 仅部分模型支持：qwen4-max / qwen3.8-flash / qwen3.8-max / qwen3.5-ocr */
    public static Map<String, Object> inputFile(String fileUrl) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "input_file");
        part.put("file_url", fileUrl);
        return part;
    }

    public static Map<String, Object> functionCall(String name, String callId, String arguments) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_FUNCTION_CALL);
        item.put("name", name);
        item.put("call_id", callId);
        item.put("arguments", arguments);
        return item;
    }

    public static Map<String, Object> functionCallOutput(String callId, Object output) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_FUNCTION_CALL_OUTPUT);
        item.put("call_id", callId);
        item.put("output", output);
        return item;
    }

    public static Map<String, Object> functionTool(String name, String description, Map<String, Object> parameters) {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", "function");
        tool.put("name", name);
        if (description != null) {
            tool.put("description", description);
        }
        if (parameters != null) {
            tool.put("parameters", parameters);
        }
        return tool;
    }

    /** 内置工具：联网搜索 */
    public static Map<String, Object> hostedTool(String type) {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", type);
        return tool;
    }

    public static Reasoning reasoning(String effort) {
        Reasoning reasoning = new Reasoning();
        reasoning.setEffort(effort);
        return reasoning;
    }

    public static TextFormat textFormat(String type) {
        TextFormat text = new TextFormat();
        TextFormat.Format format = new TextFormat.Format();
        format.setType(type);
        text.setFormat(format);
        return text;
    }

    public static List<Map<String, Object>> newInputItems() {
        return new ArrayList<>();
    }

    /** 思考配置 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Reasoning {

        /** 思考强度：none / minimal / low / medium / high / xhigh / max */
        private String effort;

        /** 思维链返回形式；qwen4-max 设为 auto 开启摘要 */
        private String summary;
    }

    /** 文本输出格式 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TextFormat {

        private Format format;

        @Data
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public static class Format {

            /** text / json_object / json_schema */
            private String type;

            /** json_schema 配置：{ name, schema, strict } */
            private Map<String, Object> jsonSchema;
        }
    }

    /** 显式缓存配置 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class PromptCacheOptions {

        /** implicit（默认）/ explicit */
        private String mode;

        /** 5m（默认）/ 1h */
        private String ttl;
    }
}
