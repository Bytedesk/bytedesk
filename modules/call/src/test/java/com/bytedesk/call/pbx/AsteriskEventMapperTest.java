package com.bytedesk.call.pbx;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.asteriskjava.manager.event.BridgeEnterEvent;
import org.asteriskjava.manager.event.BridgeLeaveEvent;
import org.asteriskjava.manager.event.HangupEvent;
import org.asteriskjava.manager.event.ManagerEvent;
import org.asteriskjava.manager.event.NewChannelEvent;
import org.asteriskjava.manager.event.NewStateEvent;
import org.asteriskjava.manager.event.OriginateResponseEvent;
import org.asteriskjava.manager.event.VarSetEvent;
import org.junit.jupiter.api.Test;

import com.bytedesk.call.config.CallSwitchEvent;
import com.bytedesk.call.pbx.asterisk.AsteriskChannelRegistry;
import com.bytedesk.call.pbx.asterisk.AsteriskEventMapper;
import com.bytedesk.call.pbx.asterisk.AsteriskHangupCause;

/**
 * Mirrors the event sequences captured from a real Asterisk 24.0.0 in P0
 * (see session P0-VALIDATION-RECORD): NewChannel → NewState(Up) → BridgeEnter×2 →
 * HangupRequest → Hangup(Cause=16).
 */
class AsteriskEventMapperTest {

    private final AsteriskEventMapper mapper = new AsteriskEventMapper();

    // ---- agent-leg correlation via OriginateResponse -------------------------------

    @Test
    void originateResponseBindsAcdAgentLegIdToRealUniqueidAndFeedsRegistry() {
        AsteriskChannelRegistry registry = new AsteriskChannelRegistry();
        AsteriskEventMapper m = new AsteriskEventMapper(registry);
        OriginateResponseEvent e = new OriginateResponseEvent(this);
        e.setActionId(AsteriskEventMapper.originateActionId("agent-leg-1"));
        e.setResponse("Success");
        e.setUniqueId("1734500000.42");
        e.setChannel("PJSIP/6002-00000002");
        e.setCallerIdNum("6001");

        List<CallSwitchEvent> out = m.map(e);

        assertThat(out).extracting(ev -> ev.getEventName()).containsExactly(PbxEventNames.CHANNEL_CREATE);
        assertThat(out.get(0).getHeaders()).containsEntry(PbxEventNames.HEADER_UNIQUE_ID, "1734500000.42")
                .containsEntry(PbxEventNames.HEADER_ACD_AGENT_LEG_ID, "agent-leg-1")
                .containsEntry("variable_acd_agent_leg_uuid", "agent-leg-1");
        // The adapter can now address the leg either by the ACD id or the real Uniqueid.
        assertThat(registry.resolveChannel("agent-leg-1")).contains("PJSIP/6002-00000002");
        assertThat(registry.resolveChannel("1734500000.42")).contains("PJSIP/6002-00000002");
        assertThat(m.agentLegIdOf("1734500000.42")).contains("agent-leg-1");
    }

    @Test
    void originateFailureEmitsNothingAndDropsAlias() {
        AsteriskChannelRegistry registry = new AsteriskChannelRegistry();
        AsteriskEventMapper m = new AsteriskEventMapper(registry);
        registry.alias("agent-leg-9", "1734500000.9");
        OriginateResponseEvent e = new OriginateResponseEvent(this);
        e.setActionId(AsteriskEventMapper.originateActionId("agent-leg-9"));
        e.setResponse("Failure");
        e.setReason(3);
        e.setUniqueId("1734500000.9");

        assertThat(m.map(e)).isEmpty();
        assertThat(registry.knows("agent-leg-9")).isFalse();
        assertThat(m.agentLegIdOf("1734500000.9")).isEmpty();
    }

    @Test
    void originateResponseWithoutUniqueidIsIgnoredNotGuessed() {
        OriginateResponseEvent e = new OriginateResponseEvent(this);
        e.setActionId(AsteriskEventMapper.originateActionId("agent-leg-1"));
        e.setResponse("Success");

        assertThat(mapper.map(e)).isEmpty();
        assertThat(mapper.agentLegIdOf("agent-leg-1")).isEmpty();
    }

    @Test
    void originateResponseForForeignActionIdIsIgnored() {
        OriginateResponseEvent e = new OriginateResponseEvent(this);
        e.setActionId("bridge-123");
        e.setResponse("Success");
        e.setUniqueId("1734500000.1");

        assertThat(mapper.map(e)).isEmpty();
    }

    @Test
    void actionIdRoundTripSurvivesAnyAcdId() {
        String id = "a/b?c&d=e f-汉字";
        assertThat(AsteriskEventMapper.agentLegIdFromActionId(AsteriskEventMapper.originateActionId(id))).contains(id);
        assertThat(AsteriskEventMapper.agentLegIdFromActionId("acd-originate-")).isEmpty();
        assertThat(AsteriskEventMapper.agentLegIdFromActionId(null)).isEmpty();
    }

