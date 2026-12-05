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

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeModels.AoqTokenRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeModels.AoqTokenResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeModels.WsTicketRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeModels.WsTicketResponse;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeHandshakeInterceptor;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeProperties;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeTicketStore;
import com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeUrlSupport;
import com.bytedesk.core.rbac.user.UserEntity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Realtime HTTP 侧（规划 P3）：WS 握手票据签发、WebRTC SDP 转发、AOQ 连接凭证。
 *
 * <p>WebRTC 与 AOQ 共用上游 {@code POST /api/v1/webrtc/realtime?model=}：SDP 用 {@code application/sdp}，
 * AOQ 加 {@code x-dashscope-rtc-transport: moq}。长期 Key 仅在后端使用；AOQ 凭证为敏感短期令牌，
 * 不记录日志、不缓存，{@code clientIp} 不接受客户端自报（可信代理策略未建立前省略）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/omni-realtime-webrtc-access
 * https://docs.bailian.console.aliyun.com/zh/model-studio/omni-realtime-aoq-access
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeRealtimeHttpService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    private final AliyunRealtimeProperties properties;

    private final AliyunRealtimeUrlSupport urlSupport;

    private final AliyunRealtimeTicketStore ticketStore;

    /** Issue a one-time WS handshake ticket bound to the caller, provider and model. */
    public WsTicketResponse issueWsTicket(WsTicketRequest request) {
        if (!properties.isEnabled()) {
            throw AliyunProviderException.notConfigured(
                    "Aliyun realtime bridge is disabled (set spring.ai.aliyun.realtime.enabled=true)");
        }
        if (request == null || !StringUtils.hasText(request.getModel()) || !StringUtils.hasText(request.getKind())) {
            throw AliyunProviderException.invalid("model and kind are required");
        }
        if (!"realtime".equals(request.getKind()) && !"inference".equals(request.getKind()) && !"live".equals(request.getKind())) {
            throw AliyunProviderException.invalid("kind must be realtime | inference | live");
        }
        if (!urlSupport.isModelAllowed(request.getModel())) {
            throw AliyunProviderException.forbidden("model not allowed");
        }
        UserEntity user = support.currentUser();
        if (user == null) {
            throw AliyunProviderException.forbidden("Authentication is required");
        }
        String orgUid = user.getCurrentOrganization() == null ? null : user.getCurrentOrganization().getUid();
        // Validate the provider belongs to the tenant / is configured before handing out a ticket.
        AliyunConnection connection = support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(),
                DashScopeBaseUrlSupport::normalize);
        String ticket = ticketStore.issue(user.getUid(), orgUid, connection.providerUid(), request.getModel());
        WsTicketResponse response = new WsTicketResponse();
        response.setTicket(ticket);
        response.setProtocol(AliyunRealtimeHandshakeInterceptor.TICKET_PROTOCOL_PREFIX + ticket);
        response.setPath(properties.getPath() + "?kind=" + request.getKind() + "&model=" + request.getModel());
        response.setExpiresAt(Instant.now().plus(Duration.ofSeconds(properties.getTicketTtlSeconds())));
        response.setModel(request.getModel());
        response.setKind(request.getKind());
        return response;
    }

    /** Forward an Offer SDP to the upstream and return the Answer SDP verbatim. */
    public String exchangeSdp(String model, String offerSdp, String providerUid) {
        if (offerSdp == null || offerSdp.isBlank()) {
            throw AliyunProviderException.invalid("offer SDP must not be blank");
        }
        requireModel(model);
        AliyunConnection connection = require(providerUid);
        return connection.restClient().post()
                .uri(urlSupport.webrtc(model, connection.baseUrl()))
                .contentType(MediaType.parseMediaType("application/sdp"))
                .body(offerSdp)
                .exchange((httpRequest, httpResponse) -> {
                    AliyunHttpErrors.throwIfError(httpResponse);
                    return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                });
    }

    /** Request AOQ connection credentials from the upstream. */
    public AoqTokenResponse requestAoqToken(AoqTokenRequest request) {
        if (request == null || !StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        requireModel(request.getModel());
        UserEntity user = support.currentUser();
        if (user == null) {
            throw AliyunProviderException.forbidden("Authentication is required");
        }
        ticketStore.checkAoqRate(user.getUid());
        AliyunConnection connection = require(request.getProviderUid());
        Map<String, Object> body = new LinkedHashMap<>();
        // clientIp is intentionally not forwarded from the caller: it must come from a trusted proxy policy.
        if (request.getTokenExpiresInSecs() != null) {
            body.put("tokenExpiresInSecs", request.getTokenExpiresInSecs());
        }
        String raw;
        try {
            raw = connection.restClient().post()
                    .uri(urlSupport.webrtc(request.getModel(), connection.baseUrl()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-dashscope-rtc-transport", "moq")
                    .body(MAPPER.writeValueAsString(body))
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
        return toAoqResponse(raw);
    }

    static AoqTokenResponse toAoqResponse(String raw) {
        try {
            JsonNode root = MAPPER.readTree(raw);
            AoqTokenResponse response = new AoqTokenResponse();
            response.setSid(root.path("sid").asText(null));
            response.setAoqTokenForClient(root.path("aoqTokenForClient").asText(null));
            JsonNode endpoints = root.get("clientRelayEndpoints");
            if (endpoints != null && endpoints.isArray()) {
                response.setClientRelayEndpoints(MAPPER.convertValue(endpoints,
                        new com.fasterxml.jackson.core.type.TypeReference<java.util.List<Map<String, Object>>>() {
                        }));
            }
            response.setClientRelayCertFingerprint(root.path("clientRelayCertFingerprint").asText(null));
            JsonNode extra = root.get("extraInfo");
            if (extra != null && extra.isObject()) {
                response.setExtraInfo(MAPPER.convertValue(extra,
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
                        }));
            }
            response.setSidExpiresInSecs(root.path("sidExpiresInSecs").isNumber() ? root.path("sidExpiresInSecs").asInt() : null);
            return response;
        } catch (Exception e) {
            throw AliyunProviderException.invalid("could not parse AOQ response: " + e.getMessage());
        }
    }

    private void requireModel(String model) {
        if (!urlSupport.isModelAllowed(model)) {
            throw AliyunProviderException.forbidden("model not allowed");
        }
    }

    private AliyunConnection require(String providerUid) {
        return support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, providerUid, DashScopeBaseUrlSupport::normalize);
    }
}
