package com.bytedesk.service.routing_strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import com.alibaba.fastjson2.JSON;
import com.bytedesk.ai.robot.settings.RobotEntitlementService;
import com.bytedesk.core.config.BytedeskEventPublisher;
import com.bytedesk.core.message.IMessageSendService;
import com.bytedesk.core.message.MessageRestService;
import com.bytedesk.core.push.service.PushMobileService;
import com.bytedesk.core.push.service.PushReachProperties;
import com.bytedesk.core.rbac.user.UserProtobuf;
import com.bytedesk.core.thread.ThreadEntity;
import com.bytedesk.core.thread.ThreadRestService;
import com.bytedesk.core.topic.TopicUtils;
import com.bytedesk.core.topic_subscription.TopicSubscriptionRestService;
import com.bytedesk.service.agent.AgentCapacityService;
import com.bytedesk.service.agent.AgentRestService;
import com.bytedesk.service.presence.PresenceFacadeService;
import com.bytedesk.core.push.service.AgentPushGateService;
import com.bytedesk.service.queue.QueueService;
import com.bytedesk.service.queue_member.QueueMemberRestService;
import com.bytedesk.service.routing_pool.RoutingPoolRestService;
import com.bytedesk.service.visitor.VisitorRequest;
import com.bytedesk.service.visitor_thread.VisitorThreadService;
import com.bytedesk.service.visitor_thread.VisitorThreadTimeoutService;
import com.bytedesk.service.workgroup.WorkgroupEntity;
import com.bytedesk.service.workgroup.WorkgroupRestService;
import com.bytedesk.service.worktime_settings.WorktimeService;
import com.bytedesk.service.worktime_settings.WorktimeSettingsResolver;
import com.bytedesk.kbase.settings_service.ServiceSettingsResponseVisitor;
import com.bytedesk.webrtc.webrtc.IWebrtcService;

