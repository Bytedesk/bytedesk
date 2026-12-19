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
package com.bytedesk.call.pbx;

import java.util.Map;

/**
 * PBX channel primitives needed by the self-hosted ACD.
 * <p>
 * Implementations translate these business operations into the selected PBX
 * (FreeSWITCH ESL or Asterisk AMI). They must not fake success: when the PBX is
 * unreachable or the operation is not supported, return {@link #failure(String)}
 * or {@link #unsupported(String)} so callers can distinguish failure from
 * "command accepted" and never retry side-effecting operations blindly.
 */
public interface PbxChannelOperations {

    /** Stable provider id, e.g. {@code freeswitch} or {@code asterisk}. */
    String provider();

    /**
     * Park the given channel in the PBX and start playing the hold sound to it.
     * Called when a customer enters the ACD queue. Also lets the implementation
     * set channel variables the PBX needs after bridging (e.g. hangup-after-bridge).
     *
     * @param channelId PBX-native channel/call id of the customer leg
     * @param holdSound provider-specific MOH identifier; implementations may
     *                  translate it (e.g. {@code local_stream://moh} → default MOH class)
     * @return result map; {@code ok=true} only when the PBX accepted the command
     */
    Map<String, Object> holdCustomer(String channelId, String holdSound);

    /** Stop the hold sound on the customer leg before bridging. */
    Map<String, Object> stopHold(String channelId);

    /**
     * Originate the agent leg and park it, so the ACD can bridge it to the customer
     * once the agent answers. The implementation must honour the requested
     * agent-leg id when the PBX supports pre-assigned ids.
     *
     * @param request originate parameters
     * @return result map; {@code ok=true} only when the PBX accepted the originate
     */
    Map<String, Object> originateAgentLeg(PbxOriginateRequest request);

    /** Bridge two live channels. */
    Map<String, Object> bridge(String channelA, String channelB);

    /** Hang up a channel with a provider cause string (may be null for default). */
    Map<String, Object> hangup(String channelId, String cause);

    /** Blind-transfer a channel to a dialplan destination (used for leave-message routing). */
    Map<String, Object> transfer(String channelId, String destination, String dialplan, String context);

    /** Set a channel variable. */
    Map<String, Object> setVariable(String channelId, String name, String value);

    /** True when this provider can serve ACD traffic right now (connected and healthy). */
    boolean isReady();

    static Map<String, Object> ok(String replyText) {
        return Map.of("ok", true, "replyText", replyText == null ? "+OK" : replyText);
    }

    static Map<String, Object> failure(String replyText) {
        return Map.of("ok", false, "replyText", replyText == null ? "-ERR" : replyText);
    }

    static Map<String, Object> unsupported(String provider) {
        return Map.of("ok", false, "replyText", "-ERR not supported by provider " + provider,
                "unsupported", true);
    }
}
