package com.bytedesk.call.pbx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bytedesk.call.esl.EslService;
import com.bytedesk.call.pbx.freeswitch.FreeswitchChannelOperations;

/**
 * Pins the FreeSWITCH adapter to the exact ESL commands the ACD issued before the
 * abstraction existed, so the default provider is behaviourally unchanged.
 */
class FreeswitchChannelOperationsTest {

    private EslService esl;
    private FreeswitchChannelOperations ops;

    @BeforeEach
    void setUp() {
        esl = mock(EslService.class);
        when(esl.uuidSetVar(anyString(), anyString(), anyString())).thenReturn(Map.of("ok", true));
        when(esl.uuidBroadcast(anyString(), anyString(), anyString())).thenReturn(Map.of("ok", true));
        when(esl.originateRaw(anyString())).thenReturn(Map.of("ok", true));
        ops = new FreeswitchChannelOperations(esl);
    }

    @Test
    void holdCustomerSetsBridgeVarsAndBroadcastsMohToAleg() {
        ops.holdCustomer("cust-1", "local_stream://moh");

        verify(esl).uuidSetVar("cust-1", "hangup_after_bridge", "true");
        verify(esl).uuidSetVar("cust-1", "continue_on_fail", "true");
        verify(esl).uuidBroadcast("cust-1", "local_stream://moh", "aleg");
    }

    @Test
    void originateAgentLegBuildsLegacyOriginateStringWithPark() {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("acd_customer_uuid", "cust-1");
        vars.put("acd_agent_extension", "1002");

        ops.originateAgentLeg(PbxOriginateRequest.builder()
                .agentLegId("leg-1").extensionNumber("1002").userContext("default").callerId("6001")
                .ringTimeoutSeconds(20).hangupAfterBridge(true).continueOnFail(true).variables(vars).build());

        verify(esl).originateRaw("{origination_uuid=leg-1,origination_caller_id_name=6001,"
                + "origination_caller_id_number=6001,effective_caller_id_name=6001,effective_caller_id_number=6001,"
                + "call_timeout=20,hangup_after_bridge=true,continue_on_fail=true,"
                + "acd_customer_uuid=cust-1,acd_agent_extension=1002}user/1002@default &park");
    }

    @Test
    void bridgeHangupTransferSetVarDelegateToLegacyUuidCommands() {
        ops.bridge("a", "b");
        verify(esl).uuidBridge("a", "b");
        ops.hangup("a", "NO_ANSWER");
        verify(esl).uuidKill("a", "NO_ANSWER");
        ops.transfer("a", "leave_msg_dispatcher", "XML", "default");
        verify(esl).uuidTransfer(eq("a"), eq("leave_msg_dispatcher"), eq("XML"), eq("default"), eq(null));
        ops.setVariable("a", "org_uid", "o1");
        verify(esl).uuidSetVar("a", "org_uid", "o1");
        ops.stopHold("a");
        verify(esl).uuidBreak("a", true);
    }

    @Test
    void readinessReflectsEslConnectionState() {
        when(esl.connectionState()).thenReturn(Map.of("connected", true));
        assertThat(ops.isReady()).isTrue();
        when(esl.connectionState()).thenReturn(Map.of("connected", false));
        assertThat(ops.isReady()).isFalse();
    }

    @Test
    void providerIdIsFreeSwitch() {
        assertThat(ops.provider()).isEqualTo("freeswitch");
    }
}
