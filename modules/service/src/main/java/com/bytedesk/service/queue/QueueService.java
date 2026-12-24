package com.bytedesk.service.queue;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import com.bytedesk.core.rbac.user.UserProtobuf;
import com.bytedesk.core.thread.ThreadEntity;
import com.bytedesk.core.thread.enums.ThreadTypeEnum;
import com.bytedesk.core.topic.TopicUtils;
import com.bytedesk.core.uid.UidUtils;
import com.bytedesk.service.queue.exception.QueueFullException;
import com.bytedesk.service.queue_member.QueueMemberEntity;
import com.bytedesk.service.queue_member.QueueMemberRestService;
import com.bytedesk.service.visitor.VisitorRequest;
import com.bytedesk.service.workgroup.WorkgroupEntity;
import com.bytedesk.service.workgroup.WorkgroupRepository;
import com.bytedesk.core.utils.BdDateUtils;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
public class QueueService {

    private final QueueMemberRestService queueMemberRestService;

    private final QueueRepository queueRepository;

    private final WorkgroupRepository workgroupRepository;

    private final UidUtils uidUtils;

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public QueueMemberEntity enqueueRobot(ThreadEntity threadEntity, UserProtobuf agent,
            VisitorRequest visitorRequest) {
        return enqueueToQueue(threadEntity, agent, null, QueueTypeEnum.ROBOT);
    }

    @Transactional
    public QueueMemberEntity enqueueAgent(ThreadEntity threadEntity, UserProtobuf agent,
            VisitorRequest visitorRequest) {
        return enqueueToQueue(threadEntity, agent, null, QueueTypeEnum.AGENT);
    }

    @Transactional
    public QueueMemberEntity enqueueWorkgroup(ThreadEntity threadEntity, UserProtobuf agent,
            WorkgroupEntity workgroupEntity, VisitorRequest visitorRequest) {
        return enqueueToQueue(threadEntity, agent, workgroupEntity, QueueTypeEnum.WORKGROUP);
    }

    @Transactional
    public QueueMemberEntity enqueueWorkflow(ThreadEntity threadEntity, UserProtobuf workflow,
            VisitorRequest visitorRequest) {
        return enqueueToQueue(threadEntity, workflow, null, QueueTypeEnum.WORKFLOW);
    }

    /**
     * Create the statistic row for a connected AI realtime voice session without placing it in a waiting queue.
     * The thread remains ROBOTING, so the existing queue readers (which select QUEUING threads) do not expose it
     * as work for an agent.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public QueueMemberEntity recordRealtimeVoiceReception(
            ThreadEntity threadEntity, UserProtobuf workgroup, UserProtobuf robot) {
        Assert.notNull(threadEntity, "Thread cannot be null");
        Assert.notNull(workgroup, "Workgroup cannot be null");
        Assert.notNull(robot, "Robot cannot be null");
        Assert.hasText(workgroup.getUid(), "Workgroup UID cannot be empty");
        Assert.hasText(robot.getUid(), "Robot UID cannot be empty");

        Optional<QueueMemberEntity> existing = queueMemberRestService.findByThreadUid(threadEntity.getUid());
        if (existing.isPresent()) {
            return existing.get();
        }

        QueueEntity workgroupQueue = getOrCreateQueue(
                TopicUtils.getQueueTopicFromUid(workgroup.getUid()),
                workgroup.getNickname(),
                ThreadTypeEnum.WORKGROUP.name(),
                threadEntity.getOrgUid());
        QueueEntity robotQueue = getOrCreateQueue(
                TopicUtils.getQueueTopicFromUid(robot.getUid()),
                robot.getNickname(),
                robot.getType(),
                threadEntity.getOrgUid());
        QueueMemberEntity member = QueueMemberEntity.builder()
                .uid(uidUtils.getUid())
                .thread(threadEntity)
                .workgroupQueue(workgroupQueue)
                .robotQueue(robotQueue)
                .visitorEnqueueAt(BdDateUtils.now())
                .orgUid(threadEntity.getOrgUid())
                .build();
        member.robotAutoAcceptThread();
        return saveQueueMember(member);
    }

    /**
     * 统一的入队方法
     */
    @Transactional
    private QueueMemberEntity enqueueToQueue(ThreadEntity threadEntity, UserProtobuf agent,
            WorkgroupEntity workgroupEntity, QueueTypeEnum queueType) {

        // 1. 检查是否已存在队列成员
        Optional<QueueMemberEntity> memberOptional = queueMemberRestService.findByThreadUid(threadEntity.getUid());
        if (memberOptional.isPresent()) {
            return handleExistingMember(memberOptional.get(), agent, threadEntity, queueType);
        }

        // 2. 创建新的队列成员
        return createNewQueueMember(threadEntity, agent, workgroupEntity, queueType);
    }

