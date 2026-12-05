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

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** Realtime HTTP-side request / response DTOs (WS ticket, WebRTC SDP, AOQ credentials). */
public final class DashscopeRealtimeModels {

    private DashscopeRealtimeModels() {
    }

    /** WS handshake ticket request. */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime WS handshake ticket request")
    public static class WsTicketRequest {

        @Schema(description = "Realtime kind: realtime | inference | live")
        private String kind;

        @Schema(description = "Model to authorize for this connection")
        private String model;

        @Schema(description = "LlmProvider uid")
        private String providerUid;
    }

    /** WS handshake ticket response. */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Realtime WS handshake ticket response")
    public static class WsTicketResponse {

        @Schema(description = "One-time ticket; pass it as the first Sec-WebSocket-Protocol value: aliyun-ticket.<ticket>")
        private String ticket;

        @Schema(description = "Sub-protocol string to pass to the WebSocket constructor")
        private String protocol;

        @Schema(description = "Bridge path to connect to")
        private String path;

        @Schema(description = "Expiry instant")
        private Instant expiresAt;

        @Schema(description = "Model bound to this ticket")
        private String model;

        @Schema(description = "Kind bound to this ticket")
        private String kind;
    }

    /** AOQ credential request. */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "AOQ connection credential request")
    public static class AoqTokenRequest {

        @Schema(description = "Model name")
        private String model;

        @Schema(description = "Requested token lifetime in seconds (upstream may return sidExpiresInSecs)")
        private Integer tokenExpiresInSecs;

        @Schema(description = "LlmProvider uid")
        private String providerUid;
    }

    /** AOQ credential response (passed through from upstream; sensitive, never logged or cached). */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "AOQ connection credential response")
    public static class AoqTokenResponse {

        @Schema(description = "Session id")
        private String sid;

        @Schema(description = "Client connection token for the SDK")
        private String aoqTokenForClient;

        @Schema(description = "Relay endpoints: endpoint / port / route_index")
        private List<Map<String, Object>> clientRelayEndpoints;

        @Schema(description = "Relay TLS certificate fingerprint")
        private String clientRelayCertFingerprint;

        @Schema(description = "Extra info (workspaceIdHash)")
        private Map<String, Object> extraInfo;

        @Schema(description = "Token lifetime in seconds (only when requested)")
        private Integer sidExpiresInSecs;
    }
}
