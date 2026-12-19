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
package com.bytedesk.call.pbx.asterisk.agi;

/**
 * Resolves an inbound Asterisk call to the tenant/queue that must handle it, and enqueues it.
 * <p>
 * Implemented in {@code enterprise/call} so {@code modules/call} keeps no dependency on the
 * higher-level ACD. The mapping MUST come from trusted configuration (trunk/DID → org+queue),
 * never from caller-supplied data: the FastAGI entry rejects calls it cannot map instead of
 * falling back to a default tenant.
 */
public interface AgiInboundHandler {

    enum Outcome {
        /** Enqueued; the AGI session returns and the ACD drives the channel from here. */
        QUEUED,
        /** No trusted mapping for this trunk/DID; the call is rejected (hangup). */
        UNMAPPED,
        /** Mapped but no agent/queue capacity right now; caller hears the unavailable prompt. */
        UNAVAILABLE,
        /** Internal failure; caller must not be silently dropped into a default tenant. */
        FAILED
    }

    /**
     * Validate and enqueue the call. Must return quickly; the ACD continues asynchronously via
     * AMI (originate agent leg, bridge on answer) exactly as it does for FreeSWITCH.
     */
    Outcome handle(AgiInboundCall call);
}
