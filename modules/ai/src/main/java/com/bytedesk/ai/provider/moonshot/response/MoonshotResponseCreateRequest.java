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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi 创建 Response 请求参数
 * https://platform.kimi.com/docs/api/responses
 *
 * <pre>
 * POST https://api.moonshot.cn/v1/responses
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MoonshotResponseCreateRequest {

    /** 默认模型 */
    public static final String DEFAULT_MODEL = "kimi-k3.1-pro";

    /** 默认最大输出 tokens（Kimi K3 系列默认值） */
    public static final int DEFAULT_MAX_OUTPUT_TOKENS = 131072;

    /** 最大输出 tokens 上限 */
    public static final int MAX_OUTPUT_TOKENS_LIMIT = 1048576;

    /** 推理强度：低 */
    public static final String REASONING_EFFORT_LOW = "low";

    /** 推理强度：高 */
    public static final String REASONING_EFFORT_HIGH = "high";

    /** 推理强度：最大（默认） */
    public static final String REASONING_EFFORT_MAX = "max";

    /** reasoning.effort 白名单 */
    public static final Set<String> REASONING_EFFORTS = Set.of(REASONING_EFFORT_LOW, REASONING_EFFORT_HIGH, REASONING_EFFORT_MAX);

    /** 工具选择：由模型判断是否调用（当前唯一支持值） */
    public static final String TOOL_CHOICE_AUTO = "auto";

    /** tool_choice 白名单 */
    public static final Set<String> TOOL_CHOICES = Set.of(TOOL_CHOICE_AUTO);

    /** 输入项类型：消息（user / assistant / developer），省略 type 时按 message 处理 */
    public static final String INPUT_TYPE_MESSAGE = "message";

    /** 输入项类型：推理回放 */
    public static final String INPUT_TYPE_REASONING = "reasoning";

    /** 输入项类型：函数调用（回放） */
    public static final String INPUT_TYPE_FUNCTION_CALL = "function_call";

    /** 输入项类型：函数调用结果 */
    public static final String INPUT_TYPE_FUNCTION_CALL_OUTPUT = "function_call_output";

    /** 输入项类型：自定义工具调用（回放） */
    public static final String INPUT_TYPE_CUSTOM_TOOL_CALL = "custom_tool_call";

    /** 输入项类型：自定义工具调用结果 */
    public static final String INPUT_TYPE_CUSTOM_TOOL_CALL_OUTPUT = "custom_tool_call_output";

    /** 输入项类型：联网搜索调用（回放，转换时会被忽略） */
    public static final String INPUT_TYPE_WEB_SEARCH_CALL = "web_search_call";

    /** 输入项类型：对话中途追加的动态工具 */
    public static final String INPUT_TYPE_ADDITIONAL_TOOLS = "additional_tools";

    /** input 数组元素 type 白名单（省略 type 时按 message 处理） */
    public static final Set<String> INPUT_TYPES = Set.of(
            INPUT_TYPE_MESSAGE, INPUT_TYPE_REASONING, INPUT_TYPE_FUNCTION_CALL, INPUT_TYPE_FUNCTION_CALL_OUTPUT,
            INPUT_TYPE_CUSTOM_TOOL_CALL, INPUT_TYPE_CUSTOM_TOOL_CALL_OUTPUT, INPUT_TYPE_WEB_SEARCH_CALL,
            INPUT_TYPE_ADDITIONAL_TOOLS);

    /** 工具类型：函数工具 */
    public static final String TOOL_TYPE_FUNCTION = "function";

    /** 工具类型：自定义工具（仅 apply_patch） */
    public static final String TOOL_TYPE_CUSTOM = "custom";

    /** 工具类型：命名空间工具 */
    public static final String TOOL_TYPE_NAMESPACE = "namespace";

    /** 工具类型：服务端联网搜索 */
    public static final String TOOL_TYPE_WEB_SEARCH = "web_search";

    /** tools[].type 白名单 */
    public static final Set<String> TOOL_TYPES = Set.of(
            TOOL_TYPE_FUNCTION, TOOL_TYPE_CUSTOM, TOOL_TYPE_NAMESPACE, TOOL_TYPE_WEB_SEARCH);

    /** include：返回搜索命中的网页来源 */
    public static final String INCLUDE_WEB_SEARCH_ACTION_SOURCES = "web_search_call.action.sources";

    /** include：返回图片搜索结果 */
    public static final String INCLUDE_WEB_SEARCH_RESULTS = "web_search_call.results";

    /** include 白名单 */
    public static final Set<String> INCLUDES = Set.of(INCLUDE_WEB_SEARCH_ACTION_SOURCES, INCLUDE_WEB_SEARCH_RESULTS);

    /** 缓存写入模式：自动将请求前缀写入缓存（唯一支持值） */
    public static final String PROMPT_CACHE_MODE_IMPLICIT = "implicit";

    /** 缓存有效期 5 分钟（默认） */
    public static final String PROMPT_CACHE_TTL_5M = "5m";

    /** 缓存有效期 1 小时 */
    public static final String PROMPT_CACHE_TTL_1H = "1h";

    /** prompt_cache_options.ttl 白名单 */
    public static final Set<String> PROMPT_CACHE_TTLS = Set.of(PROMPT_CACHE_TTL_5M, PROMPT_CACHE_TTL_1H);

    /** 结构化输出格式：JSON Schema */
    public static final String TEXT_FORMAT_JSON_SCHEMA = "json_schema";

    /** text.format.type 白名单 */
    public static final Set<String> TEXT_FORMATS = Set.of(TEXT_FORMAT_JSON_SCHEMA);

    /** 消息角色白名单：user / assistant / developer（developer 按系统指令处理） */
    public static final Set<String> MESSAGE_ROLES = Set.of("user", "assistant", "developer");

    /** 模型 ID，必填 */
    private String model = DEFAULT_MODEL;

    /**
     * 本次请求的输入。必填。
     * <p>
     * 传 {@link String} 等价于一条 user 消息；传 {@code List<Map<String, Object>>} 时按顺序给出带类型的 item。
     * </p>
     */
    private Object input;

    /** 顶层系统指令，作为最靠前的指令生效 */
    private String instructions;

    /** 是否 SSE 流式返回，默认 false */
    private Boolean stream = Boolean.FALSE;

    /** 本次响应最多生成的 Token 数量，默认 131072，最大 1048576 */
    @JsonProperty("max_output_tokens")
    private Integer maxOutputTokens;

    /** 推理相关配置 */
    private Reasoning reasoning;

    /** 输出文本配置（JSON Schema 结构化输出） */
    private TextFormat text;

    /** 模型可调用的工具列表：function / custom / namespace / web_search */
    private List<Map<String, Object>> tools;

    /** 工具调用行为，当前仅支持 auto */
    @JsonProperty("tool_choice")
    private String toolChoice;

    /** 要额外返回的字段，仅在使用 web_search 工具时有效 */
    private List<String> include;

    /** 上下文缓存标识，同一会话使用相同取值可提升缓存命中率 */
    @JsonProperty("prompt_cache_key")
    private String promptCacheKey;

    /** 上下文缓存写入选项 */
    @JsonProperty("prompt_cache_options")
    private PromptCacheOptions promptCacheOptions;

    /** 用于检测可能违反使用政策的用户的稳定标识符 */
    @JsonProperty("safety_identifier")
    private String safetyIdentifier;

    /**
     * 便捷方法：设置纯文本输入（等价于一条用户消息）
     */
    public MoonshotResponseCreateRequest setInputText(String text) {
        this.input = text;
        return this;
    }

    /**
     * 便捷方法：设置输入项列表
     */
    public MoonshotResponseCreateRequest setInputItems(List<Map<String, Object>> items) {
        this.input = items;
        return this;
    }

    /**
     * 构造一条用户文本消息输入项
     */
    public static Map<String, Object> userMessage(String text) {
        return message("user", List.of(inputText(text)));
    }

    /**
     * 构造一条带内容块列表的消息输入项；role 取 user / assistant / developer
     */
    public static Map<String, Object> message(String role, List<Map<String, Object>> contentParts) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_MESSAGE);
        item.put("role", role);
        item.put("content", contentParts);
        return item;
    }

    /**
     * 构造一条 content 为纯字符串的消息输入项（assistant 历史回放常用）
     */
    public static Map<String, Object> textMessage(String role, String text) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_MESSAGE);
        item.put("role", role);
        item.put("content", text);
        return item;
    }

    /**
     * 构造一条 input_text 内容块
     */
    public static Map<String, Object> inputText(String text) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "input_text");
        part.put("text", text);
        return part;
    }

    /**
     * 构造一条 input_image 内容块（仅支持 data URL，不支持公网 http(s) URL）
     */
    public static Map<String, Object> inputImage(String dataUrl) {
        return inputImage(dataUrl, null);
    }

    /**
     * 构造一条带 detail 级别的 input_image 内容块；detail 取 auto / low / high / original
     */
    public static Map<String, Object> inputImage(String dataUrl, String detail) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "input_image");
        part.put("image_url", dataUrl);
        if (detail != null) {
            part.put("detail", detail);
        }
        return part;
    }

    /**
     * 构造一条 output_text 内容块（回放 assistant 历史文本时使用）
     */
    public static Map<String, Object> outputText(String text) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "output_text");
        part.put("text", text);
        return part;
    }

    /**
     * 构造一条函数调用（回放）输入项
     */
    public static Map<String, Object> functionCall(String callId, String name, String arguments) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_FUNCTION_CALL);
        item.put("call_id", callId);
        item.put("name", name);
        item.put("arguments", arguments);
        return item;
    }

    /**
     * 构造一条函数调用结果输入项
     */
    public static Map<String, Object> functionCallOutput(String callId, String output) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_FUNCTION_CALL_OUTPUT);
        item.put("call_id", callId);
        item.put("output", output);
        return item;
    }

    /**
     * 构造一条自定义工具调用（回放）输入项
     */
    public static Map<String, Object> customToolCall(String callId, String name, String input) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_CUSTOM_TOOL_CALL);
        item.put("call_id", callId);
        item.put("name", name);
        item.put("input", input);
        return item;
    }

    /**
     * 构造一条自定义工具调用结果输入项
     */
    public static Map<String, Object> customToolCallOutput(String callId, String output) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_CUSTOM_TOOL_CALL_OUTPUT);
        item.put("call_id", callId);
        item.put("output", output);
        return item;
    }

    /**
     * 构造一个 function 工具定义
     */
    public static Map<String, Object> functionTool(String name, String description, Map<String, Object> parameters) {
        return functionTool(name, description, parameters, null);
    }

    /**
     * 构造一个带 strict 开关的 function 工具定义
     */
    public static Map<String, Object> functionTool(String name, String description, Map<String, Object> parameters,
            Boolean strict) {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", TOOL_TYPE_FUNCTION);
        tool.put("name", name);
        if (description != null) {
            tool.put("description", description);
        }
        if (parameters != null) {
            tool.put("parameters", parameters);
        }
        if (strict != null) {
            tool.put("strict", strict);
        }
        return tool;
    }

    /**
     * 构造一个 apply_patch 自定义工具定义（需提供 Lark 语法定义）
     */
    public static Map<String, Object> customTool(String description, String larkDefinition) {
        Map<String, Object> format = new LinkedHashMap<>();
        format.put("type", "grammar");
        format.put("syntax", "lark");
        format.put("definition", larkDefinition);
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", TOOL_TYPE_CUSTOM);
        tool.put("name", "apply_patch");
        if (description != null) {
            tool.put("description", description);
        }
        tool.put("format", format);
        return tool;
    }

    /**
     * 构造一个命名空间工具，把一组函数 / 自定义工具收纳到同一命名空间下
     */
    public static Map<String, Object> namespaceTool(String name, String description, List<Map<String, Object>> tools) {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", TOOL_TYPE_NAMESPACE);
        tool.put("name", name);
        tool.put("description", description);
        tool.put("tools", tools);
        return tool;
    }

    /**
     * 构造一个 web_search 内置工具定义（由服务端执行，每个请求最多一个）
     */
    public static Map<String, Object> webSearchTool() {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", TOOL_TYPE_WEB_SEARCH);
        return tool;
    }

    /**
     * 构造一个带域名白名单的 web_search 内置工具定义
     */
    public static Map<String, Object> webSearchTool(List<String> allowedDomains) {
        Map<String, Object> tool = webSearchTool();
        if (allowedDomains != null && !allowedDomains.isEmpty()) {
            Map<String, Object> filters = new LinkedHashMap<>();
            filters.put("allowed_domains", allowedDomains);
            tool.put("filters", filters);
        }
        return tool;
    }

    /**
     * 构造 reasoning 配置
     */
    public static Reasoning reasoning(String effort) {
        Reasoning reasoning = new Reasoning();
        reasoning.setEffort(effort);
        return reasoning;
    }

    /**
     * 构造 text.format JSON Schema 配置
     */
    public static TextFormat textFormat(String name, Map<String, Object> schema, Boolean strict) {
        TextFormat text = new TextFormat();
        TextFormat.Format format = new TextFormat.Format();
        format.setType(TEXT_FORMAT_JSON_SCHEMA);
        format.setName(name);
        format.setSchema(schema);
        format.setStrict(strict);
        text.setFormat(format);
        return text;
    }

    /**
     * 构造上下文缓存写入选项
     */
    public static PromptCacheOptions promptCacheOptions(String ttl) {
        PromptCacheOptions options = new PromptCacheOptions();
        options.setMode(PROMPT_CACHE_MODE_IMPLICIT);
        options.setTtl(ttl);
        return options;
    }

    /**
     * 创建一个空的可变输入项列表（便于逐步 add）
     */
    public static List<Map<String, Object>> newInputItems() {
        return new ArrayList<>();
    }

    /**
     * 推理配置：限制推理的工作量
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Reasoning {

        /** low / high / max，默认 max */
        private String effort;
    }

    /**
     * 输出文本配置
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TextFormat {

        private Format format;

        /**
         * JSON Schema 结构化输出格式
         */
        @Data
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public static class Format {

            /** 固定为 json_schema */
            private String type;

            /** Schema 名称，缺省为 output */
            private String name;

            /** 描述输出结构的 JSON Schema */
            private Map<String, Object> schema;

            /** 是否严格按 Schema 约束输出 */
            private Boolean strict;
        }
    }

    /**
     * 上下文缓存写入选项
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class PromptCacheOptions {

        /** 固定为 implicit */
        private String mode = PROMPT_CACHE_MODE_IMPLICIT;

        /** 5m（默认）/ 1h，两档缓存相互独立 */
        private String ttl = PROMPT_CACHE_TTL_5M;
    }
}
