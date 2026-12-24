package com.bytedesk.service.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bytedesk.core.rbac.user.UserProtobuf;
import com.bytedesk.core.thread.ThreadEntity;
import com.bytedesk.core.uid.UidUtils;
import com.bytedesk.service.queue_member.QueueMemberEntity;
import com.bytedesk.service.queue_member.QueueMemberRestService;
import com.bytedesk.service.workgroup.WorkgroupRepository;

@ExtendWith(MockitoExtension.class)
class QueueServiceRealtimeVoiceStatisticTest {

    @Mock private QueueMemberRestService queueMemberRestService;
    @Mock private QueueRepository queueRepository;
    @Mock private WorkgroupRepository workgroupRepository;
    @Mock private UidUtils uidUtils;
    @Mock private EntityManager entityManager;

    private QueueService queueService;

    @BeforeEach
    void setUp() {
        queueService = new QueueService(
                queueMemberRestService,
                queueRepository,
                workgroupRepository,
                uidUtils,
                entityManager);
    }

    @Test
    void createsRobotReceptionStatisticWithoutCheckingQueueCapacity() {
        ThreadEntity thread = new ThreadEntity();
        thread.setUid("thread-1");
        thread.setOrgUid("org-1");
        when(queueMemberRestService.findByThreadUid("thread-1")).thenReturn(Optional.empty());
        when(queueRepository.findFirstByTopicAndDayAndDeletedFalseOrderByCreatedAtDesc(anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(uidUtils.getUid()).thenReturn("workgroup-queue", "robot-queue", "member-1");
        when(queueRepository.save(any(QueueEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(queueMemberRestService.save(any(QueueMemberEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UserProtobuf workgroup = UserProtobuf.builder()
                .uid("workgroup-1")
                .nickname("Support")
                .type("WORKGROUP")
                .build();
        UserProtobuf robot = UserProtobuf.builder()
                .uid("robot-1")
                .nickname("Assistant")
                .type("ROBOT")
                .build();

        QueueMemberEntity result = queueService.recordRealtimeVoiceReception(thread, workgroup, robot);

        assertEquals(thread, result.getThread());
        assertEquals("org/queue/workgroup-1", result.getWorkgroupQueue().getTopic());
        assertEquals("org/queue/robot-1", result.getRobotQueue().getTopic());
        assertEquals("AUTO", result.getRobotAcceptType());
        assertNotNull(result.getRobotAcceptedAt());
        verify(queueRepository, never()).findByStatus(anyString());
    }

    @Test
    void reusesExistingThreadStatisticRow() {
        QueueMemberEntity existing = new QueueMemberEntity();
        when(queueMemberRestService.findByThreadUid("thread-1")).thenReturn(Optional.of(existing));

        QueueMemberEntity result = queueService.recordRealtimeVoiceReception(
                thread("thread-1"), user("workgroup-1", "Support", "WORKGROUP"), user("robot-1", "Assistant", "ROBOT"));

        assertEquals(existing, result);
        verify(queueRepository, never())
                .findFirstByTopicAndDayAndDeletedFalseOrderByCreatedAtDesc(anyString(), anyString());
    }

    private ThreadEntity thread(String uid) {
        ThreadEntity thread = new ThreadEntity();
        thread.setUid(uid);
        thread.setOrgUid("org-1");
        return thread;
    }

    private UserProtobuf user(String uid, String nickname, String type) {
        return UserProtobuf.builder()
                .uid(uid)
                .nickname(nickname)
                .type(type)
                .build();
    }
}
