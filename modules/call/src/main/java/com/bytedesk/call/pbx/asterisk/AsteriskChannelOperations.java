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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.asteriskjava.manager.action.BridgeAction;
import org.asteriskjava.manager.action.HangupAction;
import org.asteriskjava.manager.action.OriginateAction;
import org.asteriskjava.manager.action.RedirectAction;
import org.asteriskjava.manager.action.SetVarAction;
import org.asteriskjava.manager.action.StatusAction;
import org.asteriskjava.manager.ResponseEvents;
import org.asteriskjava.manager.event.ResponseEvent;
import org.asteriskjava.manager.event.StatusEvent;
import org.asteriskjava.manager.response.ManagerResponse;

import com.bytedesk.call.pbx.CallPbxProperties;
import com.bytedesk.call.pbx.PbxChannelOperations;
import com.bytedesk.call.pbx.PbxOriginateRequest;

import lombok.extern.slf4j.Slf4j;

/**
 * Asterisk implementation of {@link PbxChannelOperations} over AMI.
 * <p>
 * Every operation maps a "Success" AMI response to {@code ok=true} and anything else
 * (error response, timeout, not connected) to {@code ok=false} with the AMI message.
 * A timeout is reported as an <em>unknown</em> outcome (never retried here).
 * <p>
 * Identity: the ACD addresses legs by Asterisk {@code Uniqueid} (customer leg) or by the
 * agent-leg id it pre-assigned (agent leg). AMI actions need the channel <em>name</em>, so
 * every action first resolves the id through {@link AsteriskChannelRegistry}; an unknown id
 * fails explicitly with {@code unresolvable=true} rather than sending a raw id and hoping
 * the PBX happens to accept it.
 * Not a component; created by {@code AsteriskPbxConfig}.
 */
@Slf4j
public class AsteriskChannelOperations implements PbxChannelOperations {

    private final AmiClient amiClient;
    private final CallAsteriskProperties properties;
    private final AsteriskChannelRegistry registry;

    public AsteriskChannelOperations(AmiClient amiClient, CallAsteriskProperties properties,
            AsteriskChannelRegistry registry) {
        this.amiClient = amiClient;
        this.properties = properties;
        this.registry = registry;
    }

    @Override
    public String provider() {
        return CallPbxProperties.PROVIDER_ASTERISK;
    }

    /**
     * The customer leg is parked by the FastAGI script ({@code setContext/setExtension} to
     * the park extension) before the ACD sees it, so no AMI command is needed here and none
     * must be sent: the channel is still inside its AGI session at this point and a Redirect
     * would either be rejected or undo the park. The hold sound is recorded on the channel
     * for later use only when the channel is already resolvable; the park dialplan itself
     * falls back to silent waiting when the MOH class is missing, so a missing class never
     * drops the caller.
     */
    @Override
    public Map<String, Object> holdCustomer(String channelId, String holdSound) {
        if (holdSound == null || holdSound.isBlank() || !registry.knows(channelId)) {
            return PbxChannelOperations.ok("asterisk: customer parked by FastAGI dialplan");
        }
        Map<String, Object> result = setVariable(channelId, "BYTEDESK_HOLD_SOUND", holdSound);
        if (!Boolean.TRUE.equals(result.get("ok"))) {
            // The variable is informational only; parking already succeeded via the dialplan.
            return PbxChannelOperations.ok("asterisk: customer parked by FastAGI dialplan (hold sound var skipped)");
        }
        return result;
    }

    @Override
    public Map<String, Object> stopHold(String channelId) {
        // Nothing to stop: the bridge action moves the channel out of MOH.
        return PbxChannelOperations.ok("asterisk: hold released on bridge");
    }

    /**
     * Originates {@code <tech>/<extension>} into the agent park extension. The ACD agent-leg
     * id travels as the AMI {@code ActionID} (not as {@code ChannelId}, which Asterisk treats
     * only as a hint); the real Uniqueid is learned from {@code OriginateResponse} and bound
     * to that id by the mapper.
     */
    @Override
    public Map<String, Object> originateAgentLeg(PbxOriginateRequest request) {
        OriginateAction a = new OriginateAction();
        a.setChannel(properties.getDialplan().getChannelTech() + "/" + request.getExtensionNumber());
        a.setContext(properties.getAgi().getParkContext());
        a.setExten(properties.getAgi().getAgentParkExten());
        a.setPriority(1);
        a.setAsync(true);
        a.setCallerId(request.getCallerId());
        a.setChannelId(request.getAgentLegId());
        a.setTimeout((long) request.getRingTimeoutSeconds() * 1000L);
        a.setActionId(AsteriskEventMapper.originateActionId(request.getAgentLegId()));
        Map<String, String> vars = new LinkedHashMap<>(request.getVariables());
        vars.put("hangup_after_bridge", String.valueOf(request.isHangupAfterBridge()));
        vars.put("continue_on_fail", String.valueOf(request.isContinueOnFail()));
        vars.put("bytedesk_acd_role", "agent");
        a.setVariables(vars);
        return send("Originate", a, 5000L);
    }

