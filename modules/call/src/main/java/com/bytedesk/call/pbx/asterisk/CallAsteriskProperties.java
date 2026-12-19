/*
 * @Author: GitHub Copilot
 * @Date: 2026-12-18
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.call.pbx.asterisk;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * Asterisk provider settings ({@code bytedesk.call.asterisk.*}). Only consulted when
 * {@code bytedesk.call.provider=asterisk}; secrets must come from the environment.
 */
@Data
@Component
@ConfigurationProperties(prefix = "bytedesk.call.asterisk")
public class CallAsteriskProperties {

    /** Master switch for the asterisk provider; defaults to off like the FreeSWITCH one. */
    private boolean enabled = false;

    private final Ami ami = new Ami();
    private final Agi agi = new Agi();
    private final Dialplan dialplan = new Dialplan();

    @Data
    public static class Ami {
        private String host = "127.0.0.1";
        private int port = 5038;
        private String username;
        /** Never log or serialize; injected via env (ASTERISK_AMI_PASSWORD). */
        private String password;
        private String secret;
        private int connectTimeoutSeconds = 10;
        private int keepAliveSeconds = 30;
        private int reconnectDelayMs = 3000;
        private int maxReconnectDelayMs = 60000;
        /** AMI event classes to subscribe to on (re)connect. */
        private List<String> events = new ArrayList<>(List.of("call", "user", "dtmf", "reporting"));
    }

    @Data
    public static class Agi {
        /** Expose the FastAGI server that receives inbound calls from the dialplan. */
        private boolean enabled = true;
        private String bind = "0.0.0.0";
        private int port = 4573;
        /** Dialplan context for inbound calls handed to the ACD. */
        private String context = "bytedesk-acd";
        /** Extension the agent leg is parked on after originate. */
        private String agentParkExten = "agent-park";
        /** Extension the customer leg is parked/queued on. */
        private String customerParkExten = "customer-park";
        /** Dialplan context used for parking and hold targets. */
        private String parkContext = "bytedesk-acd";
        /**
         * MOH class for waiting customers. P0 showed the community image ships no MOH classes,
         * so the hold dialplan must fall back to silent waiting when this class is missing;
         * the ACD never treats a missing MOH class as a failure.
         */
        private String mohClass = "default";
        /** Trusted FastAGI client CIDRs/IPs; empty = allow all (not recommended in production). */
        private List<String> allowedNetworks = new ArrayList<>();
        /** Shared secret required from the dialplan via the agi channel variable (optional). */
        private String token;
        /** Max seconds a FastAGI session may stay open waiting for the ACD to accept the call. */
        private int enqueueTimeoutSeconds = 15;
    }

    @Data
    public static class Dialplan {
        /** Context used when originating agent legs ({@code PJSIP/<ext>} is dialed directly). */
        private String contextAgent = "bytedesk-acd";
        /** Context for blind transfers to voicemail. */
        private String contextLeaveMessage = "default";
        /** Extension of the leave-message handler in that context. */
        private String leaveMessageExten = "leave_msg_dispatcher";
        /** Technology prefix used to dial endpoints, e.g. {@code PJSIP}. */
        private String channelTech = "PJSIP";
    }

    public boolean hasCredentials() {
        return ami != null && ami.getUsername() != null && !ami.getUsername().isBlank()
                && (ami.getPassword() != null && !ami.getPassword().isBlank()
                        || ami.getSecret() != null && !ami.getSecret().isBlank());
    }

    public String resolvedPassword() {
        if (ami.getPassword() != null && !ami.getPassword().isBlank()) {
            return ami.getPassword();
        }
        return ami.getSecret();
    }
}
