package com.bytedesk.call.pbx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.asteriskjava.manager.action.BridgeAction;
import org.asteriskjava.manager.action.HangupAction;
import org.asteriskjava.manager.action.OriginateAction;
import org.asteriskjava.manager.action.RedirectAction;
import org.asteriskjava.manager.action.SetVarAction;
import org.asteriskjava.manager.response.ManagerResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.bytedesk.call.pbx.asterisk.AmiClient;
import com.bytedesk.call.pbx.asterisk.AsteriskChannelOperations;
import com.bytedesk.call.pbx.asterisk.AsteriskChannelRegistry;
import com.bytedesk.call.pbx.asterisk.AsteriskEventMapper;
import com.bytedesk.call.pbx.asterisk.CallAsteriskProperties;

/**
 * The ACD addresses legs by Uniqueid (customer) or by its own agent-leg id (agent), while AMI
 * actions need the channel name. These tests pin that the adapter resolves through the
 * registry and fails explicitly instead of ever sending a raw id to the PBX.
 */
class AsteriskChannelOperationsTest {

    private AmiClient amiClient;
    private AsteriskChannelRegistry registry;
    private AsteriskChannelOperations ops;

    @BeforeEach
    void setUp() throws Exception {
        amiClient = mock(AmiClient.class);
        registry = new AsteriskChannelRegistry();
        ops = new AsteriskChannelOperations(amiClient, new CallAsteriskProperties(), registry);
        when(amiClient.send(any(), anyLong())).thenReturn(success());
    }

    @Test
    void bridgeResolvesBothLegsToChannelNamesBeforeSending() throws Exception {
        registry.remember("1734500000.17", "PJSIP/6001-00000001");
        registry.remember("1734500000.42", "PJSIP/6002-00000002");

        Map<String, Object> result = ops.bridge("1734500000.17", "1734500000.42");

        assertThat(result).containsEntry("ok", true).containsEntry("provider", "asterisk");
        ArgumentCaptor<BridgeAction> cap = ArgumentCaptor.forClass(BridgeAction.class);
        verify(amiClient).send(cap.capture(), anyLong());
        assertThat(cap.getValue().getChannel1()).isEqualTo("PJSIP/6001-00000001");
        assertThat(cap.getValue().getChannel2()).isEqualTo("PJSIP/6002-00000002");
    }

    @Test
    void bridgeWithUnknownLegFailsExplicitlyAndNeverReachesThePbx() throws Exception {
        registry.remember("1734500000.17", "PJSIP/6001-00000001");

        Map<String, Object> result = ops.bridge("1734500000.17", "not-a-known-id");

        assertThat(result).containsEntry("ok", false).containsEntry("unresolvable", true);
        assertThat(result.get("replyText").toString()).contains("not-a-known-id");
        verify(amiClient, never()).send(any(), anyLong());
    }

    @Test
    void agentLegIsAddressableByAcdIdOnceOriginateResponseBoundIt() throws Exception {
        registry.remember("1734500000.42", "PJSIP/6002-00000002");
        registry.alias("agent-leg-1", "1734500000.42");

        ops.bridge("cust-uniqueid-needs-name-too", "agent-leg-1"); // first leg unknown -> fails
        registry.remember("cust-uniqueid-needs-name-too", "PJSIP/6001-00000001");
        ops.bridge("cust-uniqueid-needs-name-too", "agent-leg-1");

        ArgumentCaptor<BridgeAction> cap = ArgumentCaptor.forClass(BridgeAction.class);
        verify(amiClient).send(cap.capture(), anyLong());
        assertThat(cap.getValue().getChannel2()).isEqualTo("PJSIP/6002-00000002");
    }

    @Test
    void hangupUsesResolvedNameAndMappedCause() throws Exception {
        registry.remember("1734500000.42", "PJSIP/6002-00000002");

        Map<String, Object> result = ops.hangup("1734500000.42", "NO_ANSWER");

        assertThat(result).containsEntry("ok", true);
        ArgumentCaptor<HangupAction> cap = ArgumentCaptor.forClass(HangupAction.class);
        verify(amiClient).send(cap.capture(), anyLong());
        assertThat(cap.getValue().getChannel()).isEqualTo("PJSIP/6002-00000002");
        assertThat(cap.getValue().getCause()).isEqualTo(19);
    }

    @Test
    void hangupOfVanishedChannelIsACleanNoOpNotAnUnknownOutcome() throws Exception {
        Map<String, Object> result = ops.hangup("already-gone", "NORMAL_CLEARING");

        assertThat(result).containsEntry("ok", true).containsEntry("noop", true)
                .doesNotContainKey("unknownOutcome");
        verify(amiClient, never()).send(any(), anyLong());
    }

