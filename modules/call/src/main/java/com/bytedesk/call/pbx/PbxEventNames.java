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

/**
 * Event-name contract between PBX adapters and the ACD/domain listeners.
 * <p>
 * Adapters publish {@link com.bytedesk.call.config.CallSwitchEvent}s whose
 * {@code eventName} is one of these semantic names, so {@code AcdService},
 * {@code CdrEslSyncService} and the other listeners keep working unchanged.
 * The names are deliberately identical to the FreeSWITCH event names already
 * used across the code base; an Asterisk adapter must <em>synthesize</em> them
 * from AMI events rather than forwarding raw AMI event names.
 */
public final class PbxEventNames {

    public static final String CHANNEL_CREATE = "CHANNEL_CREATE";
    public static final String CHANNEL_ANSWER = "CHANNEL_ANSWER";
    public static final String CHANNEL_BRIDGE = "CHANNEL_BRIDGE";
    public static final String CHANNEL_HANGUP = "CHANNEL_HANGUP";
    public static final String CHANNEL_HANGUP_COMPLETE = "CHANNEL_HANGUP_COMPLETE";
    public static final String CHANNEL_DESTROY = "CHANNEL_DESTROY";
    public static final String DTMF = "DTMF";

    /** Header keys (consumers read them case-insensitively via lower-casing). */
    public static final String HEADER_UNIQUE_ID = "Unique-ID";
    public static final String HEADER_OTHER_LEG_UNIQUE_ID = "Other-Leg-Unique-ID";
    public static final String HEADER_ANSWER_STATE = "Answer-State";
    public static final String HEADER_CALL_STATE = "Channel-Call-State";
    public static final String HEADER_HANGUP_CAUSE = "Hangup-Cause";
    public static final String HEADER_CALLER_ID_NUMBER = "Caller-Caller-ID-Number";
    public static final String HEADER_DESTINATION_NUMBER = "Caller-Destination-Number";
    /**
     * ACD-owned agent-leg id a channel was originated for. Asterisk's real {@code Uniqueid}
     * may differ from the id the ACD pre-assigned, so the adapter carries the ACD id on the
     * events of that leg; the ACD falls back to it when the Uniqueid is not a known key.
     * FreeSWITCH events never carry this header.
     */
    public static final String HEADER_ACD_AGENT_LEG_ID = "acd_agent_leg_id";

    /** Value for {@link #HEADER_ANSWER_STATE} when the leg has been answered. */
    public static final String ANSWER_STATE_ANSWERED = "answered";

    /** Value for {@link #HEADER_CALL_STATE} used by the ACD to detect an active (answered) call. */
    public static final String CALL_STATE_ACTIVE = "ACTIVE";

    private PbxEventNames() {
    }
}