    /**
     * 处理已存在的队列成员
     */
    private QueueMemberEntity handleExistingMember(QueueMemberEntity member, UserProtobuf agent,
            ThreadEntity threadEntity, QueueTypeEnum queueType) {

        // 非 WORKGROUP 队列：已存在成员通常无需更新，直接复用，避免无意义 save 引发乐观锁冲突
        if (queueType != QueueTypeEnum.WORKGROUP) {
            return member;
        }

        if (queueType == QueueTypeEnum.WORKGROUP) {
            // 更新工作组队列的 agent/robot 队列
            if (agent == null) {
                log.debug("Existing workgroup queue member stays unassigned - threadUid: {}", threadEntity.getUid());
                return member;
            }

            QueueEntity agentOrRobotQueue = getAgentOrRobotQueue(agent, threadEntity.getOrgUid());
            validateQueue(agentOrRobotQueue, "Agent queue is full or not active");

            if (threadEntity.getTagRoutingEvaluated() != null
                    && org.springframework.transaction.support.TransactionSynchronizationManager
                            .isActualTransactionActive()) {
                if (agent.isAgent()) {
                    member.setAgentQueue(agentOrRobotQueue);
                } else {
                    member.setRobotQueue(agentOrRobotQueue);
                }
                return queueMemberRestService.save(member);
            }

            // 避免在当前事务中直接提交对已有 queue_member 的修改，
            // 否则与并发统计更新叠加时容易在主流程提交点触发乐观锁异常。
            entityManager.detach(member);

            if (agent.isAgent()) {
                member.setAgentQueue(agentOrRobotQueue);
            } else {
                member.setRobotQueue(agentOrRobotQueue);
                if (member.getRobotAcceptedAt() == null) {
                    member.robotAutoAcceptThread();
                }
            }

            // 这里的更新不要求强一致：异步 best-effort 保存，避免影响主流程事务
            queueMemberRestService.saveAsyncBestEffort(member);
            return member;
        }

        return member;
    }

    /**
     * 创建新的队列成员
     */
    private QueueMemberEntity createNewQueueMember(ThreadEntity threadEntity, UserProtobuf agent,
            WorkgroupEntity workgroupEntity, QueueTypeEnum queueType) {

        QueueEntity primaryQueue;
        String nickname;

        switch (queueType) {
            case ROBOT:
            case AGENT:
            case WORKFLOW:
                nickname = agent.getNickname();
                primaryQueue = getQueue(threadEntity, nickname);
                break;
            case WORKGROUP:
                nickname = workgroupEntity.getNickname();
                primaryQueue = getQueue(threadEntity, nickname);
                break;
            default:
                throw new IllegalArgumentException("Unsupported queue type: " + queueType);
        }

        validateQueue(primaryQueue, "Queue is full or not active");

        // 创建队列成员
        var memberBuilder = QueueMemberEntity.builder()
                .uid(uidUtils.getUid())
                .thread(threadEntity)
                .queueNumber(primaryQueue.getNextNumber())
                .visitorEnqueueAt(BdDateUtils.now())
                .orgUid(threadEntity.getOrgUid());

        // 根据队列类型设置相应的队列
        switch (queueType) {
            case ROBOT:
                memberBuilder.robotQueue(primaryQueue);
                break;
            case AGENT:
                memberBuilder.agentQueue(primaryQueue);
                break;
            case WORKFLOW:
                memberBuilder.workflowQueue(primaryQueue);
                break;
            case WORKGROUP:
                memberBuilder.workgroupQueue(primaryQueue);
                // 同时设置 agent/robot 队列（仅当 agent 不为 null 时）
                // agent 为 null 表示所有客服满员，进入排队等待分配
                if (agent != null) {
                    QueueEntity agentOrRobotQueue = getAgentOrRobotQueue(agent, threadEntity.getOrgUid());
                    validateQueue(agentOrRobotQueue, "Agent queue is full or not active");

                    if (ThreadTypeEnum.AGENT.name().equalsIgnoreCase(agent.getType())) {
                        memberBuilder.agentQueue(agentOrRobotQueue);
                    } else {
                        memberBuilder.robotQueue(agentOrRobotQueue);
                    }
                } else {
                    // 当 agent 为 null 时，表示所有客服满员，进入排队等待分配。
                }
                break;
        }

        return saveQueueMember(memberBuilder.build());
    }

