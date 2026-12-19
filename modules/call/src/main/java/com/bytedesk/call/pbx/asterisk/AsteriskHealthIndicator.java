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

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Conditional;

import com.bytedesk.call.pbx.config.AsteriskProviderCondition;

import lombok.RequiredArgsConstructor;

/**
 * Reports AMI authentication state and the FastAGI server state for the asterisk provider.
 * DOWN (not UNKNOWN) when AMI is not logged in, because the ACD cannot process calls.
 */
@org.springframework.stereotype.Component
@RequiredArgsConstructor
@Conditional(AsteriskProviderCondition.class)
public class AsteriskHealthIndicator implements HealthIndicator, AsteriskConnectionStateListener {

    private final AmiClient amiClient;
    private final com.bytedesk.call.pbx.asterisk.agi.AsteriskAgiServer agiServer;

    private volatile State lastState = State.DISCONNECTED;
    private volatile String lastDetail = "not connected";

    @jakarta.annotation.PostConstruct
    void register() {
        amiClient.addStateListener(this);
    }

    @Override
    public Health health() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("provider", "asterisk");
        details.put("amiHost", amiClient.host());
        details.put("amiAuthenticated", amiClient.isAuthenticated());
        details.put("agiRunning", agiServer.isRunning());
        details.put("lastState", lastState.name());
        if (amiClient.isAuthenticated() && agiServer.isRunning()) {
            return Health.up().withDetails(details).build();
        }
        details.put("reason", lastDetail);
        return Health.down().withDetails(details).build();
    }

    @Override
    public void onStateChange(State state, String detail) {
        this.lastState = state;
        this.lastDetail = detail;
    }
}
