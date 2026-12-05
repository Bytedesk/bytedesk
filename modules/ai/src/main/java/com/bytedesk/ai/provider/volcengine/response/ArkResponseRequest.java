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
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 火山引擎方舟 Responses API 请求参数
 *
 * <p>与 Chat API 的差异（见迁移文档）：{@code messages} → {@code input}，
 * {@code max_completion_tokens} → {@code max_output_tokens}，
 * {@code response_format} → {@code text.format}，多轮对话通过 {@code previous_response_id} 引入上下文。</p>
 *
 * <ul>
 * <li>迁移：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-migration</li>
 * <li>文本生成 / 上下文管理：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-text-generation</li>
 * <li>深度思考：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-deep-thinking</li>
 * <li>工具调用：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-tool-calling</li>
 * <li>结构化输出：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-structured-output</li>
 * <li>上下文编辑：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-context-editing</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark Responses API request")
public class ArkResponseRequest {

    /** 默认文本生成模型（250615 及之后版本默认支持 Responses API） */
    public static final String DEFAULT_MODEL = "doubao-seed-2-1-pro-260915";

    /** thinking.type 取值 */
    public static final String THINKING_ENABLED = "enabled";
    public static final String THINKING_DISABLED = "disabled";
    public static final String THINKING_AUTO = "auto";

    /** reasoning.effort 取值 */
    public static final String EFFORT_NONE = "none";
    public static final String EFFORT_MINIMAL = "minimal";
    public static final String EFFORT_LOW = "low";
    public static final String EFFORT_MEDIUM = "medium";
    public static final String EFFORT_HIGH = "high";
    public static final String EFFORT_XHIGH = "xhigh";
    public static final String EFFORT_MAX = "max";

    /** text.format.type 取值 */
    public static final String FORMAT_TEXT = "text";
    public static final String FORMAT_JSON_OBJECT = "json_object";
    public static final String FORMAT_JSON_SCHEMA = "json_schema";

    /** context_management.edits[].type 取值 */
    public static final String EDIT_CLEAR_THINKING = "clear_thinking";
    public static final String EDIT_CLEAR_TOOL_USES = "clear_tool_uses";

    /** 模型编码或接入点 ID（ep-xxx），默认 {@link #DEFAULT_MODEL} */
    @Builder.Default
    private String model = DEFAULT_MODEL;

    /**
     * 输入，两种形式：
     * <ul>
     * <li>纯字符串：{@code "input": "hello"}；</li>
     * <li>数组：消息（{@code {"role":"user","content":"..."}} 或 content 数组含 input_text / input_image / ...）、
     *     工具结果（{@code {"type":"function_call_output","call_id":"...","output":"..."}}）。</li>
     * </ul>
     * 二者互斥；都为空时视为无输入。
     */
    private String input;

    /** 结构化输入项列表（与 {@link #input} 互斥） */
    @JsonProperty("input_items")
    private List<InputItem> inputItems;

    /** 系统指令（对应 Responses API {@code instructions}），可选 */
    private String instructions;

    /** 上一轮 Response id，用于多轮对话 / 工具调用结果回传（推荐，自动回传思考内容） */
    @JsonProperty("previous_response_id")
    private String previousResponseId;

    /** 是否持久化存储（默认 true，配合 previous_response_id 使用） */
    private Boolean store;

    /** 最大输出 token 数（对应 Chat API 的 max_completion_tokens） */
    @JsonProperty("max_output_tokens")
    private Long maxOutputTokens;

    /** 采样温度，可选 */
    private Double temperature;

    /** Top-P，可选 */
    @JsonProperty("top_p")
    private Double topP;

    /** 深度思考开关：{@code enabled} / {@code disabled} / {@code auto} */
    private Thinking thinking;

    /** 思考长度调节：{@code reasoning.effort}，取值 none/minimal/low/medium/high/xhigh/max。
     * thinking.type=disabled 时仅支持 minimal。 */
    private Reasoning reasoning;

    /** 结构化输出配置（对应 Chat API 的 response_format） */
    private TextFormatWrapper text;

