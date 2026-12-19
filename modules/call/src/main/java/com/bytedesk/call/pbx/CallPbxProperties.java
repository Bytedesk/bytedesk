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

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * Which PBX the call centre talks to. One deployment picks exactly one provider;
 * switching is a config change plus restart (no hot switch, no live-call migration).
 * <p>
 * Defaults to {@code freeswitch} so existing deployments behave exactly as before.
 * An invalid value fails startup with a clear message instead of silently falling back.
 */
@Data
@ConfigurationProperties(prefix = "bytedesk.call")
public class CallPbxProperties {

    public static final String PROVIDER_FREESWITCH = "freeswitch";
    public static final String PROVIDER_ASTERISK = "asterisk";

    /**
     * {@code freeswitch} (default) or {@code asterisk}. Env: {@code BYTEDESK_CALL_PROVIDER}.
     */
    private String provider = PROVIDER_FREESWITCH;

    public boolean isAsterisk() {
        return PROVIDER_ASTERISK.equalsIgnoreCase(provider == null ? "" : provider.trim());
    }

    public boolean isFreeSwitch() {
        return !isAsterisk();
    }

    public PbxProviderEnum providerEnum() {
        return PbxProviderEnum.fromValue(provider);
    }
}