    @Test
    void transferAndSetVarFailWhenChannelUnknown() throws Exception {
        assertThat(ops.transfer("x", "leave_msg_dispatcher", "XML", "default"))
                .containsEntry("ok", false).containsEntry("unresolvable", true);
        assertThat(ops.setVariable("x", "org_uid", "org-1"))
                .containsEntry("ok", false).containsEntry("unresolvable", true);
        verify(amiClient, never()).send(any(), anyLong());
    }

    @Test
    void transferResolvesNameAndDefaultsContextFromProperties() throws Exception {
        registry.remember("x", "PJSIP/6001-00000001");

        ops.transfer("x", "leave_msg_dispatcher", "XML", null);

        ArgumentCaptor<RedirectAction> cap = ArgumentCaptor.forClass(RedirectAction.class);
        verify(amiClient).send(cap.capture(), anyLong());
        assertThat(cap.getValue().getChannel()).isEqualTo("PJSIP/6001-00000001");
        assertThat(cap.getValue().getContext()).isEqualTo("default");
    }

    @Test
    void originateCarriesAcdAgentLegIdAsActionIdNotOnlyAsChannelIdHint() throws Exception {
        Map<String, Object> result = ops.originateAgentLeg(PbxOriginateRequest.builder()
                .agentLegId("agent-leg-7").extensionNumber("6002").userContext("default")
                .callerId("6001").ringTimeoutSeconds(20).hangupAfterBridge(true).continueOnFail(true)
                .variables(Map.of("acd_queue_entry_uid", "entry-1")).build());

        assertThat(result).containsEntry("ok", true);
        ArgumentCaptor<OriginateAction> cap = ArgumentCaptor.forClass(OriginateAction.class);
        verify(amiClient).send(cap.capture(), anyLong());
        OriginateAction sent = cap.getValue();
        assertThat(sent.getChannel()).isEqualTo("PJSIP/6002");
        assertThat(sent.getContext()).isEqualTo("bytedesk-acd");
        assertThat(sent.getExten()).isEqualTo("agent-park");
        assertThat(sent.getAsync()).isTrue();
        assertThat(sent.getChannelId()).isEqualTo("agent-leg-7");
        assertThat(sent.getActionId()).isEqualTo(AsteriskEventMapper.originateActionId("agent-leg-7"));
        assertThat(AsteriskEventMapper.agentLegIdFromActionId(sent.getActionId())).contains("agent-leg-7");
        assertThat(sent.getVariables()).containsEntry("acd_queue_entry_uid", "entry-1")
                .containsEntry("bytedesk_acd_role", "agent");
    }

    @Test
    void holdCustomerNeverSendsAmiBecauseAgiParksTheChannel() throws Exception {
        registry.remember("1734500000.17", "PJSIP/6001-00000001");

        Map<String, Object> withSound = ops.holdCustomer("1734500000.17", "local_stream://moh");
        Map<String, Object> unknown = ops.holdCustomer("not-bound-yet", "local_stream://moh");

        assertThat(withSound).containsEntry("ok", true);
        assertThat(unknown).containsEntry("ok", true);
        // No Redirect may be issued while the channel is inside its AGI session.
        verify(amiClient, never()).send(argThat(a -> a instanceof RedirectAction), anyLong());
        // Only the informational hold-sound variable, and only for a resolvable channel.
        verify(amiClient).send(argThat(a -> a instanceof SetVarAction
                && "BYTEDESK_HOLD_SOUND".equals(((SetVarAction) a).getVariable())), anyLong());
    }

    @Test
    void amiTimeoutIsReportedAsUnknownOutcomeNeverAsCleanFailure() throws Exception {
        registry.remember("1734500000.17", "PJSIP/6001-00000001");
        when(amiClient.send(any(), anyLong())).thenThrow(new java.io.IOException("read timed out"));

        Map<String, Object> result = ops.bridge("1734500000.17", "1734500000.17");

        assertThat(result).containsEntry("ok", false).containsEntry("unknownOutcome", true);
    }

    @Test
    void amiErrorResponseIsFailureWithoutUnknownOutcome() throws Exception {
        registry.remember("1734500000.17", "PJSIP/6001-00000001");
        ManagerResponse err = new ManagerResponse();
        err.setResponse("Error");
        err.setMessage("Channel does not exist");
        err.setActionId("x");
        when(amiClient.send(any(), anyLong())).thenReturn(err);

        Map<String, Object> result = ops.hangup("1734500000.17", null);

        assertThat(result).containsEntry("ok", false).containsEntry("unknownOutcome", false);
        assertThat(result.get("replyText").toString()).contains("Channel does not exist");
    }

    private static ManagerResponse success() {
        ManagerResponse r = new ManagerResponse();
        r.setResponse("Success");
        r.setMessage("Originate successfully queued");
        r.setActionId("a");
        return r;
    }
}
