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

import lombok.Builder;
import lombok.Getter;

/**
 * An inbound call handed to the ACD by the FastAGI entry (the Asterisk counterpart of the
 * FreeSWITCH HTTAPI {@code /visitor/api/v1/acd/queue} callback).
 */
@Getter
@Builder
public class AgiInboundCall {

    /** Asterisk Uniqueid of the customer channel; becomes the ACD {@code customerUuid}. */
    private final String uniqueId;

    /** Channel name at AGI start, e.g. {@code PJSIP/6001-00000001}. */
    private final String channel;

    private final String callerIdNumber;

    private final String callerIdName;

    /** Dialplan exten the call dialed (the hotline/DID). */
    private final String destinationNumber;

    /** Dialplan context the call arrived in. */
    private final String context;

    /** Inbound trunk/endpoint tech+name if available ({@code PJSIP/trunk}), else null. */
    private final String trunk;
}
