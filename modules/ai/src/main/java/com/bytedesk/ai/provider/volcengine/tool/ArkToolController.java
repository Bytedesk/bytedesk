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
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.volcengine.response.ArkResponseResult;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseService;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.volcengine.ark.runtime.exception.ArkHttpException;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 工具调用 接口（Responses API {@code tools[]}）
 *
 * <p>覆盖：自定义函数 Function Calling、联网搜索、图像处理、私域知识库搜索、
 * 云部署 MCP / Remote MCP（含审批两轮）、豆包助手，以及任意混合。</p>
 *
 * <p>工具概述：https://console.volcengine.com/ark/region:cn-beijing/docs/tools-overview</p>
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/volcengine/tools")
@RequiredArgsConstructor
public class ArkToolController {

    /** SSE 流式输出默认超时（深度思考 / 工具调用多轮时包间延迟较高，给足 3 分钟） */
    private static final long SSE_TIMEOUT_MILLIS = 180_000L;

    private final ArkToolService toolService;

    private final BytedeskProperties bytedeskProperties;

    private final ObjectMapper objectMapper;

    @Qualifier("virtualAsyncExecutor")
    private final ExecutorService executorService;

    // =====================================================================================
    // 统一入口
    // =====================================================================================

    /**
     * 工具调用（任意工具可混合）
     * POST http://127.0.0.1:9003/volcengine/tools
     *
     * <pre>
     * {"input":"今天有什么AI领域热点新闻","tools":[{"type":"web_search","sources":["doubao"]}]}
     * </pre>
     *
     * <p>返回 {@code text} 为最终回答；{@code functionCalls} 为待执行的自定义函数（需以
     * {@code /volcengine/responses/tools/output} 回传）；{@code outputItems} 为内置工具调用记录
     * （含 {@code mcp_approval_request}，其 {@code id} 即审批 id）。</p>
     */
    @Operation(summary = "Volcengine Tools",
            description = "Call a model with tools[] (function / web_search / image_process / knowledge_search / mcp / doubao_app, mixable)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine tools")
    @PostMapping
    public ResponseEntity<JsonResult<ArkResponseResult>> execute(@RequestBody ArkToolRequest request) {
        return handle("volcengine tools", () -> toolService.execute(request));
    }

