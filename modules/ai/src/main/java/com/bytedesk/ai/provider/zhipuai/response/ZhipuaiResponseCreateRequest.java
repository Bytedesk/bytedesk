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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 创建 Response 请求参数
 * https://docs.bigmodel.cn/api-reference/response/创建-response
 *
 * <pre>
 * POST https://open.bigmodel.cn/api/v1/responses
 * </pre>
 *
 * <p>
 * 注意：Response API 的 base-url 为 {@code https://open.bigmodel.cn/api/v1}，
 * 与对话补全 / 工具 API 使用的 {@code https://open.bigmodel.cn/api/paas/v4} 不同。
 * </p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ZhipuaiResponseCreateRequest {

    /** 默认模型（GLM-5.3） */
    public static final String DEFAULT_MODEL = "glm-5.3";

    /** 默认最大输出 tokens（含回答与思维链） */
    public static final int DEFAULT_MAX_OUTPUT_TOKENS = 65536;

    /** 最大输出 tokens 上限 */
    public static final int MAX_OUTPUT_TOKENS_LIMIT = 131072;

    /** 采样温度下限 */
    public static final double TEMPERATURE_MIN = 0.0;

    /** 采样温度上限 */
    public static final double TEMPERATURE_MAX = 1.0;

    /** 核采样下限 */
    public static final double TOP_P_MIN = 0.01;

    /** 核采样上限 */
    public static final double TOP_P_MAX = 1.0;

    /** 工具选择：不调用任何工具 */
    public static final String TOOL_CHOICE_NONE = "none";

    /** 工具选择：由模型判断是否调用 */
    public static final String TOOL_CHOICE_AUTO = "auto";

    /** tool_choice 白名单 */
    public static final Set<String> TOOL_CHOICES = Set.of(TOOL_CHOICE_NONE, TOOL_CHOICE_AUTO);

    /** 放弃思考 */
    public static final String REASONING_EFFORT_NONE = "none";

    /** 最低思考强度 */
    public static final String REASONING_EFFORT_MINIMAL = "minimal";

    public static final String REASONING_EFFORT_LOW = "low";

    public static final String REASONING_EFFORT_MEDIUM = "medium";

    public static final String REASONING_EFFORT_HIGH = "high";

    public static final String REASONING_EFFORT_XHIGH = "xhigh";

    /** 默认：最大思考强度 */
    public static final String REASONING_EFFORT_MAX = "max";

    /** reasoning.effort 白名单 */
    public static final Set<String> REASONING_EFFORTS = Set.of(
            REASONING_EFFORT_NONE, REASONING_EFFORT_MINIMAL, REASONING_EFFORT_LOW, REASONING_EFFORT_MEDIUM,
            REASONING_EFFORT_HIGH, REASONING_EFFORT_XHIGH, REASONING_EFFORT_MAX);

    /** 自然语言文本输出 */
    public static final String TEXT_FORMAT_TEXT = "text";

    /** 结构化 JSON 对象输出 */
    public static final String TEXT_FORMAT_JSON_OBJECT = "json_object";

    /** text.format.type 白名单 */
    public static final Set<String> TEXT_FORMATS = Set.of(TEXT_FORMAT_TEXT, TEXT_FORMAT_JSON_OBJECT);

    /** 输入项类型：消息（user / system / assistant / developer） */
    public static final String INPUT_TYPE_MESSAGE = "message";

    /** 输入项类型：工具命中（函数调用） */
    public static final String INPUT_TYPE_FUNCTION_CALL = "function_call";

    /** 输入项类型：工具返回（函数调用结果） */
    public static final String INPUT_TYPE_FUNCTION_CALL_OUTPUT = "function_call_output";

    /** 输入项类型：思维链输入 */
    public static final String INPUT_TYPE_REASONING = "reasoning";

    /** input 数组元素 type 白名单 */
    public static final Set<String> INPUT_TYPES = Set.of(
            INPUT_TYPE_MESSAGE, INPUT_TYPE_FUNCTION_CALL, INPUT_TYPE_FUNCTION_CALL_OUTPUT, INPUT_TYPE_REASONING);

    /** 工具类型：函数工具 */
    public static final String TOOL_TYPE_FUNCTION = "function";

    /** 工具类型：命名空间工具 */
    public static final String TOOL_TYPE_NAMESPACE = "namespace";

    /** 工具类型：自定义工具 */
    public static final String TOOL_TYPE_CUSTOM = "custom";

    /** 工具类型：服务端联网搜索 */
    public static final String TOOL_TYPE_WEB_SEARCH = "web_search";

    /** tools[].type 白名单 */
    public static final Set<String> TOOL_TYPES = Set.of(
            TOOL_TYPE_FUNCTION, TOOL_TYPE_NAMESPACE, TOOL_TYPE_CUSTOM, TOOL_TYPE_WEB_SEARCH);

    /** 模型编码，必填，例如 glm-5.3 */
    private String model = DEFAULT_MODEL;

    /**
     * 用户文本，或输入项数组（message / function_call / function_call_output / reasoning）。必填。
     * <p>
     * 为兼容两种形态，此处声明为 {@code Object}：传 {@link String} 时序列化为 JSON 字符串，
     * 传 {@code List<Map<String, Object>>} 时序列化为输入项数组。
     */
    private Object input;

    /** 系统指令 */
    private String instructions;

    /** 是否 SSE 流式返回，默认 false；流式结束不发送 data: [DONE] */
    private Boolean stream = Boolean.FALSE;

    /** 采样温度 [0.0, 1.0]，限两位小数；不要与 top_p 同时调节 */
    private Double temperature;

    /** 核采样 [0.01, 1.0]，限两位小数；不要与 temperature 同时调节 */
    @JsonProperty("top_p")
    private Double topP;

    /** 模型输出最大 tokens（含回答与思维链），范围 1~131072，默认 65536 */
    @JsonProperty("max_output_tokens")
    private Integer maxOutputTokens;

    /** 遇到其中任一字符串时停止生成 */
    private List<String> stop;

    /** 可调用工具：function / namespace / custom / web_search */
    private List<Map<String, Object>> tools;

    /** none 不调用任何工具；auto 由模型判断 */
    @JsonProperty("tool_choice")
    private String toolChoice;

    /** 深度思考配置 */
    private Reasoning reasoning;

    /** 模型文本输出格式 */
    private TextFormat text;

    /** 用于集群路由，以提高缓存命中率 */
    @JsonProperty("prompt_cache_key")
    private String promptCacheKey;

    /** 上一轮 id，用于多轮；须 store=true，有效期 7 天 */
    @JsonProperty("previous_response_id")
    private String previousResponseId;

    /** 是否保存本次响应，默认 false；为 true 时可用于查询、删除和多轮 */
    private Boolean store = Boolean.FALSE;

    /**
     * 便捷方法：设置纯文本输入（等价于一条用户消息）
     */
    public ZhipuaiResponseCreateRequest setInputText(String text) {
        this.input = text;
        return this;
    }

    /**
     * 便捷方法：设置输入项列表
     */
    public ZhipuaiResponseCreateRequest setInputItems(List<Map<String, Object>> items) {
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
     * 构造一条带内容块列表的消息输入项；role 取 user / system / assistant / developer
     */
    public static Map<String, Object> message(String role, List<Map<String, Object>> contentParts) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_MESSAGE);
        item.put("role", role);
        item.put("content", contentParts);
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
     * 构造一条 input_image 内容块（图片 URL 或 base64）
     */
    public static Map<String, Object> inputImage(String imageUrl) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "input_image");
        part.put("image_url", imageUrl);
        return part;
    }

    /**
     * 构造一条 input_file 内容块（file_data 为 base64，file_url 为文件 URL，二选一）
     */
    public static Map<String, Object> inputFile(String fileData, String fileUrl) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "input_file");
        if (fileData != null) {
            part.put("file_data", fileData);
        }
        if (fileUrl != null) {
            part.put("file_url", fileUrl);
        }
        return part;
    }

    /**
     * 构造一条函数调用（工具命中）输入项
     */
    public static Map<String, Object> functionCall(String name, String callId, String arguments) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_FUNCTION_CALL);
        item.put("name", name);
        item.put("call_id", callId);
        item.put("arguments", arguments);
        return item;
    }

    /**
     * 构造一条函数调用结果（工具返回）输入项
     */
    public static Map<String, Object> functionCallOutput(String callId, String output) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", INPUT_TYPE_FUNCTION_CALL_OUTPUT);
        item.put("call_id", callId);
        item.put("output", output);
        return item;
    }

    /**
     * 构造一个 function 工具定义
     */
    public static Map<String, Object> functionTool(String name, String description, Map<String, Object> parameters) {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", TOOL_TYPE_FUNCTION);
        tool.put("name", name);
        if (description != null) {
            tool.put("description", description);
        }
        if (parameters != null) {
            tool.put("parameters", parameters);
        }
        return tool;
    }

    /**
     * 构造一个 web_search 内置工具定义（由服务端执行）
     */
    public static Map<String, Object> webSearchTool() {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", TOOL_TYPE_WEB_SEARCH);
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
     * 构造 text.format 配置
     */
    public static TextFormat textFormat(String type) {
        TextFormat text = new TextFormat();
        TextFormat.Format format = new TextFormat.Format();
        format.setType(type);
        text.setFormat(format);
        return text;
    }

    /**
     * 创建一个空的可变输入项列表（便于逐步 add）
     */
    public static List<Map<String, Object>> newInputItems() {
        return new ArrayList<>();
    }

    /**
     * 深度思考配置：限制深度思考的工作量
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Reasoning {

        /** 默认 max。none / minimal 放弃思考；low / medium 映射为 high；xhigh 映射为 max */
        private String effort;
    }

    /**
     * 模型文本输出格式
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TextFormat {

        /** text 为自然语言，json_object 为 JSON 对象 */
        private Format format;

        /**
         * 输出格式类型
         */
        @Data
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public static class Format {

            private String type;
        }
    }
}
