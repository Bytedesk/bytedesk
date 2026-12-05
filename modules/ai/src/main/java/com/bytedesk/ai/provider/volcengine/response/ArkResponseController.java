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
import java.util.concurrent.ExecutorService;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.ContextEdit;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.FunctionToolDef;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.Reasoning;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.Thinking;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;
import com.volcengine.ark.runtime.exception.ArkHttpException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 Responses API 接口
 *
 * <p>覆盖：文本生成、多轮上下文、深度思考、工具调用、结构化输出、上下文编辑、流式输出、响应查询 / 删除。</p>
 *
 * <ul>
 * <li>迁移：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-migration</li>
 * <li>文本生成：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-text-generation</li>
 * <li>深度思考：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-deep-thinking</li>
 * <li>工具调用：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-tool-calling</li>
 * <li>结构化输出：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-structured-output</li>
 * <li>上下文编辑：https://console.volcengine.com/ark/region:cn-beijing/docs/responses-api-context-editing</li>
 * </ul>
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/volcengine/responses")
@RequiredArgsConstructor
public class ArkResponseController {

    /** SSE 流式输出默认超时：深度思考开启时包间延迟较高，给足 3 分钟 */
    private static final long SSE_TIMEOUT_MILLIS = 180_000L;

    private final ArkResponseService responseService;

    private final BytedeskProperties bytedeskProperties;

    private final ObjectMapper objectMapper;

    @Qualifier("virtualAsyncExecutor")
    private final ExecutorService executorService;

    // =====================================================================================
    // 同步：统一入口 + 文本生成
    // =====================================================================================

    /**
     * Responses API 完整参数调用（支持 thinking / reasoning / text.format / tools / context_management 等）
     * POST http://127.0.0.1:9003/volcengine/responses
     *
     * <pre>
     * {"model":"doubao-seed-2-1-pro-260915","input":"推理模型与非推理模型区别。","thinking":{"type":"enabled"}}
     * </pre>
     */
    @Operation(summary = "Volcengine Responses API",
            description = "Create a model response via the Volcengine Ark Responses API (text / thinking / tools / structured output / context editing)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses api")
    @PostMapping
    public ResponseEntity<JsonResult<ArkResponseResult>> create(@RequestBody ArkResponseRequest request) {
        return handle("volcengine responses create", () -> responseService.create(request));
    }

    /**
     * 文本生成（便捷接口）
     * POST http://127.0.0.1:9003/volcengine/responses/text
     *
     * <pre>
     * {"input":"Hi，讲个笑话。","previousResponseId":"resp_xxx"}
     * </pre>
     */
    @Operation(summary = "Volcengine Responses Text", description = "Text generation via the Responses API; supports multi-turn with previousResponseId")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses text")
    @PostMapping("/text")
    public ResponseEntity<JsonResult<ArkResponseResult>> text(@RequestBody TextRequest request) {
        return handle("volcengine responses text", () -> responseService.create(ArkResponseRequest.builder()
                .model(request.getModel())
                .input(request.getInput())
                .instructions(request.getInstructions())
                .previousResponseId(request.getPreviousResponseId())
                .maxOutputTokens(request.getMaxOutputTokens())
                .temperature(request.getTemperature())
                .topP(request.getTopP())
                .build()));
    }

    // =====================================================================================
    // 深度思考
    // =====================================================================================

    /**
     * 深度思考（thinking / reasoning.effort）
     * POST http://127.0.0.1:9003/volcengine/responses/thinking
     *
     * <pre>
     * {"input":"推理模型与非推理模型区别。","thinking":{"type":"enabled"},"reasoning":{"effort":"high"}}
     * </pre>
     */
    @Operation(summary = "Volcengine Responses Deep Thinking",
            description = "Deep thinking via thinking.type and reasoning.effort; returns reasoning summary")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses thinking")
    @PostMapping("/thinking")
    public ResponseEntity<JsonResult<ArkResponseResult>> thinking(@RequestBody ThinkingRequest request) {
        return handle("volcengine responses thinking", () -> {
            ArkResponseRequest.ArkResponseRequestBuilder builder = ArkResponseRequest.builder()
                    .input(request.getInput())
                    .previousResponseId(request.getPreviousResponseId())
                    .maxOutputTokens(request.getMaxOutputTokens())
                    .thinking(Thinking.builder().type(request.getThinkingType()).build());
            if (request.getEffort() != null) {
                builder.reasoning(Reasoning.builder().effort(request.getEffort()).build());
            }
            return responseService.create(builder.build());
        });
    }