    @Override
    public Map<String, Object> bridge(String channelA, String channelB) {
        Optional<String> a = registry.resolveChannel(channelA);
        Optional<String> b = registry.resolveChannel(channelB);
        if (a.isEmpty() || b.isEmpty()) {
            return unresolvable("Bridge", channelA, a.isEmpty(), channelB, b.isEmpty());
        }
        BridgeAction action = new BridgeAction(a.get(), b.get());
        action.setActionId("bridge-" + System.nanoTime());
        return send("Bridge", action, 10000L);
    }

    @Override
    public Map<String, Object> hangup(String channelId, String cause) {
        Optional<String> channel = registry.resolveChannel(channelId);
        if (channel.isEmpty()) {
            // A leg that is already gone needs no hangup; report it as a clean no-op rather than
            // an unknown outcome so the ACD does not treat a finished call as a PBX failure.
            return Map.of("ok", true, "replyText", "asterisk Hangup: channel already gone " + channelId,
                    "noop", true, "provider", provider());
        }
        HangupAction a = new HangupAction(channel.get());
        int code = AsteriskHangupCause.codeOf(cause);
        if (code >= 0) {
            a.setCause(code);
        }
        a.setActionId("hangup-" + System.nanoTime());
        return send("Hangup", a, 5000L);
    }

    @Override
    public Map<String, Object> transfer(String channelId, String destination, String dialplan, String context) {
        Optional<String> channel = registry.resolveChannel(channelId);
        if (channel.isEmpty()) {
            return unresolvable("Redirect", channelId, true, null, false);
        }
        RedirectAction a = new RedirectAction();
        a.setChannel(channel.get());
        a.setContext(context == null ? properties.getDialplan().getContextLeaveMessage() : context);
        a.setExten(destination);
        a.setPriority(1);
        a.setActionId("transfer-" + System.nanoTime());
        return send("Redirect", a, 5000L);
    }

    @Override
    public Map<String, Object> setVariable(String channelId, String name, String value) {
        Optional<String> channel = registry.resolveChannel(channelId);
        if (channel.isEmpty()) {
            return unresolvable("SetVar", channelId, true, null, false);
        }
        SetVarAction a = new SetVarAction();
        a.setChannel(channel.get());
        a.setVariable(name);
        a.setValue(value);
        a.setActionId("setvar-" + System.nanoTime());
        return send("SetVar", a, 5000L);
    }

    @Override
    public boolean isReady() {
        return amiClient.isAuthenticated();
    }

    private Map<String, Object> unresolvable(String action, String idA, boolean missingA, String idB,
            boolean missingB) {
        StringBuilder sb = new StringBuilder("asterisk ").append(action)
                .append(": channel not resolvable for id");
        if (missingA) {
            sb.append(' ').append(idA);
        }
        if (missingB) {
            sb.append(' ').append(idB);
        }
        Map<String, Object> out = new LinkedHashMap<>(PbxChannelOperations.failure(sb.toString()));
        out.put("unresolvable", true);
        return out;
    }

    private Map<String, Object> send(String name, org.asteriskjava.manager.action.ManagerAction action, long timeoutMs) {
        try {
            ManagerResponse r = amiClient.send(action, timeoutMs);
            if (r == null) {
                return PbxChannelOperations.failure("asterisk " + name + ": empty response (outcome unknown)");
            }
            boolean ok = "Success".equalsIgnoreCase(r.getResponse());
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("ok", ok);
            out.put("replyText", name + " " + r.getResponse() + (r.getMessage() == null ? "" : " " + r.getMessage()));
            out.put("response", r.getResponse());
            out.put("message", r.getMessage());
            out.put("actionId", r.getActionId());
            out.put("uniqueId", r.getUniqueId());
            out.put("provider", provider());
            if (!ok) {
                out.put("unknownOutcome", r.getResponse() == null);
            }
            return out;
        } catch (IllegalStateException notConnected) {
            return PbxChannelOperations.failure("asterisk " + name + ": AMI not connected");
        } catch (Exception ex) {
            // Timeout/IO: the action may or may not have been executed; never report a clean failure.
            Map<String, Object> out = new LinkedHashMap<>(PbxChannelOperations.failure(
                    "asterisk " + name + ": " + ex.getClass().getSimpleName() + " " + ex.getMessage()));
            out.put("unknownOutcome", true);
            return out;
        }
    }

    /** Currently active channel names (AMI {@code Status}), for reconciliation after reconnect. */
    public List<String> activeChannels() {
        try {
            ResponseEvents re = amiClient.sendEventGenerating(new StatusAction(), 5000L);
            List<String> channels = new java.util.ArrayList<>();
            if (re != null && re.getEvents() != null) {
                for (ResponseEvent e : re.getEvents()) {
                    if (e instanceof StatusEvent s && s.getChannel() != null) {
                        channels.add(s.getChannel());
                    }
                }
            }
            return channels;
        } catch (Exception ex) {
            log.warn("AMI Status query failed: {}", ex.getMessage());
            return List.of();
        }
    }
}
