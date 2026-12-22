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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.asteriskjava.manager.event.BridgeEnterEvent;
import org.asteriskjava.manager.event.BridgeLeaveEvent;
import org.asteriskjava.manager.event.DtmfEvent;
import org.asteriskjava.manager.event.HangupEvent;
import org.asteriskjava.manager.event.ManagerEvent;
import org.asteriskjava.manager.event.NewChannelEvent;
import org.asteriskjava.manager.event.NewStateEvent;
import org.asteriskjava.manager.event.OriginateResponseEvent;
import org.asteriskjava.manager.event.VarSetEvent;

import com.bytedesk.call.config.CallSwitchEvent;
import com.bytedesk.call.pbx.PbxEventNames;

import lombok.extern.slf4j.Slf4j;

/**
 * Translates Asterisk Manager API events into the semantic {@link CallSwitchEvent}s the
 * existing listeners (ACD, CDR sync, SSE stream) already understand. Pure and stateful:
 * the only state is the set of channels currently in each bridge, which is required to
 * synthesise a two-party {@code CHANNEL_BRIDGE} from individual {@code BridgeEnter} events,
 * plus the ACD ids each channel was originated for.
 * <p>
 * Identity: {@code Unique-ID} = Asterisk {@code Uniqueid}. Asterisk channel <em>names</em>
 * ({@code PJSIP/6001-00000001}) are kept in {@code Channel} and may change (renames on
 * bridge/transfer); consumers must key on {@code Unique-ID}, never on the name.
 * <p>
 * Agent-leg correlation: the ACD pre-assigns an id for each originate and the adapter sends
 * it as the AMI {@code ActionID}. Asterisk's real {@code Uniqueid} for that leg is whatever
 * it is (the {@code ChannelId} request is only a hint), so the adapter learns the real
 * Uniqueid from {@code OriginateResponse} and binds it in the {@link AsteriskChannelRegistry}.
 * Every event of that leg then carries {@link PbxEventNames#HEADER_ACD_AGENT_LEG_ID} so the
 * ACD can resolve its queue entry even though the Uniqueid differs from the id it chose.
 */
@Slf4j
public class AsteriskEventMapper {

    /** Asterisk channel state description (ChannelStateDesc) that means the leg has been answered. */
    private static final String STATE_UP = "Up";

    /** Prefix of the Originate ActionID the adapter sends; the remainder is the ACD agent-leg id. */
    public static final String ORIGINATE_ACTION_PREFIX = "acd-originate-";

    private final AsteriskChannelRegistry registry;

    private final Map<String, Set<String>> bridgeMembers = new ConcurrentHashMap<>();
    private final Map<String, String> channelNameById = new ConcurrentHashMap<>();
    private final Map<String, String> linkedIdByChannel = new ConcurrentHashMap<>();
    /** Variables set through VarSet, by channel Uniqueid: lets us enrich bridge/hangup events with ACD correlation ids. */
    private final Map<String, Map<String, String>> variablesByChannel = new ConcurrentHashMap<>();
    /** Real Uniqueid → ACD agent-leg id it was originated for (agent legs only). */
    private final Map<String, String> agentLegIdByUnique = new ConcurrentHashMap<>();

    public AsteriskEventMapper() {
        this(null);
    }

    /**
     * @param registry shared registry the adapter reads when issuing AMI actions; when
     *                 {@code null} (unit tests) the mapper only keeps its own state
     */
    public AsteriskEventMapper(AsteriskChannelRegistry registry) {
        this.registry = registry;
    }

    /** ActionID for an ACD agent-leg originate; inverse of {@link #agentLegIdFromActionId(String)}. */
    public static String originateActionId(String agentLegId) {
        return ORIGINATE_ACTION_PREFIX + agentLegId;
    }

    /** Inverse of {@link #originateActionId(String)}; empty for any other ActionID. */
    public static Optional<String> agentLegIdFromActionId(String actionId) {
        if (actionId == null || !actionId.startsWith(ORIGINATE_ACTION_PREFIX)) {
            return Optional.empty();
        }
        String id = actionId.substring(ORIGINATE_ACTION_PREFIX.length());
        return id.isBlank() ? Optional.empty() : Optional.of(id);
    }