    @Test
    void agentLegEventsCarryAcdAgentLegIdSoAcdCanResolveQueueEntry() {
        OriginateResponseEvent originated = new OriginateResponseEvent(this);
        originated.setActionId(AsteriskEventMapper.originateActionId("agent-leg-1"));
        originated.setResponse("Success");
        originated.setUniqueId("1734500000.42");
        originated.setChannel("PJSIP/6002-00000002");
        mapper.map(originated);

        NewStateEvent up = new NewStateEvent(this);
        up.setUniqueId("1734500000.42");
        up.setChannel("PJSIP/6002-00000002");
        up.setState("Up");
        List<CallSwitchEvent> answer = mapper.map(up);

        assertThat(answer).extracting(ev -> ev.getEventName()).containsExactly(PbxEventNames.CHANNEL_ANSWER);
        // Real Uniqueid stays the identity; the ACD id rides along for the map lookup fallback.
        assertThat(answer.get(0).getHeaders()).containsEntry(PbxEventNames.HEADER_UNIQUE_ID, "1734500000.42")
                .containsEntry(PbxEventNames.HEADER_ACD_AGENT_LEG_ID, "agent-leg-1");

        BridgeEnterEvent cust = new BridgeEnterEvent(this);
        cust.setUniqueId("cust-1");
        cust.setChannel("PJSIP/6001-00000001");
        cust.setBridgeUniqueId("b1");
        mapper.map(cust);
        BridgeEnterEvent agent = new BridgeEnterEvent(this);
        agent.setUniqueId("1734500000.42");
        agent.setBridgeUniqueId("b1");
        List<CallSwitchEvent> bridges = mapper.map(agent);
        assertThat(bridges.get(0).getHeaders()).containsEntry(PbxEventNames.HEADER_ACD_AGENT_LEG_ID, "agent-leg-1");
        assertThat(bridges.get(1).getHeaders()).doesNotContainKey(PbxEventNames.HEADER_ACD_AGENT_LEG_ID);

        HangupEvent h = new HangupEvent(this);
        h.setUniqueId("1734500000.42");
        h.setCause(16);
        List<CallSwitchEvent> hangups = mapper.map(h);
        assertThat(hangups).allSatisfy(ev -> assertThat(ev.getHeaders())
                .containsEntry(PbxEventNames.HEADER_ACD_AGENT_LEG_ID, "agent-leg-1"));
        // and the alias is released with the leg
        assertThat(mapper.agentLegIdOf("1734500000.42")).isEmpty();
    }

    @Test
    void hangupForgetsChannelInSharedRegistry() {
        AsteriskChannelRegistry registry = new AsteriskChannelRegistry();
        AsteriskEventMapper m = new AsteriskEventMapper(registry);
        NewChannelEvent nc = new NewChannelEvent(this);
        nc.setUniqueId("cust-1");
        nc.setChannel("PJSIP/6001-00000001");
        m.map(nc);
        assertThat(registry.resolveChannel("cust-1")).contains("PJSIP/6001-00000001");

        HangupEvent h = new HangupEvent(this);
        h.setUniqueId("cust-1");
        h.setChannel("PJSIP/6001-00000001");
        m.map(h);

        assertThat(registry.knows("cust-1")).isFalse();
    }

    @Test
    void newChannelEmitsCreateOnlyNeverAnswer() {
        NewChannelEvent e = new NewChannelEvent(this);
        e.setUniqueId("cust-1");
        e.setChannel("PJSIP/6001-00000001");
        e.setCallerIdNum("6001");
        e.setContext("from-trunk");
        e.setExten("4001");
        e.setLinkedid("cust-1");

        List<CallSwitchEvent> out = mapper.map(e);

        assertThat(out).extracting(ev -> ev.getEventName()).containsExactly(PbxEventNames.CHANNEL_CREATE);
        assertThat(out.get(0).getHeaders()).containsEntry(PbxEventNames.HEADER_UNIQUE_ID, "cust-1");
        assertThat(out.get(0).getHeaders().get(PbxEventNames.HEADER_ANSWER_STATE)).isNull();
    }

    @Test
    void newStateUpEmitsAnswerWithAnsweredStateAndActiveCallState() {
        NewStateEvent e = new NewStateEvent(this);
        e.setUniqueId("agent-1");
        e.setChannel("PJSIP/6002-00000002");
        e.setState("Up");
        e.setLinkedId("agent-1");

        List<CallSwitchEvent> out = mapper.map(e);

        assertThat(out).extracting(ev -> ev.getEventName()).containsExactly(PbxEventNames.CHANNEL_ANSWER);
        assertThat(out.get(0).getHeaders()).containsEntry(PbxEventNames.HEADER_ANSWER_STATE, "answered")
                .containsEntry(PbxEventNames.HEADER_CALL_STATE, "ACTIVE")
                .containsEntry(PbxEventNames.HEADER_UNIQUE_ID, "agent-1");
    }

