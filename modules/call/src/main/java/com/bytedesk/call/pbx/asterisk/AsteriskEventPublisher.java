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

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.asteriskjava.manager.event.ManagerEvent;

import com.bytedesk.call.config.CallSwitchEvent;

import lombok.extern.slf4j.Slf4j;

/**
 * Bridges AMI events into the Spring event bus as semantic {@link CallSwitchEvent}s, so the
 * existing {@code @EventListener}s (ACD, CDR sync, SSE stream) receive Asterisk traffic in
 * exactly the shape they already handle for FreeSWITCH.
 */
@Slf4j
public class AsteriskEventPublisher implements AmiClient.AsteriskEventListener {

    private final AsteriskEventMapper mapper;
    private final ApplicationEventPublisher publisher;

    public AsteriskEventPublisher(AsteriskEventMapper mapper, ApplicationEventPublisher publisher) {
        this.mapper = mapper;
        this.publisher = publisher;
    }

    @Override
    public void onAsteriskEvent(ManagerEvent event) {
        List<CallSwitchEvent> mapped = mapper.map(event);
        for (CallSwitchEvent e : mapped) {
            try {
                publisher.publishEvent(e);
            } catch (RuntimeException ex) {
                log.warn("Publishing mapped event {} failed: {}", e.getEventName(), ex.getMessage());
            }
        }
    }
}
