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
 * Not a component; created by {@code AsteriskPbxConfig}.
 */
@Slf4j
public class AsteriskChannelOperations implements PbxChannelOperations {

    private final AmiClient amiClient;
    private final CallAsteriskProperties properties;

    public AsteriskChannelOperations(AmiClient amiClient, CallAsteriskProperties properties) {
        this.amiClient = amiClient;
        this.properties = properties;
    }

    @Override
    public String provider() {
        return CallPbxProperties.PROVIDER_ASTERISK;
    }

    @Override
    public Map<String, Object> holdCustomer(String channelId, String holdSound) {
        // P0: the community image ships no MOH classes, so the hold extension must use a silent
        // Wait and only play MOH when the class exists. holdSound is recorded for later use but
        // never required: a missing MOH class must not drop the caller.
        Map<String, Object> result = redirect(channelId, properties.getAgi().getParkContext(),
                properties.getAgi().getCustomerParkExten());
        if (Boolean.TRUE.equals(result.get("ok")) && holdSound != null && !holdSound.isBlank()) {
            setVariable(channelId, "BYTEDESK_HOLD_SOUND", holdSound);
        }
        return result;
    }

    @Override
    public Map<String, Object> stopHold(String channelId) {
        // Nothing to stop: the bridge action moves the channel out of MOH.
        return PbxChannelOperations.ok("asterisk: hold released on bridge");
    }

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
        Map<String, String> vars = new LinkedHashMap<>(request.getVariables());
        vars.put("hangup_after_bridge", String.valueOf(request.isHangupAfterBridge()));
        vars.put("continue_on_fail", String.valueOf(request.isContinueOnFail()));
        vars.put("bytedesk_acd_role", "agent");
        a.setVariables(vars);
        return send("Originate", a, 5000L);
    }

    @Override
    public Map<String, Object> bridge(String channelA, String channelB) {
        BridgeAction a = new BridgeAction(channelA, channelB);
        a.setActionId("bridge-" + System.nanoTime());
        return send("Bridge", a, 10000L);
    }

    @Override
    public Map<String, Object> hangup(String channelId, String cause) {
        HangupAction a = new HangupAction(channelId);
        int code = AsteriskHangupCause.codeOf(cause);
        if (code >= 0) {
            a.setCause(code);
        }
        a.setActionId("hangup-" + System.nanoTime());
        return send("Hangup", a, 5000L);
    }

    @Override
    public Map<String, Object> transfer(String channelId, String destination, String dialplan, String context) {
        RedirectAction a = new RedirectAction();
        a.setChannel(channelId);
        a.setContext(context == null ? properties.getDialplan().getContextLeaveMessage() : context);
        a.setExten(destination);
        a.setPriority(1);
        a.setActionId("transfer-" + System.nanoTime());
        return send("Redirect", a, 5000L);
    }

    @Override
    public Map<String, Object> setVariable(String channelId, String name, String value) {
        SetVarAction a = new SetVarAction();
        a.setChannel(channelId);
        a.setVariable(name);
        a.setValue(value);
        a.setActionId("setvar-" + System.nanoTime());
        return send("SetVar", a, 5000L);
    }

    @Override
    public boolean isReady() {
        return amiClient.isAuthenticated();
    }

    private Map<String, Object> redirect(String channelId, String context, String exten) {
        RedirectAction a = new RedirectAction();
        a.setChannel(channelId);
        a.setContext(context);
        a.setExten(exten);
        a.setPriority(1);
        a.setActionId("redirect-" + System.nanoTime());
        return send("Redirect", a, 5000L);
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