    /**
     * 工具调用（流式 SSE）。事件：text / reasoning / done / error（同 Responses API 流式接口）。
     * POST http://127.0.0.1:9003/volcengine/tools/stream
     */
    @Operation(summary = "Volcengine Tools Stream (SSE)",
            description = "Streaming tool calling via SSE: events text / reasoning / done / error")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine tools stream")
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody ArkToolRequest request) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            sendAndComplete(emitter, "error", "Volcengine tools service is not available");
            return emitter;
        }
        if (!toolService.isAvailable()) {
            sendAndComplete(emitter, "error", "Volcengine api key is not configured");
            return emitter;
        }
        executorService.execute(() -> {
            try {
                toolService.executeStream(request, new ArkResponseService.StreamListener() {
                    @Override
                    public void onText(String delta) {
                        send(emitter, "text", delta);
                    }

                    @Override
                    public void onReasoning(String delta) {
                        send(emitter, "reasoning", delta);
                    }

                    @Override
                    public void onComplete(ArkResponseResult result) {
                        send(emitter, "done", toJson(result));
                        emitter.complete();
                    }
                });
            } catch (IllegalArgumentException e) {
                log.warn("Invalid volcengine tools stream request: {}", e.getMessage());
                sendAndComplete(emitter, "error", e.getMessage());
            } catch (Exception e) {
                log.error("Error in volcengine tools stream", e);
                sendAndComplete(emitter, "error", e.getMessage());
            }
        });
        emitter.onTimeout(() -> {
            log.warn("Volcengine tools SSE connection timed out");
            emitter.complete();
        });
        return emitter;
    }

    // =====================================================================================
    // 单工具便捷接口
    // =====================================================================================

    /** 联网搜索（联网内容插件）：POST /volcengine/tools/web-search */
    @Operation(summary = "Web Search", description = "Built-in web search plugin (sources default search_engine)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine web search")
    @PostMapping("/web-search")
    public ResponseEntity<JsonResult<ArkResponseResult>> webSearch(@RequestBody TextRequest request) {
        return handle("volcengine web search", () -> toolService.execute(ArkToolRequest.builder()
                .input(request.getInput()).instructions(request.getInstructions())
                .previousResponseId(request.getPreviousResponseId())
                .tools(List.of(ArkToolDefinition.builder().type(ArkToolDefinition.TYPE_WEB_SEARCH)
                        .sources(request.getSources()).limit(request.getLimit())
                        .maxKeyword(request.getMaxKeyword()).build()))
                .maxToolCalls(request.getMaxToolCalls())
                .build()));
    }

    /** 图像处理：POST /volcengine/tools/image-process（自动追加 ark-beta-image-process 头） */
    @Operation(summary = "Image Process", description = "Built-in image process tool (point / grounding / zoom / rotate); adds ark-beta-image-process header")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine image process")
    @PostMapping("/image-process")
    public ResponseEntity<JsonResult<ArkResponseResult>> imageProcess(@RequestBody ImageProcessRequest request) {
        return handle("volcengine image process", () -> toolService.execute(ArkToolRequest.builder()
                .inputItems(List.of(com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.InputItem.builder()
                        .role("user")
                        .content(List.of(
                                com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.ContentPart.ofText(request.getPrompt()),
                                com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest.ContentPart.ofImage(request.getImageUrl())))
                        .build()))
                .tools(List.of(ArkToolDefinition.builder().type(ArkToolDefinition.TYPE_IMAGE_PROCESS)
                        .point(toOption(request.getPoint())).grounding(toOption(request.getGrounding()))
                        .zoom(toOption(request.getZoom())).rotate(toOption(request.getRotate())).build()))
                .thinkingType(request.getThinkingType())
                .build()));
    }

    /** 私域知识库搜索：POST /volcengine/tools/knowledge-search（自动追加 ark-beta-knowledge-search 头） */
    @Operation(summary = "Knowledge Search", description = "Private knowledge-base search (flagship edition only); adds ark-beta-knowledge-search header")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine knowledge search")
    @PostMapping("/knowledge-search")
    public ResponseEntity<JsonResult<ArkResponseResult>> knowledgeSearch(@RequestBody KnowledgeSearchRequest request) {
        return handle("volcengine knowledge search", () -> toolService.execute(ArkToolRequest.builder()
                .input(request.getInput())
                .tools(List.of(ArkToolDefinition.builder().type(ArkToolDefinition.TYPE_KNOWLEDGE_SEARCH)
                        .knowledgeResourceId(request.getKnowledgeResourceId())
                        .knowledgeLimit(request.getLimit())
                        .rankingOptions(request.getRankingOptions())
                        .docFilter(request.getDocFilter())
                        .denseWeight(request.getDenseWeight())
                        .knowledgeMaxKeyword(request.getMaxKeyword())
                        .build()))
                .thinkingType(request.getThinkingType() != null ? request.getThinkingType() : "disabled")
                .maxToolCalls(request.getMaxToolCalls() != null ? request.getMaxToolCalls() : 1L)
                .build()));
    }

    /** Remote MCP：POST /volcengine/tools/mcp（自动追加 ark-beta-mcp 头） */
    @Operation(summary = "Remote MCP", description = "Cloud / Remote MCP via Streamable HTTP; adds ark-beta-mcp header")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine mcp")
    @PostMapping("/mcp")
    public ResponseEntity<JsonResult<ArkResponseResult>> mcp(@RequestBody McpRequest request) {
        return handle("volcengine mcp", () -> toolService.execute(ArkToolRequest.builder()
                .input(request.getInput())
                .previousResponseId(request.getPreviousResponseId())
                .tools(List.of(ArkToolDefinition.builder().type(ArkToolDefinition.TYPE_MCP)
                        .serverLabel(request.getServerLabel()).serverUrl(request.getServerUrl())
                        .requireApproval(request.getRequireApproval()).headers(request.getHeaders())
                        .allowedTools(request.getAllowedTools() != null
                                ? ArkToolDefinition.AllowedTools.builder().toolNames(request.getAllowedTools()).build() : null)
                        .build()))
                .build()));
    }

    /**
     * MCP 审批第二轮：POST /volcengine/tools/mcp/approve
     *
     * <pre>
     * {"previousResponseId":"resp_xxx","approvalRequestId":"mapr_xxx","approve":true,
     *  "tools":[{"type":"mcp","serverLabel":"qianchuan-mcp","serverUrl":"https://mcp.qianchuan.com/mcp","requireApproval":"always"}]}
     * </pre>
     */
    @Operation(summary = "MCP Approval", description = "Approve / reject an mcp_approval_request and continue (round 2)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine mcp approval")
    @PostMapping("/mcp/approve")
    public ResponseEntity<JsonResult<ArkResponseResult>> mcpApprove(@RequestBody McpApproveRequest request) {
        return handle("volcengine mcp approve", () -> toolService.approveMcp(
                request.getPreviousResponseId(), request.getApprovalRequestId(),
                Boolean.TRUE.equals(request.getApprove()), request.getReason(), request.getTools()));
    }

    /** 豆包助手：POST /volcengine/tools/doubao-app（自动追加 ark-beta-doubao-app 头） */
    @Operation(summary = "Doubao App", description = "Doubao assistant features (chat / deep_chat / ai_search / reasoning_search); adds ark-beta-doubao-app header")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine doubao app")
    @PostMapping("/doubao-app")
    public ResponseEntity<JsonResult<ArkResponseResult>> doubaoApp(@RequestBody DoubaoAppRequest request) {
        return handle("volcengine doubao app", () -> toolService.execute(ArkToolRequest.builder()
                .input(request.getInput())
                .tools(List.of(ArkToolDefinition.builder().type(ArkToolDefinition.TYPE_DOUBAO_APP)
                        .feature(ArkToolDefinition.DoubaoAppFeature.builder()
                                .aiSearch(request.getAiSearchRole() != null
                                        ? ArkToolDefinition.DoubaoAppFeatureItem.enabled(request.getAiSearchRole()) : null)
                                .chat(request.getChatRole() != null
                                        ? ArkToolDefinition.DoubaoAppFeatureItem.enabled(request.getChatRole()) : null)
                                .deepChat(request.getDeepChatRole() != null
                                        ? ArkToolDefinition.DoubaoAppFeatureItem.enabled(request.getDeepChatRole()) : null)
                                .reasoningSearch(request.getReasoningSearchRole() != null
                                        ? ArkToolDefinition.DoubaoAppFeatureItem.enabled(request.getReasoningSearchRole()) : null)
                                .build())
                        .build()))
                .stream(Boolean.TRUE.equals(request.getStream()))
                .build()));
    }

    // =====================================================================================
    // 请求 DTO
    // =====================================================================================

    @lombok.Data
    public static class TextRequest {
        private String input;
        private String instructions;
        @com.fasterxml.jackson.annotation.JsonProperty("previous_response_id")
        private String previousResponseId;
        /** web_search.sources：doubao / search_engine / douyin / moji / toutiao */
        private List<String> sources;
        /** 1~50，默认 10 */
        private Long limit;
        private Integer maxKeyword;
        @com.fasterxml.jackson.annotation.JsonProperty("max_tool_calls")
        private Long maxToolCalls;
    }

    @lombok.Data
    public static class ImageProcessRequest {
        private String prompt;
        @com.fasterxml.jackson.annotation.JsonProperty("image_url")
        private String imageUrl;
        /** enabled / disabled */
        private String point;
        private String grounding;
        private String zoom;
        private String rotate;
        @com.fasterxml.jackson.annotation.JsonProperty("thinking_type")
        private String thinkingType;
    }

    @lombok.Data
    public static class KnowledgeSearchRequest {
        private String input;
        @com.fasterxml.jackson.annotation.JsonProperty("knowledge_resource_id")
        private String knowledgeResourceId;
        private Long limit;
        private Map<String, Object> rankingOptions;
        private Map<String, Object> docFilter;
        private Double denseWeight;
        private Long maxKeyword;
        @com.fasterxml.jackson.annotation.JsonProperty("thinking_type")
        private String thinkingType;
        @com.fasterxml.jackson.annotation.JsonProperty("max_tool_calls")
        private Long maxToolCalls;
    }

    @lombok.Data
    public static class McpRequest {
        private String input;
        @com.fasterxml.jackson.annotation.JsonProperty("previous_response_id")
        private String previousResponseId;
        @com.fasterxml.jackson.annotation.JsonProperty("server_label")
        private String serverLabel;
        @com.fasterxml.jackson.annotation.JsonProperty("server_url")
        private String serverUrl;
        /** always / never */
        @com.fasterxml.jackson.annotation.JsonProperty("require_approval")
        private String requireApproval;
        private Map<String, String> headers;
        private List<String> allowedTools;
    }

    @lombok.Data
    public static class McpApproveRequest {
        @com.fasterxml.jackson.annotation.JsonProperty("previous_response_id")
        private String previousResponseId;
        @com.fasterxml.jackson.annotation.JsonProperty("approval_request_id")
        private String approvalRequestId;
        private Boolean approve;
        private String reason;
        private List<ArkToolDefinition> tools;
    }

    @lombok.Data
    public static class DoubaoAppRequest {
        private String input;
        private Boolean stream;
        @com.fasterxml.jackson.annotation.JsonProperty("chat_role")
        private String chatRole;
        @com.fasterxml.jackson.annotation.JsonProperty("deep_chat_role")
        private String deepChatRole;
        @com.fasterxml.jackson.annotation.JsonProperty("ai_search_role")
        private String aiSearchRole;
        @com.fasterxml.jackson.annotation.JsonProperty("reasoning_search_role")
        private String reasoningSearchRole;
    }

    // =====================================================================================
    // 内部辅助
    // =====================================================================================

    private static ArkToolDefinition.Option toOption(String type) {
        return type == null ? null : ArkToolDefinition.Option.builder().type(type).build();
    }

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
            return ResponseEntity.ok(JsonResult.error("Volcengine tools service is not available", 500, null));
        }
        if (!toolService.isAvailable()) {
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