    /** 工具列表（自定义函数 Function Calling） */
    private List<FunctionToolDef> tools;

    /**
     * 预构建的 SDK 工具列表（内置工具 web_search / image_process / knowledge_search / mcp / doubao_app 等，
     * 由 tool 子包构建）。仅供进程内传递，不参与 JSON 序列化；非空时优先于 {@link #tools}。
     */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private transient List<com.volcengine.ark.runtime.models.responses.Tool> sdkTools;

    /** 工具选择：{@code auto} / {@code none} / {@code required} 或 {@code {"type":"function","name":"..."}} */
    @JsonProperty("tool_choice")
    private Object toolChoice;

    /** 一次完整响应中最多执行的工具调用轮次，取值 1~10，默认 3 */
    @JsonProperty("max_tool_calls")
    private Long maxToolCalls;

    /** 上下文编辑策略（beta）：clear_thinking / clear_tool_uses */
    @JsonProperty("context_management")
    private ContextManagement contextManagement;

    /** 是否流式输出，默认 false */
    private Boolean stream;

    // =====================================================================================
    // 嵌套类型
    // =====================================================================================

    /**
     * 输入项：消息 或 function_call_output（工具结果回传）。
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class InputItem {

        /** 消息角色：system / user / assistant / developer（消息时必填） */
        private String role;

        /**
         * 消息内容：纯字符串，或 content 数组（input_text / input_image / input_video / input_file / input_audio）。
         * 反序列化时可能是 String 或 List，故用 Object。
         */
        private Object content;

        /** 项类型：消息可省略；工具结果为 {@code function_call_output} */
        private String type;

        /** 工具调用 id（function_call_output 时必填，来自上一轮 function_call.call_id） */
        @JsonProperty("call_id")
        private String callId;

        /** 工具执行结果（function_call_output 时必填，通常为 JSON 字符串；
         * mcp_approval_response 时为 approve 布尔值） */
        private Object output;

        /** mcp_approval_response 时的拒绝 / 同意原因（可选） */
        private String reason;

        /** 构造纯文本消息 */
        public static InputItem ofMessage(String role, String content) {
            return InputItem.builder().role(role).content(content).build();
        }

        /** 构造 user 纯文本消息 */
        public static InputItem ofUser(String content) {
            return ofMessage("user", content);
        }

        /** 构造 system 纯文本消息 */
        public static InputItem ofSystem(String content) {
            return ofMessage("system", content);
        }

        /** 构造工具结果回传项 */
        public static InputItem ofFunctionCallOutput(String callId, String output) {
            return InputItem.builder().type("function_call_output").callId(callId).output(output).build();
        }

