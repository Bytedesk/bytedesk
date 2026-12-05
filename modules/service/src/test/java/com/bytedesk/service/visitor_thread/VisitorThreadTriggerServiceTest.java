package com.bytedesk.service.visitor_thread;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bytedesk.ai.robot.RobotEntity;
import com.bytedesk.ai.robot.RobotRestService;
import com.bytedesk.core.message.IMessageSendService;
import com.bytedesk.core.thread.ActiveThreadCache;
import com.bytedesk.core.thread.ThreadRestService;
import com.bytedesk.core.topic.TopicUtils;
import com.bytedesk.service.agent.AgentRestService;
import com.bytedesk.service.workgroup.WorkgroupEntity;
import com.bytedesk.service.workgroup.WorkgroupRestService;

@ExtendWith(MockitoExtension.class)
class VisitorThreadTriggerServiceTest {

    @Mock
    private VisitorThreadService visitorThreadService;

    @Mock
    private WorkgroupRestService workgroupRestService;

    @Mock
    private AgentRestService agentRestService;

    @Mock
    private RobotRestService robotRestService;

    @Mock
    private IMessageSendService messageSendService;

    @Mock
    private ThreadRestService threadRestService;

    private VisitorThreadTriggerService service;

    @BeforeEach
    void setUp() {
        service = new VisitorThreadTriggerService(visitorThreadService, workgroupRestService, agentRestService,
                robotRestService, messageSendService, threadRestService);
    }

    private static ActiveThreadCache robotThread(String threadUid, String robotUid) {
        return ActiveThreadCache.builder()
                .uid(threadUid)
                .topic(TopicUtils.formatOrgRobotThreadTopic(robotUid, "visitor-" + threadUid))
                .type("ROBOT")
                .build();
    }

    private static ActiveThreadCache workgroupThread(String threadUid, String workgroupUid) {
        return ActiveThreadCache.builder()
                .uid(threadUid)
                .topic(TopicUtils.formatOrgWorkgroupThreadTopic(workgroupUid, "visitor-" + threadUid))
                .type("WORKGROUP")
                .build();
    }

    /**
     * 多个会话归属同一机器人时，一轮扫描内只应查询一次机器人，
     * 而不是每个会话都重复 findByUid（线上曾因此产生 N+1 大量 SQL）。
     */
    @Test
    void processProactiveTriggersFromCacheLoadsSharedRobotOnlyOnce() {
        String robotUid = "df_rt_uid";
        RobotEntity robot = new RobotEntity();
        robot.setUid(robotUid);
        robot.setSettings(null); // 未启用主动触发

        when(robotRestService.findByUid(robotUid)).thenReturn(Optional.of(robot));

        service.processProactiveTriggersFromCache(List.of(
                robotThread("t-1", robotUid),
                robotThread("t-2", robotUid),
                robotThread("t-3", robotUid)));

        // 三个会话共享同一机器人：仅一次查库
        verify(robotRestService, times(1)).findByUid(robotUid);
        // 未启用触发：不应消费 permit，也不应发消息
        verify(visitorThreadService, never()).consumeVisitorNoResponseTriggerPermit(anyString(), anyInt(), any());
        verify(messageSendService, never()).sendProtobufMessage(any());
    }

    /**
     * 同一工作组下多个会话：只查询一次工作组。
     */
    @Test
    void processProactiveTriggersFromCacheLoadsSharedWorkgroupOnlyOnce() {
        String workgroupUid = "df_wg_uid";
        WorkgroupEntity workgroup = new WorkgroupEntity();
        workgroup.setUid(workgroupUid);
        workgroup.setSettings(null);

        when(workgroupRestService.findByUid(workgroupUid)).thenReturn(Optional.of(workgroup));

        service.processProactiveTriggersFromCache(List.of(
                workgroupThread("t-1", workgroupUid),
                workgroupThread("t-2", workgroupUid)));

        verify(workgroupRestService, times(1)).findByUid(workgroupUid);
        verify(visitorThreadService, never()).consumeVisitorNoResponseTriggerPermit(anyString(), anyInt(), any());
    }

    /**
     * 不同机器人各自查库一次，互不干扰。
     */
    @Test
    void processProactiveTriggersFromCacheLoadsDistinctRobotsSeparately() {
        RobotEntity robotA = new RobotEntity();
        robotA.setUid("robot-a");
        robotA.setSettings(null);
        RobotEntity robotB = new RobotEntity();
        robotB.setUid("robot-b");
        robotB.setSettings(null);

        when(robotRestService.findByUid("robot-a")).thenReturn(Optional.of(robotA));
        when(robotRestService.findByUid("robot-b")).thenReturn(Optional.of(robotB));

        service.processProactiveTriggersFromCache(List.of(
                robotThread("t-1", "robot-a"),
                robotThread("t-2", "robot-b")));

        verify(robotRestService, times(1)).findByUid("robot-a");
        verify(robotRestService, times(1)).findByUid("robot-b");
    }

    /**
     * 查不到的实体也只查一次（记录"不存在"），避免重复打库。
     */
    @Test
    void processProactiveTriggersFromCacheCachesMissingEntities() {
        when(robotRestService.findByUid("robot-missing")).thenReturn(Optional.empty());

        service.processProactiveTriggersFromCache(List.of(
                robotThread("t-1", "robot-missing"),
                robotThread("t-2", "robot-missing")));

        verify(robotRestService, times(1)).findByUid("robot-missing");
    }

    /**
     * 空 uid 的会话直接跳过，不触发任何查库。
     */
    @Test
    void processProactiveTriggersFromCacheSkipsEntriesWithoutUid() {
        ActiveThreadCache noUid = robotThread("", "robot-x");

        service.processProactiveTriggersFromCache(List.of(noUid));

        verify(robotRestService, never()).findByUid(anyString());
        verify(workgroupRestService, never()).findByUid(anyString());
        verify(agentRestService, never()).findByUid(anyString());
    }

    /**
     * 单个会话处理异常不应中断整轮扫描。
     */
    @Test
    void processProactiveTriggersFromCacheContinuesWhenOneEntryFails() {
        RobotEntity robot = new RobotEntity();
        robot.setUid("robot-ok");
        robot.setSettings(null);
        when(robotRestService.findByUid("robot-ok")).thenReturn(Optional.of(robot));
        when(workgroupRestService.findByUid("wg-fail")).thenThrow(new RuntimeException("boom"));

        service.processProactiveTriggersFromCache(List.of(
                workgroupThread("t-fail", "wg-fail"),
                robotThread("t-ok", "robot-ok")));

        // 失败的会话不影响后续会话处理
        verify(robotRestService, times(1)).findByUid("robot-ok");
    }
}