    @Test
    void newStateRingingEmitsNothing() {
        NewStateEvent e = new NewStateEvent(this);
        e.setUniqueId("agent-1");
        e.setState("Ringing");
        assertThat(mapper.map(e)).isEmpty();
    }

    @Test
    void twoBridgeEntersProducePairedBridgeEvents() {
        BridgeEnterEvent first = new BridgeEnterEvent(this);
        first.setUniqueId("cust-1");
        first.setChannel("PJSIP/6001-00000001");
        first.setBridgeUniqueId("b1");
        BridgeEnterEvent second = new BridgeEnterEvent(this);
        second.setUniqueId("agent-1");
        second.setChannel("PJSIP/6002-00000002");
        second.setBridgeUniqueId("b1");

        assertThat(mapper.map(first)).isEmpty();
        List<CallSwitchEvent> out = mapper.map(second);

        assertThat(out).hasSize(2).allMatch(ev -> PbxEventNames.CHANNEL_BRIDGE.equals(ev.getEventName()));
        assertThat(out.get(0).getHeaders()).containsEntry(PbxEventNames.HEADER_UNIQUE_ID, "agent-1")
                .containsEntry(PbxEventNames.HEADER_OTHER_LEG_UNIQUE_ID, "cust-1");
        assertThat(out.get(1).getHeaders()).containsEntry(PbxEventNames.HEADER_UNIQUE_ID, "cust-1")
                .containsEntry(PbxEventNames.HEADER_OTHER_LEG_UNIQUE_ID, "agent-1");
    }

    @Test
    void bridgeLeaveRemovesMemberSoRejoinDoesNotRebridgeGoneLeg() {
        BridgeEnterEvent cust = new BridgeEnterEvent(this);
        cust.setUniqueId("cust-1");
        cust.setBridgeUniqueId("b1");
        BridgeLeaveEvent leave = new BridgeLeaveEvent(this);
        leave.setUniqueId("cust-1");
        leave.setBridgeUniqueId("b1");
        BridgeEnterEvent agent = new BridgeEnterEvent(this);
        agent.setUniqueId("agent-1");
        agent.setBridgeUniqueId("b1");

        mapper.map(cust);
        mapper.map(leave);
        assertThat(mapper.map(agent)).isEmpty();
    }

    @Test
    void hangupEmitsHangupCompleteAndDestroyWithMappedCause() {
        NewStateEvent up = new NewStateEvent(this);
        up.setUniqueId("cust-1");
        up.setState("Up");
        mapper.map(up);
        HangupEvent h = new HangupEvent(this);
        h.setUniqueId("cust-1");
        h.setChannel("PJSIP/6001-00000001");
        h.setCause(16);
        h.setCauseTxt("Normal Clearing");

        List<CallSwitchEvent> out = mapper.map(h);

        assertThat(out).extracting(ev -> ev.getEventName()).containsExactly(
                PbxEventNames.CHANNEL_HANGUP, PbxEventNames.CHANNEL_HANGUP_COMPLETE, PbxEventNames.CHANNEL_DESTROY);
        Map<String, String> headers = out.get(0).getHeaders();
        assertThat(headers).containsEntry(PbxEventNames.HEADER_HANGUP_CAUSE, "NORMAL_CLEARING")
                .containsEntry("Hangup-Cause-Code", "16")
                .containsEntry("Hangup-Cause-Text", "Normal Clearing");
    }

    @Test
    void hangupUnknownCauseIsNotReportedAsNormalClearing() {
        HangupEvent h = new HangupEvent(this);
        h.setUniqueId("x");
        h.setCause(999);
        List<CallSwitchEvent> out = mapper.map(h);
        assertThat(out.get(0).getHeaders()).containsEntry(PbxEventNames.HEADER_HANGUP_CAUSE, AsteriskHangupCause.UNKNOWN)
                .containsEntry("Hangup-Cause-Code", "999");
    }

    @Test
    void varSetAcdVariablesAreEnrichedOntoSubsequentEvents() {
        VarSetEvent v = new VarSetEvent(this);
        v.setUniqueId("agent-1");
        v.setVariable("acd_customer_uuid");
        v.setValue("cust-1");
        mapper.map(v);
        NewStateEvent up = new NewStateEvent(this);
        up.setUniqueId("agent-1");
        up.setState("Up");

        Map<String, String> headers = mapper.map(up).get(0).getHeaders();
        assertThat(headers).containsEntry("acd_customer_uuid", "cust-1")
                .containsEntry("variable_acd_customer_uuid", "cust-1");
    }

    @Test
    void unknownEventIsIgnored() {
        assertThat(mapper.map(new ManagerEvent(this) {
        })).isEmpty();
    }
}