        /** 构造 MCP 审批回传项（第二轮） */
        public static InputItem ofMcpApprovalResponse(String approvalRequestId, boolean approve, String reason) {
            return InputItem.builder().type("mcp_approval_response").callId(approvalRequestId)
                    .output(approve).reason(reason).build();
        }
    }

    /**
     * 消息 content 数组中的单项（多模态时使用）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ContentPart {

        /** input_text / input_image / input_video / input_file / input_audio */
        private String type;

        /** input_text 文本 */
        private String text;

        /** input_image 图片 URL / data URL */
        @JsonProperty("image_url")
        private String imageUrl;

        /** input_video 视频 URL / data URL */
        @JsonProperty("video_url")
        private String videoUrl;

        /** input_video 抽帧频率 */
        private Double fps;

        /** input_file 文件 URL / data URL（公网 URL 用 file_url，data URL 用 file_data） */
        @JsonProperty("file_url")
        private String fileUrl;

        @JsonProperty("file_data")
        private String fileData;

        /** input_file 文件名（data URL 时必填） */
        private String filename;

        /** input_audio 音频 URL / data URL */
        @JsonProperty("audio_url")
        private String audioUrl;

        /** 任意 input_* 类型可用的 Files API file_id */
        @JsonProperty("file_id")
        private String fileId;

        /** input_image detail */
        private String detail;

        public static ContentPart ofText(String text) {
            return ContentPart.builder().type("input_text").text(text).build();
        }

        public static ContentPart ofImage(String url) {
            return ContentPart.builder().type("input_image").imageUrl(url).build();
        }
    }

    /**
     * 深度思考开关
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Thinking {

        /** enabled / disabled / auto */
        private String type;

        public static Thinking enabled() {
            return new Thinking(THINKING_ENABLED);
        }

        public static Thinking disabled() {
            return new Thinking(THINKING_DISABLED);
        }
    }

    /**
     * 思考长度调节
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Reasoning {

        /** none / minimal / low / medium / high / xhigh / max */
        private String effort;
    }

    /**
     * 结构化输出：{@code text.format}
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TextFormatWrapper {

        /** text.format */
        private TextFormat format;

        /** json_object 模式 */
        public static TextFormatWrapper jsonObject() {
            return new TextFormatWrapper(TextFormat.builder().type(FORMAT_JSON_OBJECT).build());
        }

        /** json_schema 模式（推荐） */
        public static TextFormatWrapper jsonSchema(String name, Map<String, Object> schema, Boolean strict) {
            return new TextFormatWrapper(TextFormat.builder().type(FORMAT_JSON_SCHEMA)
                    .name(name).schema(schema).strict(strict).build());
        }
    }

    /**
     * text.format
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TextFormat {

        /** text / json_object / json_schema */
        private String type;

        /** schema 名称（json_schema 时必填） */
        private String name;

        /** JSON Schema 定义 */
        private Map<String, Object> schema;

        /** 严格模式（json_schema 时可设 true） */
        private Boolean strict;
    }

    /**
     * 自定义函数工具定义
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FunctionToolDef {

        /** 固定 function */
        @Builder.Default
        private String type = "function";

        /** 函数名 */
        private String name;

        /** 函数描述 */
        private String description;

        /** 参数 JSON Schema（type=object） */
        private Map<String, Object> parameters;

        public static FunctionToolDef of(String name, String description, Map<String, Object> parameters) {
            FunctionToolDef def = new FunctionToolDef();
            def.setName(name);
            def.setDescription(description);
            def.setParameters(parameters);
            return def;
        }
    }

    /**
     * 上下文编辑配置：{@code context_management.edits[]}
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ContextManagement {

        /** 编辑策略列表；组合使用时 clear_thinking 必须排在 clear_tool_uses 之前 */
        private List<ContextEdit> edits;
    }

    /**
     * 单条上下文编辑策略
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ContextEdit {

        /** clear_thinking / clear_tool_uses */
        private String type;

        /** clear_thinking：{@code {"type":"thinking_turns","value":N}} 或字符串 {@code "all"} */
        private Object keep;

        /** clear_tool_uses：触发阈值 {@code {"type":"tool_uses","value":N}} */
        private Object trigger;

        /** clear_tool_uses：不会被清除的工具名称列表 */
        @JsonProperty("exclude_tools")
        private List<String> excludeTools;

        /** clear_tool_uses：是否清除工具调用参数，默认 false */
        @JsonProperty("clear_tool_inputs")
        private Boolean clearToolInputs;

        /** 保留最近 N 个轮次的思维链内容（N 必须 &gt; 0） */
        public static ContextEdit clearThinking(int thinkingTurns) {
            return ContextEdit.builder().type(EDIT_CLEAR_THINKING)
                    .keep(Map.of("type", "thinking_turns", "value", thinkingTurns)).build();
        }

        /** 保留所有思维链内容 */
        public static ContextEdit clearThinkingAll() {
            return ContextEdit.builder().type(EDIT_CLEAR_THINKING).keep("all").build();
        }

        /** 工具调用内容超过 toolUses 轮时清除旧的（保留最近 3 轮） */
        public static ContextEdit clearToolUses(int toolUses) {
            return ContextEdit.builder().type(EDIT_CLEAR_TOOL_USES)
                    .trigger(Map.of("type", "tool_uses", "value", toolUses)).build();
        }
    }
}