    /**
     * Convert one AMI event; returns zero or more semantic events (a single BridgeEnter can
     * yield both a CHANNEL_BRIDGE for the newly joined channel and one for its peer).
     */
    public List<CallSwitchEvent> map(ManagerEvent event) {
        List<CallSwitchEvent> out = new ArrayList<>(2);
        if (event == null) {
            return out;
        }
        try {
            if (event instanceof OriginateResponseEvent e) {
                return mapOriginateResponse(e, out);
            }
            if (event instanceof NewChannelEvent e) {
                remember(e.getUniqueId(), e.getChannel(), e.getLinkedid());
                // Only CHANNEL_CREATE here: a new channel is Down/Ringing, not answered. CHANNEL_ANSWER
                // is emitted solely from Newstate(Up) so the ACD never bridges on a non-answered leg.
                out.add(build(PbxEventNames.CHANNEL_CREATE, e.getUniqueId(), e.getChannel(), e.getCallerIdNum(),
                        null, baseHeaders(e.getChannel(), e.getUniqueId(), e.getCallerIdNum(), e.getCallerIdName(),
                                e.getContext(), e.getExten(), e.getLinkedid())));
                return out;
            }
            if (event instanceof NewStateEvent e) {
                remember(e.getUniqueId(), e.getChannel(), e.getLinkedId());
                if (isAnsweredState(e.getChannelStateDesc())) {
                    Map<String, String> headers = baseHeaders(e.getChannel(), e.getUniqueId(), e.getCallerIdNum(),
                            e.getCallerIdName(), e.getContext(), e.getExten(), e.getLinkedId());
                    headers.put(PbxEventNames.HEADER_ANSWER_STATE, PbxEventNames.ANSWER_STATE_ANSWERED);
                    headers.put(PbxEventNames.HEADER_CALL_STATE, PbxEventNames.CALL_STATE_ACTIVE);
                    enrich(headers, e.getUniqueId());
                    agentLegIdByUnique.computeIfPresent(e.getUniqueId(), (uid, leg) -> {
                        headers.put(PbxEventNames.HEADER_ACD_AGENT_LEG_ID, leg);
                        headers.putIfAbsent("variable_acd_agent_leg_uuid", leg);
                        return leg;
                    });
                    out.add(build(PbxEventNames.CHANNEL_ANSWER, e.getUniqueId(), e.getChannel(), e.getCallerIdNum(),
                            null, headers));
                }
                return out;
            }
            if (event instanceof BridgeEnterEvent e) {
                Set<String> members = bridgeMembers.computeIfAbsent(e.getBridgeUniqueId(), k -> ConcurrentHashMap.newKeySet());
                members.add(e.getUniqueId());
                remember(e.getUniqueId(), e.getChannel(), e.getLinkedId());
                // Emit CHANNEL_BRIDGE for every already-present peer, pairing ids in both directions so
                // either leg's ACD entry can resolve the queue entry.
                for (String peer : members) {
                    if (peer.equals(e.getUniqueId())) {
                        continue;
                    }
                    out.add(bridgeEvent(e.getUniqueId(), peer, e.getBridgeUniqueId()));
                    out.add(bridgeEvent(peer, e.getUniqueId(), e.getBridgeUniqueId()));
                }
                return out;
            }
            if (event instanceof BridgeLeaveEvent e) {
                Set<String> members = bridgeMembers.get(e.getBridgeUniqueId());
                if (members != null) {
                    members.remove(e.getUniqueId());
                }
                return out;
            }
            if (event instanceof HangupEvent e) {
                String causeName = AsteriskHangupCause.nameOf(e.getCause());
                Map<String, String> headers = baseHeaders(e.getChannel(), e.getUniqueId(), e.getCallerIdNum(),
                        e.getCallerIdName(), null, null, e.getLinkedId());
                headers.put(PbxEventNames.HEADER_HANGUP_CAUSE, causeName);
                headers.put("Hangup-Cause-Code", e.getCause() == null ? "" : String.valueOf(e.getCause()));
                headers.put("Hangup-Cause-Text", e.getCauseTxt() == null ? "" : e.getCauseTxt());
                headers.put("Hangup-Cause-Raw", String.valueOf(e.getCause()));
                enrich(headers, e.getUniqueId());
                // The ACD needs the alias on the hangup too, so it can release the queue entry
                // keyed by its own agent-leg id.
                String agentLegId = agentLegIdByUnique.remove(e.getUniqueId());
                if (agentLegId != null) {
                    headers.put(PbxEventNames.HEADER_ACD_AGENT_LEG_ID, agentLegId);
                }
                forget(e.getUniqueId());
                out.add(build(PbxEventNames.CHANNEL_HANGUP, e.getUniqueId(), e.getChannel(), e.getCallerIdNum(),
                        causeName, headers));
                out.add(build(PbxEventNames.CHANNEL_HANGUP_COMPLETE, e.getUniqueId(), e.getChannel(),
                        e.getCallerIdNum(), causeName, headers));
                out.add(build(PbxEventNames.CHANNEL_DESTROY, e.getUniqueId(), e.getChannel(), e.getCallerIdNum(),
                        causeName, headers));
                return out;
            }
            if (event instanceof DtmfEvent e) {
                if (!e.isEnd()) {
                    return out;
                }
                Map<String, String> headers = baseHeaders(e.getChannel(), e.getUniqueId(), null, null, null, null,
                        e.getLinkedId());
                headers.put("DTMF-Digit", e.getDigit());
                enrich(headers, e.getUniqueId());
                out.add(build(PbxEventNames.DTMF, e.getUniqueId(), e.getChannel(), null, null, headers));
                return out;
            }
            if (event instanceof VarSetEvent e) {
                if (e.getUniqueId() != null && e.getVariable() != null) {
                    variablesByChannel.computeIfAbsent(e.getUniqueId(), k -> new ConcurrentHashMap<>())
                            .put(e.getVariable(), e.getValue());
                }
                return out;
            }
        } catch (RuntimeException ex) {
            // A malformed event must never break the stream for the remaining events, but it must
            // not vanish silently either: log it so mapping gaps are visible in production.
            log.warn("AMI event mapping failed for {}: {}", event.getClass().getSimpleName(), ex.toString());
            return out;
        }
        return out;
    }

