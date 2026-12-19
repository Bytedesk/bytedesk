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
package com.bytedesk.call.pbx.freeswitch;

import java.util.LinkedHashMap;
import java.util.Map;

import com.bytedesk.call.esl.EslService;
import com.bytedesk.call.pbx.CallPbxProperties;
import com.bytedesk.call.pbx.PbxChannelOperations;
import com.bytedesk.call.pbx.PbxOriginateRequest;

import lombok.RequiredArgsConstructor;

/**
 * FreeSWITCH implementation of {@link PbxChannelOperations}; a thin façade over
 * {@link EslService} that keeps the exact command shapes the ACD used before the
 * abstraction was introduced, so the default provider is behaviourally unchanged.
 * <p>
 * Not a component: it is created by {@code FreeswitchPbxConfig} only when the FreeSWITCH
 * provider is selected and enabled, so it never competes with the Asterisk adapter.
 */
@RequiredArgsConstructor
public class FreeswitchChannelOperations implements PbxChannelOperations {

    private final EslService eslService;

    @Override
    public String provider() {
        return CallPbxProperties.PROVIDER_FREESWITCH;
    }

    @Override
    public Map<String, Object> holdCustomer(String channelId, String holdSound) {
        eslService.uuidSetVar(channelId, "hangup_after_bridge", "true");
        eslService.uuidSetVar(channelId, "continue_on_fail", "true");
        return eslService.uuidBroadcast(channelId, holdSound, "aleg");
    }

    @Override
    public Map<String, Object> stopHold(String channelId) {
        return eslService.uuidBreak(channelId, true);
    }

    @Override
    public Map<String, Object> originateAgentLeg(PbxOriginateRequest request) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("origination_uuid", request.getAgentLegId());
        vars.put("origination_caller_id_name", request.getCallerId());
        vars.put("origination_caller_id_number", request.getCallerId());
        vars.put("effective_caller_id_name", request.getCallerId());
        vars.put("effective_caller_id_number", request.getCallerId());
        vars.put("call_timeout", String.valueOf(request.getRingTimeoutSeconds()));
        vars.put("hangup_after_bridge", String.valueOf(request.isHangupAfterBridge()));
        vars.put("continue_on_fail", String.valueOf(request.isContinueOnFail()));
        vars.putAll(request.getVariables());
        StringBuilder args = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : vars.entrySet()) {
            if (!first) {
                args.append(',');
            }
            args.append(entry.getKey()).append('=').append(entry.getValue());
            first = false;
        }
        args.append("}user/").append(request.getExtensionNumber()).append('@').append(request.getUserContext())
                .append(" &park");
        return eslService.originateRaw(args.toString());
    }

    @Override
    public Map<String, Object> bridge(String channelA, String channelB) {
        return eslService.uuidBridge(channelA, channelB);
    }

    @Override
    public Map<String, Object> hangup(String channelId, String cause) {
        return eslService.uuidKill(channelId, cause);
    }

    @Override
    public Map<String, Object> transfer(String channelId, String destination, String dialplan, String context) {
        return eslService.uuidTransfer(channelId, destination, dialplan, context, null);
    }

    @Override
    public Map<String, Object> setVariable(String channelId, String name, String value) {
        return eslService.uuidSetVar(channelId, name, value);
    }

    @Override
    public boolean isReady() {
        return Boolean.TRUE.equals(eslService.connectionState().get("connected"));
    }
}
