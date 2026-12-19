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

import java.util.LinkedHashMap;
import java.util.Map;

import lombok.Builder;
import lombok.Getter;

/**
 * Provider-neutral originate request for an ACD agent leg.
 */
@Getter
@Builder
public class PbxOriginateRequest {

    /** PBX-native id the ACD wants the agent leg to have (FreeSWITCH origination_uuid / Asterisk ChannelId). */
    private final String agentLegId;

    /** Dial target without provider prefix, e.g. {@code 1002}. */
    private final String extensionNumber;

    /** FreeSWITCH user context; Asterisk ignores it. */
    private final String userContext;

    /** Caller id name/number shown to the agent. */
    private final String callerId;

    /** Ring timeout in seconds. */
    private final int ringTimeoutSeconds;

    /** Hang up the agent leg automatically when the bridge ends. */
    private final boolean hangupAfterBridge;

    /** Keep the customer leg going when this originate fails. */
    private final boolean continueOnFail;

    /** Extra channel variables to set on the agent leg (ACD correlation ids). */
    private final Map<String, String> variables;

    public Map<String, String> getVariables() {
        return variables == null ? new LinkedHashMap<>() : new LinkedHashMap<>(variables);
    }
}