    /**
     * Async Originate result: the only place the real Uniqueid of an originated leg is
     * learned together with the ActionID we sent. A {@code Failure} response means no
     * channel was created, so nothing is registered and nothing is emitted; the ACD's
     * ring-timeout reconciliation handles the abandoned entry.
     */
    private List<CallSwitchEvent> mapOriginateResponse(OriginateResponseEvent e, List<CallSwitchEvent> out) {
        Optional<String> agentLegId = agentLegIdFromActionId(e.getActionId());
        if (agentLegId.isEmpty()) {
            return out;
        }
        String uniqueId = e.getUniqueId();
        if (uniqueId == null || uniqueId.isBlank()) {
            log.warn("OriginateResponse for {} carries no Uniqueid; response={}", e.getActionId(), e.getResponse());
            return out;
        }
        if (!"Success".equalsIgnoreCase(e.getResponse())) {
            log.info("Asterisk originate failed agentLegId={} uniqueid={} reason={}", agentLegId.get(), uniqueId,
                    e.getReason());
            if (registry != null) {
                registry.forgetAlias(agentLegId.get());
            }
            return out;
        }
        remember(uniqueId, e.getChannel(), null);
        agentLegIdByUnique.put(uniqueId, agentLegId.get());
        if (registry != null) {
            registry.alias(agentLegId.get(), uniqueId);
        }
        Map<String, String> headers = baseHeaders(e.getChannel(), uniqueId, e.getCallerIdNum(), null, e.getContext(),
                e.getExten(), null);
        headers.put(PbxEventNames.HEADER_ACD_AGENT_LEG_ID, agentLegId.get());
        // Mirror the FreeSWITCH variable names the ACD enriches on agent legs, so SSE users and
        // CDR see the same correlation for Asterisk as they do for FreeSWITCH.
        headers.putIfAbsent("variable_acd_agent_leg_uuid", agentLegId.get());
        enrich(headers, uniqueId);
        out.add(build(PbxEventNames.CHANNEL_CREATE, uniqueId, e.getChannel(), e.getCallerIdNum(), null, headers));
        return out;
    }

    /** Forget everything about a channel once it is gone (called by hangup handling/tests). */
    public void forget(String uniqueId) {
        if (uniqueId == null) {
            return;
        }
        channelNameById.remove(uniqueId);
        linkedIdByChannel.remove(uniqueId);
        variablesByChannel.remove(uniqueId);
        bridgeMembers.values().forEach(m -> m.remove(uniqueId));
        if (registry != null) {
            registry.forget(uniqueId);
        }
    }

    public int bridgeCount() {
        return bridgeMembers.size();
    }

    /** The ACD agent-leg id a real Uniqueid was originated for, when known. */
    public Optional<String> agentLegIdOf(String uniqueId) {
        return Optional.ofNullable(agentLegIdByUnique.get(uniqueId));
    }