    // =====================================================================================
    // 工具调用（两轮）
    // =====================================================================================

    /**
     * 工具调用第一轮：触发 function_call
     * POST http://127.0.0.1:9003/volcengine/responses/tools
     *
     * <pre>
     * {"input":"查询北京今天的天气","tools":[{"name":"get_weather","description":"...","parameters":{...}}]}
     * </pre>
     * 返回 {@code functionCalls[].callId / arguments}，由调用方执行工具后，
     * 以 {@code /tools/output} 回传结果。
     */
    @Operation(summary = "Volcengine Responses Tool Calling",
            description = "Function Calling round 1: returns function_calls with call_id / arguments")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses tool calling")
    @PostMapping("/tools")
    public ResponseEntity<JsonResult<ArkResponseResult>> tools(@RequestBody ToolCallRequest request) {
        return handle("volcengine responses tools", () -> responseService.create(ArkResponseRequest.builder()
                .model(request.getModel())
                .input(request.getInput())
                .instructions(request.getInstructions())
                .previousResponseId(request.getPreviousResponseId())
                .store(Boolean.TRUE)
                .tools(request.getTools())
                .toolChoice(request.getToolChoice())
                .build()));
    }

    /**
     * 工具调用第二轮：回传 function_call_output 并生成最终回答
     * POST http://127.0.0.1:9003/volcengine/responses/tools/output
     *
     * <pre>
     * {"previousResponseId":"resp_xxx","callId":"call_abc","output":"{\"city\":\"北京\",\"condition\":\"晴\"}"}
     * </pre>
     */
    @Operation(summary = "Volcengine Responses Tool Output",
            description = "Function Calling round 2: submit function_call_output and get the final answer")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses tool output")
    @PostMapping("/tools/output")
    public ResponseEntity<JsonResult<ArkResponseResult>> toolOutput(@RequestBody ToolOutputRequest request) {
        return handle("volcengine responses tool output",
                () -> responseService.submitToolOutput(request.getPreviousResponseId(), request.getCallId(), request.getOutput()));
    }

    // =====================================================================================
    // 结构化输出
    // =====================================================================================

    /**
     * 结构化输出 json_object 模式
     * POST http://127.0.0.1:9003/volcengine/responses/structured/json-object
     *
     * <pre>
     * {"input":"常见的十字花科植物有哪些？json 输出"}
     * </pre>
     */
    @Operation(summary = "Volcengine Responses Structured Output (json_object)",
            description = "Structured output via text.format.type=json_object")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses json_object")
    @PostMapping("/structured/json-object")
    public ResponseEntity<JsonResult<ArkResponseResult>> jsonObject(@RequestBody TextRequest request) {
        return handle("volcengine responses json_object", () -> responseService.create(ArkResponseRequest.builder()
                .model(request.getModel())
                .input(request.getInput())
                .instructions(request.getInstructions())
                .text(ArkResponseRequest.TextFormatWrapper.jsonObject())
                .build()));
    }

