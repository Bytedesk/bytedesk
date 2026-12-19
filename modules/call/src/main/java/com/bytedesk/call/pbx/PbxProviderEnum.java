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

import java.util.Locale;

/**
 * Selected PBX provider.
 */
public enum PbxProviderEnum {

    FREESWITCH,
    ASTERISK;

    public static PbxProviderEnum fromValue(String value) {
        if (value == null || value.isBlank()) {
            return FREESWITCH;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (PbxProviderEnum provider : values()) {
            if (provider.name().equals(normalized)) {
                return provider;
            }
        }
        throw new IllegalArgumentException(
                "Unsupported bytedesk.call.provider '" + value + "' (expected freeswitch|asterisk)");
    }
}