    /**
     * ConcurrentHashMap rejects null keys/values, and AMI events frequently omit Channel/Linkedid
     * (VarSet, some Newstate). Never let a missing header break mapping for the whole event.
     */
    private void remember(String uniqueId, String channel, String linkedId) {
        if (uniqueId == null) {
            return;
        }
        if (channel != null) {
            channelNameById.put(uniqueId, channel);
            if (registry != null) {
                registry.remember(uniqueId, channel);
            }
        }
        if (linkedId != null) {
            linkedIdByChannel.put(uniqueId, linkedId);
        }
    }

    private CallSwitchEvent bridgeEvent(String uniqueId, String peerId, String bridgeUniqueId) {
        String channel = channelNameById.getOrDefault(uniqueId, "");
        Map<String, String> headers = baseHeaders(channel, uniqueId, null, null, null, null,
                linkedIdByChannel.get(uniqueId));
        headers.put(PbxEventNames.HEADER_OTHER_LEG_UNIQUE_ID, peerId);
        headers.put("Bridge-Uniqueid", bridgeUniqueId);
        headers.put("variable_bridge_uuid", bridgeUniqueId);
        String agentLegId = agentLegIdByUnique.get(uniqueId);
        if (agentLegId != null) {
            headers.put(PbxEventNames.HEADER_ACD_AGENT_LEG_ID, agentLegId);
        }
        enrich(headers, uniqueId);
        return build(PbxEventNames.CHANNEL_BRIDGE, uniqueId, channel, null, null, headers);
    }

    private Map<String, String> baseHeaders(String channel, String uniqueId, String callerIdNum, String callerIdName,
            String context, String exten, String linkedId) {
        Map<String, String> h = new LinkedHashMap<>();
        h.put(PbxEventNames.HEADER_UNIQUE_ID, uniqueId);
        h.put("Channel", channel);
        h.put("Caller-Channel-Name", channel);
        h.put("Uniqueid", uniqueId);
        if (callerIdNum != null) {
            h.put(PbxEventNames.HEADER_CALLER_ID_NUMBER, callerIdNum);
            h.put("Caller-Caller-ID-Number", callerIdNum);
            h.put("Caller-ID-Number", callerIdNum);
            h.put("caller-caller-id-number", callerIdNum);
        }
        if (callerIdName != null) {
            h.put("Caller-Caller-ID-Name", callerIdName);
        }
        if (context != null) {
            h.put("Caller-Context", context);
            h.put("Context", context);
        }
        if (exten != null) {
            h.put(PbxEventNames.HEADER_DESTINATION_NUMBER, exten);
            h.put("Caller-Destination-Number", exten);
            h.put("Exten", exten);
            h.put("caller-destination-number", exten);
        }
        if (linkedId != null) {
            h.put("Linkedid", linkedId);
            h.put("Ami-Linkedid", linkedId);
        }
        // Marker so consumers/debug can tell synthesized Asterisk events from ESL ones.
        h.put("Pbx-Provider", "asterisk");
        return h;
    }

    private void enrich(Map<String, String> headers, String uniqueId) {
        Map<String, String> vars = variablesByChannel.get(uniqueId);
        if (vars == null) {
            return;
        }
        vars.forEach((k, v) -> {
            if (k == null || v == null) {
                return;
            }
            String lower = k.toLowerCase(Locale.ROOT);
            // Mirror the ACD variable names the SSE filter and listeners already look for.
            if (lower.startsWith("acd_") || lower.startsWith("hotline_") || lower.startsWith("bytedesk_")
                    || lower.equals("org_uid")) {
                headers.putIfAbsent(k, v);
                headers.putIfAbsent("variable_" + k, v);
            }
        });
    }

    private boolean isAnsweredState(String desc) {
        return desc != null && STATE_UP.equalsIgnoreCase(desc.trim());
    }

    private static CallSwitchEvent build(String eventName, String uniqueId, String channel, String callerId,
            String cause, Map<String, String> headers) {
        // AMI events routinely omit optional headers (CallerIdNum, Context, Exten, Channel on some
        // events). Map.copyOf rejects null values, so strip them instead of dropping the whole event.
        Map<String, String> safe = new LinkedHashMap<>();
        headers.forEach((k, v) -> {
            if (k != null && v != null) {
                safe.put(k, v);
            }
        });
        return new CallSwitchEvent(eventName, "ami", Map.copyOf(safe), List.of());
    }
}