/**
 * AI 实时语音转人工（规划 2026-12-23 §3.3）：realtimeVoiceThreadUid 的服务端逐项校验。
 * 任一不匹配必须明确拒绝，不退回标准 topic、不新建第二个会话。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkgroupThreadRoutingStrategyRealtimeVoiceHandoffTest {

    @Mock private WorkgroupRestService workgroupRestService;
    @Mock private ThreadRestService threadRestService;
    @Mock private VisitorThreadService visitorThreadService;
    @Mock private VisitorThreadTimeoutService visitorThreadTimeoutService;
    @Mock private IMessageSendService messageSendService;
    @Mock private QueueService queueService;
    @Mock private QueueMemberRestService queueMemberRestService;
    @Mock private MessageRestService messageRestService;
    @Mock private AgentCapacityService agentCapacityService;
    @Mock private BytedeskEventPublisher bytedeskEventPublisher;
    @Mock private PresenceFacadeService presenceFacadeService;
    @Mock private TopicSubscriptionRestService topicSubscriptionRestService;
    @Mock private ObjectProvider<ThreadRoutingContext> threadRoutingContextProvider;
    @Mock private AgentRestService agentRestService;
    @Mock private RoutingPoolRestService routingPoolRestService;
    @Mock private IWebrtcService webrtcService;
    @Mock private WorktimeService worktimeService;
    @Mock private WorktimeSettingsResolver worktimeSettingsResolver;
    @Mock private RobotEntitlementService robotEntitlementService;
    @Mock private ObjectProvider<PushMobileService> mobilePushProvider;
    @Mock private AgentPushGateService agentPushGateService;
    @Mock private PushReachProperties pushReachProperties;
    @Mock private WorkgroupTagRoutingService tagRoutingService;
    @Mock private WorkgroupRoutingTransaction routingTransaction;

    @InjectMocks private WorkgroupThreadRoutingStrategy strategy;

    private WorkgroupEntity workgroup;

    @BeforeEach
    void setUp() {
        workgroup = WorkgroupEntity.builder().uid("wg-1").orgUid("org-1").build();
    }

    private ThreadEntity realtimeThread(String uid, String orgUid, String workgroupUid, String visitorUid,
            String status) {
        ServiceSettingsResponseVisitor extra = new ServiceSettingsResponseVisitor();
        extra.setRealtimeVoice(Boolean.TRUE);
        extra.setRealtimeVoiceUid("wr-1");
        return ThreadEntity.builder()
                .uid(uid)
                .topic(TopicUtils.formatOrgWorkgroupRealtimeVoiceThreadTopic(workgroupUid, visitorUid, "wr-1"))
                .type("WORKGROUP")
                .orgUid(orgUid)
                .status(status)
                .user(JSON.toJSONString(UserProtobuf.builder().uid(visitorUid).nickname("v").build()))
                .extra(JSON.toJSONString(extra))
                .build();
    }

    private VisitorRequest request() {
        VisitorRequest request = new VisitorRequest();
        request.setUid("visitor-1");
        request.setVisitorUid("visitor-1");
        request.setSid("wg-1");
        request.setForceAgent(true);
        request.setCallType("WEBRTC");
        request.setRealtimeVoiceThreadUid("th-1");
        return request;
    }

    private ThreadEntity resolve(VisitorRequest request) {
        return (ThreadEntity) ReflectionTestUtils.invokeMethod(strategy, "resolveRealtimeVoiceHandoffThread",
                request, workgroup, com.bytedesk.core.enums.VisitorCallTypeEnum.WEBRTC);
    }

    private void resolveExpectReject(VisitorRequest request) {
        ReflectionTestUtils.invokeMethod(strategy, "resolveRealtimeVoiceHandoffThread", request, workgroup,
                com.bytedesk.core.enums.VisitorCallTypeEnum.WEBRTC);
    }


    @Test
    void shouldAcceptValidRealtimeVoiceThread() {
        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(
                realtimeThread("th-1", "org-1", "wg-1", "visitor-1", "ROBOTING")));

        ThreadEntity result = resolve(request());

        assertEquals("th-1", result.getUid());
    }

    @Test
    void shouldRejectWhenNotForceAgentOrNotWebrtc() {
        VisitorRequest request = request();
        request.setForceAgent(false);
        assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(request));

        VisitorRequest text = request();
        text.setCallType("TEXT");
        assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(text));
    }

    @Test
    void shouldRejectWhenThreadMissing() {
        when(threadRestService.findByUid(anyString())).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(request()));
    }

    @Test
    void shouldRejectWhenNotRealtimeVoiceThread() {
        ThreadEntity plain = realtimeThread("th-1", "org-1", "wg-1", "visitor-1", "ROBOTING");
        plain.setExtra("{}");
        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(plain));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(request()));
        assertTrue(e.getMessage().contains("not a realtime voice thread"));
    }

    @Test
    void shouldRejectWhenOrgOrWorkgroupMismatch() {
        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(
                realtimeThread("th-1", "org-2", "wg-1", "visitor-1", "ROBOTING")));
        assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(request()));

        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(
                realtimeThread("th-1", "org-1", "wg-9", "visitor-1", "ROBOTING")));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(request()));
        assertTrue(e.getMessage().contains("does not belong to workgroup"));
    }

    @Test
    void shouldRejectWhenVisitorMismatch() {
        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(
                realtimeThread("th-1", "org-1", "wg-1", "visitor-OTHER", "ROBOTING")));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(request()));
        assertTrue(e.getMessage().contains("visitor mismatch"));
    }

    @Test
    void shouldRejectWhenRequestLacksVisitorIdentity() {
        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(
                realtimeThread("th-1", "org-1", "wg-1", "visitor-1", "ROBOTING")));
        VisitorRequest anonymous = request();
        anonymous.setVisitorUid(null);
        anonymous.setUid(null);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(anonymous));
        assertTrue(e.getMessage().contains("requires visitor identity"));
    }

    @Test
    void shouldRejectWhenThreadLacksVisitorIdentity() {
        ThreadEntity noVisitor = realtimeThread("th-1", "org-1", "wg-1", "visitor-1", "ROBOTING");
        noVisitor.setUser("{}");
        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(noVisitor));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(request()));
        assertTrue(e.getMessage().contains("requires visitor identity"));
    }

    @Test
    void shouldPreferVisitorUidOverUidWhenMatching() {
        ThreadEntity thread = realtimeThread("th-1", "org-1", "wg-1", "visitor-1", "ROBOTING");
        thread.setUser(JSON.toJSONString(com.bytedesk.service.visitor.VisitorProtobuf.builder()
                .uid("db-row-id").visitorUid("visitor-1").nickname("v").build()));
        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(thread));

        assertEquals("th-1", resolve(request()).getUid());
    }

    @Test
    void shouldRejectWhenThreadNotRoboting() {
        when(threadRestService.findByUid("th-1")).thenReturn(Optional.of(
                realtimeThread("th-1", "org-1", "wg-1", "visitor-1", "QUEUING")));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolveExpectReject(request()));
        assertTrue(e.getMessage().contains("not in roboting state"));
    }
}