    /**
     * 结构化输出 json_schema 模式（推荐）
     * POST http://127.0.0.1:9003/volcengine/responses/structured/json-schema
     *
     * <pre>
     * {"input":"return in json format how can I solve 8x + 7 = -23",
     *  "name":"math_reasoning","strict":true,
     *  "schema":{"type":"object","properties":{"final_answer":{"type":"string"}},"required":["final_answer"]}}
     * </pre>
     */
    @Operation(summary = "Volcengine Responses Structured Output (json_schema)",
            description = "Structured output via text.format.type=json_schema with strict mode")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses json_schema")
    @PostMapping("/structured/json-schema")
    public ResponseEntity<JsonResult<ArkResponseResult>> jsonSchema(@RequestBody JsonSchemaRequest request) {
        return handle("volcengine responses json_schema", () -> responseService.create(ArkResponseRequest.builder()
                .model(request.getModel())
                .input(request.getInput())
                .instructions(request.getInstructions())
                .thinking(request.getThinkingType() != null ? Thinking.builder().type(request.getThinkingType()).build() : null)
                .text(ArkResponseRequest.TextFormatWrapper.jsonSchema(request.getName(), request.getSchema(), request.getStrict()))
                .build()));
    }

    // =====================================================================================
    // 上下文编辑
    // =====================================================================================

    /**
     * 上下文编辑（beta）：clear_thinking / clear_tool_uses
     * POST http://127.0.0.1:9003/volcengine/responses/context-editing
     *
     * <pre>
     * {"input":"推理模型与非推理模型区别。","thinkingType":"enabled","clearThinkingTurns":3}
     * </pre>
     */
    @Operation(summary = "Volcengine Responses Context Editing",
            description = "Context management via context_management.edits (clear_thinking / clear_tool_uses)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses context editing")
    @PostMapping("/context-editing")
    public ResponseEntity<JsonResult<ArkResponseResult>> contextEditing(@RequestBody ContextEditingRequest request) {
        return handle("volcengine responses context editing", () -> {
            java.util.List<ContextEdit> edits = new java.util.ArrayList<>();
            if (request.getClearThinkingTurns() != null) {
                edits.add(ContextEdit.clearThinking(request.getClearThinkingTurns()));
            }
            if (Boolean.TRUE.equals(request.getClearThinkingAll())) {
                edits.add(ContextEdit.clearThinkingAll());
            }
            if (request.getClearToolUses() != null) {
                edits.add(ContextEdit.clearToolUses(request.getClearToolUses()));
            }
            return responseService.create(ArkResponseRequest.builder()
                    .model(request.getModel())
                    .input(request.getInput())
                    .previousResponseId(request.getPreviousResponseId())
                    .thinking(request.getThinkingType() != null ? Thinking.builder().type(request.getThinkingType()).build() : null)
                    .tools(request.getTools())
                    .contextManagement(ArkResponseRequest.ContextManagement.builder().edits(edits).build())
                    .build());
        });
    }

    // =====================================================================================
    // 流式输出（SSE）
    // =====================================================================================

