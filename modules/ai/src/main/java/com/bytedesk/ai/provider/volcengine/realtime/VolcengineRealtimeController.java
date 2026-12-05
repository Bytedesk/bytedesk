/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.realtime;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeService.Kind;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.JsonNode;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 豆包端到端实时语音（Seeduplex / Seed-Realtime）REST 辅助接口。
 *
 * <p>Realtime 协议本身走 WebSocket（{@code /ws/volcengine/realtime}），本控制器提供配套的 HTTP 工具：
 * 构造规范的 {@code session.create} 载荷、查询版本支持的事件、校验客户端事件、查看桥接状态，
 * 便于前端 / 联调排错。仅在 {@code bytedesk.debug=true} 时可用（与方舟其它调试接口一致）。</p>
 *
 * https://docs.volcengine.com/docs/doubao-voice/end-to-end-real-time-voice-full-duplex-version
 * https://docs.volcengine.com/docs/doubao-voice/seedrealtime
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/volcengine/realtime")
@RequiredArgsConstructor
@Tag(name = "Volcengine Realtime", description = "Volcengine Doubao realtime voice (Seeduplex / Seed-Realtime) helpers")
public class VolcengineRealtimeController {

    private final VolcengineRealtimeService realtimeService;

    private final VolcengineRealtimeProperties properties;

    private final VolcengineRealtimeWebSocketHandler realtimeWebSocketHandler;

    private final BytedeskProperties bytedeskProperties;

    /** 构造 {@code session.create} 载荷：POST /api/v1/volcengine/realtime/session?kind=seeduplex */
    @Operation(summary = "Build session.create payload",
            description = "Build a spec-compliant session.create event for the given kind (seeduplex | seedrealtime). "
                    + "Client-supplied `session` fields override defaults; model is always the fixed version value.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine realtime session")
    @PostMapping("/session")
    public ResponseEntity<JsonResult<SessionBuildResult>> buildSession(
            @RequestParam(value = "kind", required = false) String kindName,
            @RequestBody(required = false) SessionBuildRequest request) {
        return handle("volcengine realtime session", () -> {
            Kind kind = Kind.parse(kindName);
            SessionBuildRequest req = request == null ? new SessionBuildRequest() : request;
            String voice = StringUtils.hasText(req.getVoice()) ? req.getVoice() : VolcengineRealtimeService.DEFAULT_VOICE;
            VolcengineRealtimeModels.SessionEvent defaults = realtimeService.buildSessionEvent(kind, req.getSessionId(),
                    req.getInstructions(), voice, req.getInputFormat(), req.getOutputFormat(), req.getSpeed(),
                    req.getLoudness(), req.getTools(), req.getExtension());
            VolcengineRealtimeModels.SessionEvent merged = realtimeService.mergeSessionEvent(kind, defaults,
                    req.getSession());
            SessionBuildResult result = new SessionBuildResult();
            result.setKind(kind.name().toLowerCase());
            result.setWebSocketPath(properties.getPath() + "?kind=" + kind.name().toLowerCase());
            result.setUpstreamUrl(realtimeService.upstreamUrl(kind, properties.getBaseUrl()));
            result.setEvent(merged);
            return result;
        });
    }

    /** 事件目录：GET /api/v1/volcengine/realtime/events?kind=seedrealtime */
    @Operation(summary = "List supported events", description = "Client (upstream) and server (downstream) event names for the given kind.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine realtime events")
    @GetMapping("/events")
    public ResponseEntity<JsonResult<EventCatalog>> events(
            @RequestParam(value = "kind", required = false) String kindName) {
        return handle("volcengine realtime events", () -> {
            Kind kind = Kind.parse(kindName);
            EventCatalog catalog = new EventCatalog();
            catalog.setKind(kind.name().toLowerCase());
            catalog.setModel(kind.getModel());
            catalog.setClientEvents(realtimeService.clientEvents(kind));
            catalog.setServerEvents(realtimeService.serverEvents(kind));
            catalog.setImageInputSupported(kind.supportsImageInput());
            return catalog;
        });
    }

    /** 校验客户端事件：POST /api/v1/volcengine/realtime/validate?kind=seeduplex */
    @Operation(summary = "Validate a client event", description = "Validate an upstream client event (type, required fields, ranges) without sending it.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine realtime validate")
    @PostMapping("/validate")
    public ResponseEntity<JsonResult<ValidateResult>> validate(
            @RequestParam(value = "kind", required = false) String kindName,
            @RequestBody String payload) {
        return handle("volcengine realtime validate", () -> {
            Kind kind = Kind.parse(kindName);
            ValidateResult result = new ValidateResult();
            try {
                realtimeService.validateClientEvent(kind, payload);
                result.setValid(true);
            } catch (IllegalArgumentException e) {
                result.setValid(false);
                result.setError(e.getMessage());
            }
            return result;
        });
    }

    /** 桥接状态：GET /api/v1/volcengine/realtime/status */
    @Operation(summary = "Bridge status", description = "Whether the WebSocket bridge is enabled and an API key is resolvable.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine realtime status")
    @GetMapping("/status")
    public ResponseEntity<JsonResult<StatusResult>> status() {
        return handle("volcengine realtime status", () -> {
            StatusResult result = new StatusResult();
            result.setEnabled(properties.isEnabled());
            result.setPath(properties.getPath());
            result.setApiKeyConfigured(realtimeWebSocketHandler.resolveApiKey() != null);
            result.setApiFallback(properties.isApiKeyFallback());
            return result;
        });
    }

    private <T> ResponseEntity<JsonResult<T>> handle(String action, Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine realtime service is not available", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(supplier.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid {} request: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    // ────────────────────────────── DTO ──────────────────────────────

    /** 会话构造请求；除 {@code voice} 外均可空，{@code voice} 为空时用 {@link VolcengineRealtimeService#DEFAULT_VOICE}。 */
    @lombok.Data
    public static class SessionBuildRequest {
        private String sessionId;
        private String instructions;
        private String voice;
        private String inputFormat;
        private String outputFormat;
        private Integer speed;
        private Integer loudness;
        private List<Map<String, Object>> tools;
        private Map<String, Object> extension;
        /** 客户端自定义 session 字段，覆盖默认值（model 除外） */
        private JsonNode session;
    }

    /** 会话构造结果：{@code event} 可直接作为 WebSocket 首帧发送。 */
    @lombok.Data
    public static class SessionBuildResult {
        private String kind;
        private String webSocketPath;
        private String upstreamUrl;
        private VolcengineRealtimeModels.SessionEvent event;
    }

    /** 事件目录。 */
    @lombok.Data
    public static class EventCatalog {
        private String kind;
        private String model;
        private List<String> clientEvents;
        private List<String> serverEvents;
        private boolean imageInputSupported;
    }

    /** 校验结果。 */
    @lombok.Data
    public static class ValidateResult {
        private boolean valid;
        private String error;
    }

    /** 桥接状态。 */
    @lombok.Data
    public static class StatusResult {
        private boolean enabled;
        private String path;
        private boolean apiKeyConfigured;
        private boolean apiFallback;
    }
}
