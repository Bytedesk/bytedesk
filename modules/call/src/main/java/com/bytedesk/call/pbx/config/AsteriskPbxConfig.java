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

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Conditional;
import org.springframework.beans.factory.ObjectProvider;

import com.bytedesk.call.pbx.PbxChannelOperations;
import com.bytedesk.call.pbx.asterisk.AmiClient;
import com.bytedesk.call.pbx.asterisk.AsteriskChannelOperations;
import com.bytedesk.call.pbx.asterisk.AsteriskChannelRegistry;
import com.bytedesk.call.pbx.asterisk.AsteriskEventMapper;
import com.bytedesk.call.pbx.asterisk.AsteriskEventPublisher;
import com.bytedesk.call.pbx.asterisk.CallAsteriskProperties;
import com.bytedesk.call.pbx.asterisk.agi.AgiInboundHandler;
import com.bytedesk.call.pbx.asterisk.agi.AsteriskAgiServer;

import lombok.extern.slf4j.Slf4j;

/**
 * Asterisk PBX adapter wiring. Active only when both
 * {@code bytedesk.call.provider=asterisk} and {@code bytedesk.call.asterisk.enabled=true}
 * (see {@link AsteriskProviderCondition}).
 */
@Slf4j
@Configuration
@Conditional(AsteriskProviderCondition.class)
public class AsteriskPbxConfig {

    @Bean
    public AsteriskEventMapper asteriskEventMapper(AsteriskChannelRegistry registry) {
        // The mapper feeds the registry; the adapter reads it to address channels by name.
        return new AsteriskEventMapper(registry);
    }

    @Bean
    public AmiClient amiClient(CallAsteriskProperties properties) {
        return new AmiClient(properties);
    }

    @Bean
    public AsteriskEventPublisher asteriskEventPublisher(AmiClient amiClient, AsteriskEventMapper mapper,
            ApplicationEventPublisher publisher) {
        AsteriskEventPublisher p = new AsteriskEventPublisher(mapper, publisher);
        amiClient.addEventListener(p);
        return p;
    }

    @Bean
    public PbxChannelOperations asteriskChannelOperations(AmiClient amiClient, CallAsteriskProperties properties,
            AsteriskChannelRegistry registry) {
        return new AsteriskChannelOperations(amiClient, properties, registry);
    }

    @Bean
    public AsteriskAgiServer asteriskAgiServer(CallAsteriskProperties properties,
            ObjectProvider<AgiInboundHandler> inboundHandler, AsteriskChannelRegistry registry) {
        AgiInboundHandler handler = inboundHandler.getIfAvailable();
        if (handler == null) {
            // modules/call alone has no ACD; every inbound call is rejected rather than parked.
            log.warn("No AgiInboundHandler bean: FastAGI will reject all inbound calls");
            handler = call -> AgiInboundHandler.Outcome.UNMAPPED;
        }
        return new AsteriskAgiServer(properties, handler, registry);
    }
}