    /**
     * 流式输出（SSE）
     * POST http://127.0.0.1:9003/volcengine/responses/stream
     *
     * <p>SSE 事件：</p>
     * <ul>
     * <li>{@code event: text} data 为输出文本增量；</li>
     * <li>{@code event: reasoning} data 为思考摘要增量；</li>
     * <li>{@code event: function_call_arguments} data 为工具调用参数增量 JSON
     *     （{@code {"item_id","output_index","delta"}}）；</li>
     * <li>{@code event: transcription} data 为语音转写增量 JSON
     *     （{@code {"delta","transcription_index","start_time","end_time"}}）；</li>
     * <li>{@code event: event} data 为所有原始事件摘要 JSON（{@code category / type / sequence_number / raw}，
     *     category 取值 lifecycle / text / reasoning / function_call / transcription / tool / error），
     *     用于透传 response.created / in_progress / incomplete / failed、内置工具及错误事件；</li>
     * <li>{@code event: done} data 为最终完整结果 JSON（含 usage、status、error / incomplete_details）；</li>
     * <li>{@code event: error} data 为错误信息。</li>
     * </ul>
     *
     * <pre>
     * {"input":"推理模型与非推理模型区别。","thinking":{"type":"enabled"},"reasoning":{"effort":"high"}}
     * </pre>
     */
    @Operation(summary = "Volcengine Responses Stream (SSE)",
            description = "Streaming via SSE: events text / reasoning / function_call_arguments / transcription / event / done / error")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine responses stream")
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody ArkResponseRequest request) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            sendAndComplete(emitter, "error", "Volcengine responses service is not available");
            return emitter;
        }
        if (!responseService.isAvailable()) {
            sendAndComplete(emitter, "error", "Volcengine api key is not configured");
            return emitter;
        }
        executorService.execute(() -> {
            try {
                responseService.createStream(request, new ArkResponseService.StreamListener() {
                    @Override
                    public void onText(String delta) {
                        send(emitter, "text", delta);
                    }

                    @Override
                    public void onReasoning(String delta) {
                        send(emitter, "reasoning", delta);
                    }

                    @Override
                    public void onFunctionCallArguments(String itemId, Long outputIndex, String delta) {
                        send(emitter, "function_call_arguments", toJson(Map.of(
                                "item_id", itemId == null ? "" : itemId,
                                "output_index", outputIndex == null ? -1L : outputIndex,
                                "delta", delta == null ? "" : delta)));
                    }

                    @Override
                    public void onTranscription(String delta, Long transcriptionIndex, Long startTime, Long endTime) {
                        send(emitter, "transcription", toJson(Map.of(
                                "delta", delta == null ? "" : delta,
                                "transcription_index", transcriptionIndex == null ? -1L : transcriptionIndex,
                                "start_time", startTime == null ? -1L : startTime,
                                "end_time", endTime == null ? -1L : endTime)));
                    }

                    @Override
                    public void onEvent(ArkResponseStreamEvent event) {
                        send(emitter, "event", toJson(event));
                    }

                    @Override
                    public void onComplete(ArkResponseResult result) {
                        send(emitter, "done", toJson(result));
                        emitter.complete();
                    }
                });
            } catch (IllegalArgumentException e) {
                log.warn("Invalid volcengine responses stream request: {}", e.getMessage());
                sendAndComplete(emitter, "error", e.getMessage());
            } catch (Exception e) {
                log.error("Error in volcengine responses stream", e);
                sendAndComplete(emitter, "error", e.getMessage());
            }
        });
        emitter.onTimeout(() -> {
            log.warn("Volcengine responses SSE connection timed out");
            emitter.complete();
        });
        return emitter;
    }

    // =====================================================================================
    // 响应管理
    // =====================================================================================

    /** 查询 Response：GET /volcengine/responses/{responseId} */
    @Operation(summary = "Retrieve response", description = "Retrieve a stored response by id")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine retrieve response")
    @GetMapping("/{responseId}")
    public ResponseEntity<JsonResult<ArkResponseResult>> retrieve(@PathVariable String responseId) {
        return handle("volcengine retrieve response", () -> responseService.retrieve(responseId));
    }

    /** 删除 Response（窗口截断）：DELETE /volcengine/responses/{responseId} */
    @Operation(summary = "Delete response", description = "Delete a stored response (used for context window truncation)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete response")
    @DeleteMapping("/{responseId}")
    public ResponseEntity<JsonResult<Boolean>> delete(@PathVariable String responseId) {
        return handle("volcengine delete response", () -> responseService.delete(responseId));
    }

    /**
     * 查询 Response 输入项列表（分页）：GET /volcengine/responses/{responseId}/input_items
     *
     * <p>返回创建时传入的 input，以及通过 previous_response_id 关联的历史输入项；
     * 可配合 previous / after 游标翻页。</p>
     *
     * @param responseId Response id
     * @param after      起始游标：返回该 id 之后的输入项
     * @param before     结束游标：返回该 id 之前的输入项
     * @param limit      单页数量 [1, 100]，默认 20
     * @param order      asc / desc，默认 desc
     * @param include    附加返回字段，目前仅支持 message.input_image.image_url
     */
    @Operation(summary = "List response input items",
            description = "Paginated input items of a stored response, including items linked via previous_response_id")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine list response input items")
    @GetMapping("/{responseId}/input_items")
    public ResponseEntity<JsonResult<ArkResponseInputItemsResult>> listInputItems(
            @PathVariable String responseId,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String before,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) List<String> include) {
        return handle("volcengine list response input items",
                () -> responseService.listInputItems(responseId, after, before, limit, order, include));
    }

    // =====================================================================================
    // 请求 DTO（便捷接口）
    // =====================================================================================

    /** 文本生成 / json_object 请求 */
    @lombok.Data
    public static class TextRequest {
        private String model;
        private String input;
        private String instructions;
        @com.fasterxml.jackson.annotation.JsonProperty("previous_response_id")
        private String previousResponseId;
        @com.fasterxml.jackson.annotation.JsonProperty("max_output_tokens")
        private Long maxOutputTokens;
        private Double temperature;
        @com.fasterxml.jackson.annotation.JsonProperty("top_p")
        private Double topP;
    }

    /** 深度思考请求 */
    @lombok.Data
    public static class ThinkingRequest {
        private String model;
        private String input;
        @com.fasterxml.jackson.annotation.JsonProperty("previous_response_id")
        private String previousResponseId;
        @com.fasterxml.jackson.annotation.JsonProperty("max_output_tokens")
        private Long maxOutputTokens;
        /** enabled / disabled / auto */
        @com.fasterxml.jackson.annotation.JsonProperty("thinking_type")
        private String thinkingType;
        /** none / minimal / low / medium / high / xhigh / max */
        private String effort;
    }

    /** 工具调用请求 */
    @lombok.Data
    public static class ToolCallRequest {
        private String model;
        private String input;
        private String instructions;
        @com.fasterxml.jackson.annotation.JsonProperty("previous_response_id")
        private String previousResponseId;
        private java.util.List<FunctionToolDef> tools;
        /** auto / none / required 或 {"type":"function","name":"..."} */
        private Object toolChoice;
    }

    /** 工具结果回传请求 */
    @lombok.Data
    public static class ToolOutputRequest {
        @com.fasterxml.jackson.annotation.JsonProperty("previous_response_id")
        private String previousResponseId;
        private String callId;
        private String output;
    }

    /** json_schema 结构化输出请求 */
    @lombok.Data
    public static class JsonSchemaRequest {
        private String model;
        private String input;
        private String instructions;
        private String name;
        private Boolean strict;
        private Map<String, Object> schema;
        /** 可选：结构化输出建议关闭思考 */
        @com.fasterxml.jackson.annotation.JsonProperty("thinking_type")
        private String thinkingType;
    }

    /** 上下文编辑请求 */
    @lombok.Data
    public static class ContextEditingRequest {
        private String model;
        private String input;
        @com.fasterxml.jackson.annotation.JsonProperty("previous_response_id")
        private String previousResponseId;
        @com.fasterxml.jackson.annotation.JsonProperty("thinking_type")
        private String thinkingType;
        @com.fasterxml.jackson.annotation.JsonProperty("clear_thinking_turns")
        private Integer clearThinkingTurns;
        @com.fasterxml.jackson.annotation.JsonProperty("clear_thinking_all")
        private Boolean clearThinkingAll;
        @com.fasterxml.jackson.annotation.JsonProperty("clear_tool_uses")
        private Integer clearToolUses;
        private java.util.List<FunctionToolDef> tools;
    }

    // =====================================================================================
    // 内部辅助
    // =====================================================================================

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            log.warn("Failed to serialize SSE payload", e);
            return "{\"error\":\"serialization failed\"}";
        }
    }

    private void send(SseEmitter emitter, String eventName, String data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (Exception e) {
            log.debug("Unable to send SSE event {}", eventName, e);
        }
    }

    private void sendAndComplete(SseEmitter emitter, String eventName, String data) {
        send(emitter, eventName, data);
        emitter.complete();
    }

    /** 统一处理：debug 开关 → api key → 调用 → 异常映射。 */
    private <T> ResponseEntity<JsonResult<T>> handle(String action, Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine responses service is not available", 500, null));
        }
        if (!responseService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Volcengine api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(supplier.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid {} request: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (ArkHttpException e) {
            log.error("Error calling {}: statusCode={}, requestId={}", action, e.statusCode, e.requestId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        } catch (Exception e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