    /**
     * 根据线程实体获取或创建队列
     */
    @Transactional
    private QueueEntity getQueue(ThreadEntity threadEntity, String queueNickname) {
        String threadTopic = threadEntity.getTopic();
        String queueTopic = TopicUtils.getQueueTopicFromThreadTopic(threadTopic);
        return getOrCreateQueue(queueTopic, queueNickname, threadEntity.getType(), threadEntity.getOrgUid());
    }

    /**
     * 根据用户获取或创建 agent/robot 队列
     */
    @Transactional
    private QueueEntity getAgentOrRobotQueue(UserProtobuf agent, String orgUid) {
        Assert.notNull(agent, "User cannot be null");
        String queueTopic = TopicUtils.getQueueTopicFromUid(agent.getUid());
        return getOrCreateQueue(queueTopic, agent.getNickname(), agent.getType(), orgUid);
    }

    /**
     * 通用的队列获取或创建方法
     */
    @Transactional
    private QueueEntity getOrCreateQueue(String queueTopic, String nickname, String type, String orgUid) {
        String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);

        return retryOperation(() -> findByTopicAndDay(queueTopic, today)
                .orElseGet(() -> createQueueEntity(queueTopic, nickname, type, today, orgUid)));
    }

    /**
     * 根据队列主题和日期查询队列
     * 
     * @param queueTopic 队列主题
     * @param day        日期（格式：yyyy-MM-dd）
     * @return 队列实体（可选）
     */
    public Optional<QueueEntity> findByTopicAndDay(String queueTopic, String day) {
        return queueRepository.findFirstByTopicAndDayAndDeletedFalseOrderByCreatedAtDesc(queueTopic, day);
    }

    private QueueEntity createQueueEntity(String queueTopic, String nickname, String type, String day, String orgUid) {
        QueueEntity queue = QueueEntity.builder()
                .uid(uidUtils.getUid())
                .nickname(nickname)
                .type(type)
                .topic(queueTopic)
                .day(day)
                .status(QueueStatusEnum.ACTIVE.name())
                .orgUid(orgUid)
                .build();
        try {
            return queueRepository.save(queue);
        } catch (DataIntegrityViolationException e) {
            // 保存失败后，实体可能仍被持久化上下文管理且 ID 为 null。
            // 必须先 detach，否则后续查询触发 flush 时会抛出 AssertionFailure:
            // "Entry for instance of QueueEntity has a null identifier"
            detachEntity(queue);
            return queueRepository.findByTopicAndDayAndDeletedFalse(queueTopic, day)
                    .orElseThrow(() -> new RuntimeException("Queue creation failed for topic " + queueTopic, e));
        }
    }

    /**
     * 安全 detach 实体，避免在 persistence context 异常时二次抛错。
     */
    private void detachEntity(Object entity) {
        try {
            if (entityManager.contains(entity)) {
                entityManager.detach(entity);
            }
        } catch (Exception ignored) {
            // 如果 session 已损坏，clear 整个 persistence context
            try {
                entityManager.clear();
            } catch (Exception ignored2) {
                // 最终兜底
            }
        }
    }

    /**
     * 保存队列成员并验证结果
     */
    private QueueMemberEntity saveQueueMember(QueueMemberEntity member) {
        try {
            QueueMemberEntity updatedMember = queueMemberRestService.save(member);
            if (updatedMember == null) {
                throw new RuntimeException("Failed to save queue member");
            }
            return updatedMember;
        } catch (DataIntegrityViolationException ex) {
            // 保存失败后，detach 失败实体避免后续 flush 时 AssertionFailure
            detachEntity(member);
            String threadUid = member.getThread() != null ? member.getThread().getUid() : null;
            if (threadUid != null) {
                Optional<QueueMemberEntity> existingMember = queueMemberRestService.findByThreadUid(threadUid);
                if (existingMember.isPresent()) {
                    log.debug("Queue member already exists for thread {}, returning existing record", threadUid);
                    return existingMember.get();
                }
            }
            throw ex;
        }
    }

    /**
     * 验证队列是否可以入队
     */
    private void validateQueue(QueueEntity queue, String errorMessage) {
        if (!queue.canEnqueue()) {
            throw new QueueFullException(errorMessage);
        }
    }

    private static final int MAX_RETRY_COUNT = 3;

    /**
     * 重试操作的通用方法（最多重试 3 次，不重试致命错误）
     */
    private <T> T retryOperation(java.util.function.Supplier<T> operation) {
        int attempt = 0;
        while (attempt < MAX_RETRY_COUNT) {
            try {
                return operation.get();
            } catch (DataIntegrityViolationException e) {
                // 唯一约束冲突：重试以获取并发创建的记录
                attempt++;
                if (attempt >= MAX_RETRY_COUNT) {
                    throw new RuntimeException("Queue operation failed after " + MAX_RETRY_COUNT + " attempts", e);
                }
                log.debug("Queue create conflict, retry attempt {}/{}", attempt, MAX_RETRY_COUNT);
                sleepBeforeRetry();
            } catch (QueueFullException e) {
                // 队列满不应重试，直接抛出
                throw e;
            } catch (RuntimeException e) {
                // 其他运行时异常不应无限重试
                throw e;
            } catch (Exception e) {
                attempt++;
                if (attempt >= MAX_RETRY_COUNT) {
                    throw new RuntimeException("Queue operation failed after " + MAX_RETRY_COUNT + " attempts", e);
                }
                log.warn("Queue operation error, retry attempt {}/{}", attempt, MAX_RETRY_COUNT, e);
                sleepBeforeRetry();
            }
        }
        throw new RuntimeException("Queue operation failed after " + MAX_RETRY_COUNT + " attempts");
    }

    private void sleepBeforeRetry() {
        try {
            Thread.sleep(100);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Queue operation interrupted", ie);
        }
    }

    /**
     * 获取客服的完整排队人数统计
     * 包括：
     * 1. 直接在客服队列（agentQueue）中排队的人数（一对一会话）
     * 2. 客服所在工作组队列中等待分配的排队人数（工作组会话，agentQueue 为 null）
     * 
     * @param agentUid 客服UID
     * @return 完整排队人数统计结果
     */
    public AgentQueuingCount getAgentTotalQueuingCount(String agentUid) {
        if (!StringUtils.hasText(agentUid)) {
            return new AgentQueuingCount(0, 0, 0);
        }

        String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);
        
        // 1. 统计客服队列中的排队人数（一对一会话）
        String agentQueueTopic = TopicUtils.getQueueTopicFromUid(agentUid);
        Optional<QueueEntity> agentQueueOpt = findByTopicAndDay(agentQueueTopic, today);
        int agentDirectQueuingCount = 0;
        if (agentQueueOpt.isPresent()) {
            agentDirectQueuingCount = queueMemberRestService.countQueuingByAgentQueueUid(agentQueueOpt.get().getUid());
        }

        // 2. 统计客服所在工作组中未分配客服的排队人数
        List<WorkgroupEntity> workgroups = workgroupRepository.findByAgentUid(agentUid);
        int workgroupUnassignedQueuingCount = 0;
        
        if (!workgroups.isEmpty()) {
            List<String> workgroupQueueUids = new ArrayList<>();
            for (WorkgroupEntity workgroup : workgroups) {
                String workgroupQueueTopic = TopicUtils.getQueueTopicFromUid(workgroup.getUid());
                Optional<QueueEntity> workgroupQueueOpt = findByTopicAndDay(workgroupQueueTopic, today);
                if (workgroupQueueOpt.isPresent()) {
                    workgroupQueueUids.add(workgroupQueueOpt.get().getUid());
                }
            }
            
            if (!workgroupQueueUids.isEmpty()) {
                workgroupUnassignedQueuingCount = queueMemberRestService
                    .countUnassignedQueuingByWorkgroupQueueUids(workgroupQueueUids);
            }
        }

        int totalQueuingCount = agentDirectQueuingCount + workgroupUnassignedQueuingCount;
        
        // log.debug("客服排队统计 - agentUid: {}, 一对一排队: {}, 工作组未分配排队: {}, 总计: {}",
        //         agentUid, agentDirectQueuingCount, workgroupUnassignedQueuingCount, totalQueuingCount);
        
        return new AgentQueuingCount(agentDirectQueuingCount, workgroupUnassignedQueuingCount, totalQueuingCount);
    }

    /**
     * 客服排队人数统计结果
     */
    public record AgentQueuingCount(
        int directQueuingCount,           // 一对一排队人数
        int workgroupUnassignedCount,     // 工作组未分配排队人数
        int totalQueuingCount             // 总排队人数
    ) {}

    /**
     * 获取客服的完整队列统计信息
     * 包括今日服务人数、排队人数、接待人数、留言数、转人工数等
     * 
     * @param agentUid 客服UID
     * @return 完整队列统计响应
     */
    public QueueAgentStatsResponse getAgentQueueStats(String agentUid) {
        if (!StringUtils.hasText(agentUid)) {
            return QueueAgentStatsResponse.builder()
                    .agentUid(agentUid)
                    .build();
        }

        String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);
        String agentQueueTopic = TopicUtils.getQueueTopicFromUid(agentUid);
        Optional<QueueEntity> agentQueueOpt = findByTopicAndDay(agentQueueTopic, today);

        // 获取排队统计
        AgentQueuingCount queuingCount = getAgentTotalQueuingCount(agentUid);

        // 如果客服队列不存在，返回基础统计
        if (agentQueueOpt.isEmpty()) {
            return QueueAgentStatsResponse.builder()
                    .agentUid(agentUid)
                    .queuingCount(queuingCount.totalQueuingCount())
                    .directQueuingCount(queuingCount.directQueuingCount())
                    .workgroupUnassignedCount(queuingCount.workgroupUnassignedCount())
                    .build();
        }

        QueueEntity agentQueue = agentQueueOpt.get();

        // KPI 统计（基于 QueueMemberEntity 聚合）
        var kpiStats = queueMemberRestService.computeAgentKpiStats(agentQueue.getUid());

        int totalCount = agentQueue.getTotalCount();
        int chattingCount = agentQueue.getChattingCount();
        int offlineCount = agentQueue.getOfflineCount();
        int closedCount = agentQueue.getClosedCount();
        int leaveMsgCount = agentQueue.getMessageLeaveCount();
        int robotToAgentCount = agentQueue.getRobotToAgentCount();
        int robotingCount = agentQueue.getRobotingCount();
        int agentServedCount = agentQueue.getAgentServedCount();
        List<Integer> threadsCountByHour = new ArrayList<>(agentQueue.getThreadsCountByHour());

        // log.debug("客服队列统计 - agentUid: {}, 总人数: {}, 排队: {}, 接待: {}, 留言: {}, 转人工: {}",
        //         agentUid, totalCount, queuingCount.totalQueuingCount(), chattingCount, leaveMsgCount, robotToAgentCount);

        return QueueAgentStatsResponse.builder()
                .agentUid(agentUid)
                .totalCount(totalCount)
                .queuingCount(queuingCount.totalQueuingCount())
                .directQueuingCount(queuingCount.directQueuingCount())
                .workgroupUnassignedCount(queuingCount.workgroupUnassignedCount())
                .chattingCount(chattingCount)
                .offlineCount(offlineCount)
                .closedCount(closedCount)
                .leaveMsgCount(leaveMsgCount)
                .robotToAgentCount(robotToAgentCount)
                .robotingCount(robotingCount)
                .agentServedCount(agentServedCount)
                .agentFirstResponseLength(kpiStats.agentFirstResponseLength())
                .agentAvgResponseLength(kpiStats.agentAvgResponseLength())
                .answerRate30s(kpiStats.answerRate30s())
                .agentReplyRate3m(kpiStats.agentReplyRate3m())
                .inquiryConversionRate(kpiStats.inquiryConversionRate())
                .dissatisfiedCount(kpiStats.dissatisfiedCount())
                .dissatisfiedRate(kpiStats.dissatisfiedRate())
                .threadsCountByHour(threadsCountByHour)
                .build();
    }

}