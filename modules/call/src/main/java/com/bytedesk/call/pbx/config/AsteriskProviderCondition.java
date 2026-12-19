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
package com.bytedesk.call.pbx.config;

import org.springframework.boot.autoconfigure.condition.AllNestedConditions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * {@code provider=asterisk} AND {@code bytedesk.call.asterisk.enabled=true}.
 * {@code @ConditionalOnProperty} is not repeatable, so the conjunction is expressed as a
 * nested condition; this keeps the config truth table exact.
 */
public class AsteriskProviderCondition extends AllNestedConditions {

    public AsteriskProviderCondition() {
        super(ConfigurationPhase.REGISTER_BEAN);
    }

    @ConditionalOnProperty(prefix = "bytedesk.call", name = "provider", havingValue = "asterisk", matchIfMissing = false)
    static class ProviderIsAsterisk {
    }

    @ConditionalOnProperty(prefix = "bytedesk.call.asterisk", name = "enabled", havingValue = "true", matchIfMissing = false)
    static class AsteriskEnabled {
    }
}
