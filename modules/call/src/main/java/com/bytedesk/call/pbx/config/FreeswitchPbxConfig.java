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

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.bytedesk.call.esl.EslService;
import com.bytedesk.call.pbx.PbxChannelOperations;
import com.bytedesk.call.pbx.freeswitch.FreeswitchChannelOperations;

/**
 * FreeSWITCH PBX adapter. Active only when the FreeSWITCH ESL service is active
 * ({@code bytedesk.call.freeswitch.enabled=true}) <em>and</em> the provider is FreeSWITCH
 * (the default). With {@code provider=asterisk} the FreeSWITCH adapter is never created,
 * so the ACD cannot route commands to the wrong PBX.
 */
@Configuration
@ConditionalOnProperty(prefix = "bytedesk.call.freeswitch", name = "enabled", havingValue = "true", matchIfMissing = false)
public class FreeswitchPbxConfig {

    @Bean
    @ConditionalOnProperty(prefix = "bytedesk.call", name = "provider", havingValue = "freeswitch", matchIfMissing = true)
    public PbxChannelOperations freeswitchChannelOperations(EslService eslService) {
        return new FreeswitchChannelOperations(eslService);
    }
}
