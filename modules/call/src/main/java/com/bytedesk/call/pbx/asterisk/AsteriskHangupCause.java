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

import java.util.HashMap;
import java.util.Map;

/**
 * Asterisk hangup cause codes → names, per the official "Hangup Cause Mappings"
 * table (ISDN/Q.931 cause codes). Raw codes are always preserved alongside the
 * mapped name; unknown codes map to {@link #UNKNOWN} and are never silently
 * reported as a normal clearing.
 * <p>
 * Note the well-known pitfall: 16 is NORMAL_CLEARING (not 17), 17 is USER_BUSY,
 * 18 NO_USER_RESPONSE, 19 NO_ANSWER, 21 CALL_REJECTED.
 */
public final class AsteriskHangupCause {

    public static final String UNKNOWN = "UNKNOWN";

    private static final Map<Integer, String> BY_CODE = new HashMap<>();
    private static final Map<String, Integer> BY_NAME = new HashMap<>();

    static {
        define(0, "NOT_DEFINED");
        define(1, "UNALLOCATED_NUMBER");
        define(2, "NO_ROUTE_TRANSIT_NET");
        define(3, "NO_ROUTE_DESTINATION");
        define(4, "CHANNEL_UNACCEPTABLE");
        define(5, "CALL_REJECTED");
        define(6, "NUMBER_CHANGED");
        define(7, "REDIRECTION_TO_NEW_DESTINATION");
        define(8, "EXCHANGE_ROUTING_ERROR");
        define(9, "NORMAL_CLEARING"); // Asterisk maps 9 to NORMAL_CLEARING per its table
        define(10, "NORMAL_UNSPECIFIED");
        define(11, "NORMAL_CIRCUIT_CONGESTION");
        define(12, "NETWORK_OUT_OF_ORDER");
        define(13, "NORMAL_TEMPORARY_FAILURE");
        define(14, "NORMAL_UNSPECIFIED");
        define(15, "CALL_REJECTED");
        define(16, "NORMAL_CLEARING");
        define(17, "USER_BUSY");
        define(18, "NO_USER_RESPONSE");
        define(19, "NO_ANSWER");
        define(20, "SUBSCRIBER_ABSENT");
        define(21, "CALL_REJECTED");
        define(22, "NUMBER_CHANGED");
        define(23, "REDIRECTION_TO_NEW_DESTINATION");
        define(27, "DESTINATION_OUT_OF_ORDER");
        define(28, "INVALID_NUMBER_FORMAT");
        define(29, "FACILITY_REJECTED");
        define(30, "RESPONSE_TO_STATUS_ENQUIRY");
        define(31, "NORMAL_UNSPECIFIED");
        define(34, "NO_CIRCUIT_AVAILABLE");
        define(38, "NETWORK_OUT_OF_ORDER");
        define(41, "TEMPORARY_FAILURE");
        define(42, "SWITCHING_EQUIPMENT_CONGESTION");
        define(43, "ACCESS_INFO_DISCARDED");
        define(44, "REQUESTED_CHANNEL_NOT_AVAILABLE");
        define(45, "PRE_EMPTED");
        define(50, "FACILITY_NOT_SUBSCRIBED");
        define(52, "OUTGOING_CALL_BARRED");
        define(57, "BEARER_CAPABILITY_NOT_AUTHORIZED");
        define(58, "BEARER_CAPABILITY_NOT_AVAILABLE");
        define(65, "BEARER_CAPABILITY_NOT_IMPLEMENTED");
        define(66, "CHANNEL_NOT_IMPLEMENTED");
        define(69, "FACILITY_NOT_IMPLEMENTED");
        define(79, "SERVICE_NOT_AVAILABLE");
        define(87, "USER_NOT_REGISTERED");
        define(88, "INCOMPATIBLE_DESTINATION");
        define(95, "INVALID_MSG_UNSPECIFIED");
        define(96, "MANDATORY_IE_MISSING");
        define(97, "MESSAGE_TYPE_NONEXISTENT");
        define(99, "INFO_ELEMENT_NONEXISTENT");
        define(100, "INVALID_MESSAGE");
        define(101, "CALL_REJECTED");
        define(102, "RECOVERY_ON_TIMER_EXPIRE");
        define(111, "PROTOCOL_ERROR");
        define(127, "INTERWORKING_UNSPECIFIED");
    }

    private AsteriskHangupCause() {
    }

    private static void define(int code, String name) {
        // First definition wins for the canonical name of a code (some codes legitimately map to
        // more than one ISDN name; Asterisk's own table is the authority and is fixed above).
        BY_CODE.putIfAbsent(code, name);
        BY_NAME.putIfAbsent(name, code);
    }

    /** Map a numeric AMI {@code Cause} to a canonical name; unknown → {@link #UNKNOWN}. */
    public static String nameOf(Integer code) {
        if (code == null) {
            return UNKNOWN;
        }
        return BY_CODE.getOrDefault(code, UNKNOWN);
    }

    /** Parse a {@code Cause} header that may be a number or a name. */
    public static String nameOf(String cause) {
        if (cause == null || cause.isBlank()) {
            return UNKNOWN;
        }
        String trimmed = cause.trim();
        if (trimmed.chars().allMatch(Character::isDigit)) {
            try {
                return nameOf(Integer.valueOf(trimmed));
            } catch (NumberFormatException ex) {
                return UNKNOWN;
            }
        }
        String upper = trimmed.toUpperCase(java.util.Locale.ROOT);
        return BY_NAME.containsKey(upper) ? upper : UNKNOWN;
    }

    /** Canonical numeric code for a name, or -1 when unknown. */
    public static int codeOf(String name) {
        if (name == null) {
            return -1;
        }
        return BY_NAME.getOrDefault(name.trim().toUpperCase(java.util.Locale.ROOT), -1);
    }
}
