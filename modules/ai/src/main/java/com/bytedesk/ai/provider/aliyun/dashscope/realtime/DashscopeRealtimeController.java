/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:15:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.realtime;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.llm_provider.LlmProviderPermissions;
import com.bytedesk.ai.provider.aliyun.AliyunControllerSupport;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 阿里云百炼 Realtime HTTP 入口（规划 P3）：票据、WebRTC SDP、AOQ 凭证。
 *
 * <p>要求 {@code LLM_PROVIDER_READ} 权限；默认关闭。AOQ 凭证为敏感短期令牌，响应 {@code Cache-Control: no-store}。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/dashscope/realtime")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun DashScope Realtime", description = "Aliyun Bailian realtime (WS ticket / WebRTC SDP / AOQ credentials)")
public class DashscopeRealtimeController {

    public static final String SDP_MEDIA_TYPE = "application/sdp";

    private final DashscopeRealtimeHttpService realtimeService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/dashscope/realtime/ws-ticket */
    @Operation(summary = "WS handshake ticket", description = "Issue a short-lived one-time ticket for the realtime WebSocket bridge. "
            + "Pass response.protocol as the WebSocket sub-protocol; the ticket is bound to the caller, provider, kind and model.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "aliyun realtime ws ticket")
    @PostMapping("/ws-ticket")
    public ResponseEntity<?> wsTicket(@RequestBody DashscopeRealtimeModels.WsTicketRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(realtimeService.issueWsTicket(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/realtime/sdp?model= */
    @Operation(summary = "WebRTC SDP exchange", description = "Forward the Offer SDP (Content-Type: application/sdp) to the upstream and return the Answer SDP verbatim. "
            + "The long-lived API Key never reaches the browser.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "aliyun realtime webrtc sdp")
    @PostMapping(value = "/sdp", consumes = SDP_MEDIA_TYPE, produces = SDP_MEDIA_TYPE)
    public ResponseEntity<?> exchangeSdp(
            @RequestParam("model") String model,
            @RequestParam(value = "providerUid", required = false) String providerUid,
            @RequestBody String offerSdp) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return ResponseEntity.status(gate.getStatusCode()).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"message\":\"disabled\"}");
        }
        try {
            String answer = realtimeService.exchangeSdp(model, offerSdp, providerUid);
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(SDP_MEDIA_TYPE)).body(answer);
        } catch (Exception e) {
            ResponseEntity<com.bytedesk.core.utils.JsonResult<Object>> error = controllerSupport.error(e);
            return ResponseEntity.status(error.getStatusCode()).contentType(MediaType.APPLICATION_JSON).body(error.getBody());
        }
    }

    /** POST /api/v1/aliyun/dashscope/realtime/aoq-token */
    @Operation(summary = "AOQ connection credentials", description = "Request AOQ connection credentials from the upstream (x-dashscope-rtc-transport: moq). "
            + "Sensitive short-lived token: never cached, never logged. clientIp is not taken from the caller.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "aliyun realtime aoq token")
    @PostMapping("/aoq-token")
    public ResponseEntity<?> aoqToken(@RequestBody DashscopeRealtimeModels.AoqTokenRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                    .header(HttpHeaders.PRAGMA, "no-cache")
                    .body(JsonResult.success(realtimeService.requestAoqToken(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
