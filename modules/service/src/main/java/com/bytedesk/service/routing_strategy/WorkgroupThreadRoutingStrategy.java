/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-07-15 15:58:23
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-13 22:51:49
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.service.routing_strategy;

import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.bytedesk.ai.robot.RobotEntity;
import com.bytedesk.ai.robot.settings.RobotEntitlementResult;
import com.bytedesk.ai.robot.settings.RobotEntitlementService;
import com.bytedesk.ai.utils.ConvertAiUtils;
import com.bytedesk.core.constant.BytedeskConsts;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.config.BytedeskEventPublisher;
import com.bytedesk.core.message.IMessageSendService;
import com.bytedesk.core.message.MessageEntity;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.message.MessageRestService;
import com.bytedesk.core.message.content.WelcomeContent;
import com.bytedesk.core.message.enums.MessageTypeEnum;
import com.bytedesk.service.utils.WelcomeContentUtils;
import com.bytedesk.core.message.content.QueueContent;
import com.bytedesk.core.message.content.QueueNotification;
import com.bytedesk.core.message.content.RoutingPoolContent;
import com.bytedesk.core.message.content.RoutingPoolNotification;
import com.bytedesk.core.message.content.SystemContent;
import com.bytedesk.core.push.service.AgentPushGateService;
import com.bytedesk.core.push.service.PushMobileService;
import com.bytedesk.core.push.service.PushReachProperties;
import com.bytedesk.core.rbac.user.UserProtobuf;
import com.bytedesk.core.thread.ThreadRestService;
import com.bytedesk.core.thread.event.ThreadAgentOfflineEvent;
import com.bytedesk.core.thread.event.ThreadProcessCreateEvent;
import com.bytedesk.core.thread.event.ThreadTransferToAgentEvent;
import com.bytedesk.core.topic.TopicUtils;
import com.bytedesk.core.topic_subscription.TopicSubscriptionRestService;
import com.bytedesk.service.agent.AgentCapacityService;
import com.bytedesk.service.agent.AgentEntity;
import com.bytedesk.service.agent.AgentRestService;
import com.bytedesk.service.presence.PresenceFacadeService;
import com.bytedesk.service.queue.QueueEntity;
import com.bytedesk.service.queue.QueueService;
import com.bytedesk.service.queue_member.QueueMemberEntity;
import com.bytedesk.service.queue_member.QueueMemberRestService;
import com.bytedesk.service.queue_settings.QueueSettingsEntity;
import com.bytedesk.service.queue_settings.QueueTipTemplateUtils;
import com.bytedesk.service.utils.ServiceConvertUtils;
import com.bytedesk.service.utils.ThreadMessageUtil;
import com.bytedesk.core.enums.VisitorCallTypeEnum;
import com.bytedesk.service.visitor.VisitorRequest;
import com.bytedesk.service.visitor_thread.VisitorThreadService;
import com.bytedesk.service.visitor_thread.VisitorThreadTimeoutService;
import com.bytedesk.webrtc.webrtc.IWebrtcService;
import com.bytedesk.webrtc.webrtc.dto.WebrtcInviteRequest;
import com.bytedesk.service.worktime_settings.WorktimeService;
import com.bytedesk.service.worktime_settings.WorktimeSettingsResolver;
import com.bytedesk.service.worktime_settings.WorktimeSettingEntity;
import com.bytedesk.service.workgroup.WorkgroupEntity;
import com.bytedesk.service.workgroup.WorkgroupRestService;
import com.bytedesk.service.workgroup_settings.WorkgroupSettingsEntity;
import com.bytedesk.service.message_leave_settings.MessageLeaveSettingsEntity;
import com.bytedesk.core.thread.enums.ThreadTypeEnum;
import com.bytedesk.kbase.settings_service.ServiceSettingsResponseVisitor;
import com.bytedesk.core.thread.ThreadEntity;
import com.bytedesk.core.thread.ThreadContent;
import com.bytedesk.core.thread.enums.ThreadTransferStatusEnum;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.service.routing_pool.RoutingPoolRequest;
import com.bytedesk.service.routing_pool.RoutingPoolResponse;
import com.bytedesk.service.routing_pool.RoutingPoolRestService;
import com.bytedesk.service.routing_pool.RoutingPoolStatusEnum;
import com.bytedesk.service.routing_pool.RoutingPoolTypeEnum;
import com.bytedesk.service.workgroup_routing.WorkgroupRoutingModeEnum;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 工作组线程路由策略
 * 
 * <p>
 * 功能特点：
 * - 支持机器人优先接待，可转人工
 * - 智能路由决策：根据工作组配置、服务时间、客服在线状态等因素决定路由方向
 * - 支持排队管理和离线留言
 * - 支持强制转人工和机器人转人工
 * 
 * <p>
 * 路由决策流程：
 * 1. 检查现有会话状态
 * 2. 根据配置决定机器人或人工接待
 * 3. 处理排队和离线场景
 * 4. 支持会话状态转换
 * 
 * @author Jack Ning 270580156@qq.com
 * @since 1.0.0
 */
@Slf4j
@Component("workgroupThreadStrategy")
@AllArgsConstructor
public class WorkgroupThreadRoutingStrategy extends AbstractThreadRoutingStrategy {

    private final WorkgroupRestService workgroupRestService;
    private final ThreadRestService threadRestService;
    private final VisitorThreadService visitorThreadService;
    private final VisitorThreadTimeoutService visitorThreadTimeoutService;
    private final IMessageSendService messageSendService;
    private final QueueService queueService;
    private final QueueMemberRestService queueMemberRestService;
    private final MessageRestService messageRestService;
    private final AgentCapacityService agentCapacityService;
    private final BytedeskEventPublisher bytedeskEventPublisher;
    private final PresenceFacadeService presenceFacadeService;
    private final TopicSubscriptionRestService topicSubscriptionRestService;
    private final ObjectProvider<ThreadRoutingContext> threadRoutingContextProvider;
    private final AgentRestService agentRestService;
    private final RoutingPoolRestService routingPoolRestService;
    private final IWebrtcService webrtcService;
    private final WorktimeService worktimeService;
    private final WorktimeSettingsResolver worktimeSettingsResolver;
    private final RobotEntitlementService robotEntitlementService;
    private final ObjectProvider<PushMobileService> mobilePushProvider;
    private final AgentPushGateService agentPushGateService;
    private final PushReachProperties pushReachProperties;
    private final WorkgroupTagRoutingService tagRoutingService;
    private final WorkgroupRoutingTransaction routingTransaction;

    /**
     * AI 权益门控：判断组织当前是否允许进入大模型机器人对话
     * （/ai 菜单 enabled 且 组织 vipLevel >= /ai 菜单 vipLevel），
     * 未通过时由调用方降级为人工路由，不篡改工作组机器人配置。
     */
    private boolean isRobotEntitlementAllowed(WorkgroupEntity workgroup, String scene, String threadUid) {
        RobotEntitlementResult entitlement = robotEntitlementService.evaluate(workgroup.getOrgUid());
        if (!entitlement.allowed()) {
            log.info("AI 权益门控未通过，机器人路由降级为人工 - scene: {}, orgUid: {}, threadUid: {}, reason: {}, "
                    + "orgVipLevel: {}, menuVipLevel: {}, menuEnabled: {}",
                    scene, workgroup.getOrgUid(), threadUid, entitlement.reason(),
                    entitlement.orgVipLevel(), entitlement.menuVipLevel(), entitlement.menuEnabled());
            return false;
        }
        return true;
    }

    @Override
    protected ThreadRestService getThreadRestService() {
        return threadRestService;
    }

    @Override
    public MessageProtobuf createThread(VisitorRequest visitorRequest) {
        return executeWithExceptionHandling("create workgroup thread", visitorRequest.getSid(),
                () -> createWorkgroupThread(visitorRequest));
    }

    /**
     * 创建工作组会话
     * 
     * @param visitorRequest 访客请求
     * @return 消息协议对象
     */
    public MessageProtobuf createWorkgroupThread(VisitorRequest visitorRequest) {
        visitorRequest.setRoutingTags(visitorRequest.getRoutingTags());
        long startTime = System.currentTimeMillis();
        VisitorCallTypeEnum callType = normalizeCallType(visitorRequest);
        log.info("开始创建工作组线程 - visitorUid: {}, workgroupUid: {}, forceAgent: {}, callType: {}",
                visitorRequest.getUid(), visitorRequest.getSid(), visitorRequest.getForceAgent(), callType.name());

        // 1. 验证和获取工作组信息
        log.debug("步骤1: 开始获取工作组信息 - workgroupUid: {}", visitorRequest.getSid());
        WorkgroupEntity workgroup = getWorkgroupEntity(visitorRequest.getSid());
        log.info("步骤1完成: 成功获取工作组信息 - workgroupUid: {}, 可接待客服数(presence): {}",
            workgroup.getUid(), presenceFacadeService.countAvailableAgents(workgroup));

        // 2. 生成会话主题并检查现有会话
        log.debug("步骤2: 开始处理线程创建或获取");
        String visitorUidForTopic = resolveVisitorUidForThreadTopic(visitorRequest);
        ThreadEntity thread;
        if (StringUtils.hasText(visitorRequest.getRealtimeVoiceThreadUid())) {
            // AI 实时语音转人工：不按标准 topic 查找，而是校验访客回传的实时语音 thread 后复用（规划 2026-12-23 §3.3）
            thread = resolveRealtimeVoiceHandoffThread(visitorRequest, workgroup, callType);
        } else {
            String topic = TopicUtils.formatOrgWorkgroupThreadTopic(workgroup.getUid(), visitorUidForTopic);
            log.debug("生成工作组线程主题: {}", topic);
            thread = getOrCreateWorkgroupThread(visitorRequest, workgroup, topic);
        }
        log.info("步骤2完成: 线程处理完成 - threadUid: {}, 状态: {}, 是否新建: {}",
                thread.getUid(), thread.getStatus(), thread.isNew());

        // 3. 处理现有活跃会话
        log.debug("步骤3: 检查是否为现有活跃会话");
        MessageProtobuf existingThreadResult = handleExistingWorkgroupThread(visitorRequest, thread, workgroup,
                callType);
        if (existingThreadResult != null) {
            log.info("检测到现有活跃会话，直接返回 - threadUid: {}, 总耗时: {}ms",
                    thread.getUid(), System.currentTimeMillis() - startTime);
            return existingThreadResult;
        }

        // 4. 新会话路由决策
        log.debug("步骤4: 开始新会话路由决策");
        MessageProtobuf result = routeNewWorkgroupThread(visitorRequest, thread, workgroup, callType);
        log.info("创建工作组线程完成 - threadUid: {}, 总耗时: {}ms",
                thread.getUid(), System.currentTimeMillis() - startTime);
        return result;
    }

    /**
     * 获取工作组实体
     */
    private WorkgroupEntity getWorkgroupEntity(String workgroupUid) {
        long startTime = System.currentTimeMillis();
        log.debug("开始获取工作组实体 - workgroupUid: {}", workgroupUid);

        validateUid(workgroupUid, "Workgroup");

        Optional<WorkgroupEntity> workgroupOptional = workgroupRestService.findByUid(workgroupUid);
        if (!workgroupOptional.isPresent()) {
            log.error("工作组不存在 - workgroupUid: {}", workgroupUid);
            throw new IllegalArgumentException("Workgroup uid " + workgroupUid + " not found");
        }

        WorkgroupEntity workgroup = workgroupOptional.get();
        log.info("工作组实体获取完成 - workgroupUid: {}, 可接待客服数量(presence): {}, 耗时: {}ms",
            workgroup.getUid(), presenceFacadeService.countAvailableAgents(workgroup),
                System.currentTimeMillis() - startTime);
        return workgroup;
    }

    /**
     * 获取或创建工作组会话
     */
    private ThreadEntity getOrCreateWorkgroupThread(VisitorRequest visitorRequest, WorkgroupEntity workgroup,
            String topic) {
        // 当强制新建会话时，直接创建新会话，跳过复用逻辑
        if (Boolean.TRUE.equals(visitorRequest.getForceNewThread())) {
            log.debug("forceNewThread=true, creating new workgroup thread for topic: {}", topic);
            return visitorThreadService.createWorkgroupThread(visitorRequest, workgroup, topic);
        }

        log.debug("开始查询现有工作组线程 - topic: {}", topic);
        Optional<ThreadEntity> threadOptional = threadRestService.findFirstByTopicNotClosed(topic);
        if (threadOptional.isPresent()) {
            ThreadEntity existingThread = threadOptional.get();
            log.info("发现现有工作组线程 - threadUid: {}, 状态: {}, 创建时间: {}",
                    existingThread.getUid(), existingThread.getStatus(), existingThread.getCreatedAt());
            return existingThread;
        }

        // 创建新会话
        log.debug("未找到现有工作组线程，开始创建新线程");
        return visitorThreadService.createWorkgroupThread(visitorRequest, workgroup, topic);
    }

    /**
     * AI 实时语音转人工（规划 2026-12-23 §3.3 第 2 点）：校验访客回传的实时语音 thread 并复用。
     * 仅在 callType=WEBRTC 且 forceAgent=true 时接受；服务端逐项校验归属，任一不匹配明确拒绝，
     * 不退回标准 topic、不新建第二个会话。
     */
    private ThreadEntity resolveRealtimeVoiceHandoffThread(VisitorRequest visitorRequest, WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        String threadUid = visitorRequest.getRealtimeVoiceThreadUid().trim();
        if (callType != VisitorCallTypeEnum.WEBRTC || !Boolean.TRUE.equals(visitorRequest.getForceAgent())) {
            log.warn("realtimeVoiceThreadUid rejected: requires callType=WEBRTC and forceAgent=true - threadUid: {}",
                    threadUid);
            throw new IllegalArgumentException("realtimeVoiceThreadUid is only allowed for webrtc force-agent transfer");
        }
        Optional<ThreadEntity> threadOptional = threadRestService.findByUid(threadUid);
        if (threadOptional.isEmpty()) {
            throw new IllegalArgumentException("realtime voice thread not found: " + threadUid);
        }
        ThreadEntity thread = threadOptional.get();
        if (thread.isDeleted() || !ThreadTypeEnum.WORKGROUP.name().equals(thread.getType())) {
            throw new IllegalArgumentException("realtime voice thread is not an active workgroup thread: " + threadUid);
        }
        if (!workgroup.getOrgUid().equals(thread.getOrgUid())) {
            throw new IllegalArgumentException("realtime voice thread does not belong to org: " + threadUid);
        }
        ServiceSettingsResponseVisitor extra = parseRealtimeVoiceExtra(thread);
        if (extra == null || !Boolean.TRUE.equals(extra.getRealtimeVoice())) {
            throw new IllegalArgumentException("thread is not a realtime voice thread: " + threadUid);
        }
        String workgroupUidFromTopic = TopicUtils.getWorkgroupUidFromThreadTopic(thread.getTopic());
        if (StringUtils.hasText(workgroupUidFromTopic) && !workgroup.getUid().equals(workgroupUidFromTopic)) {
            throw new IllegalArgumentException("realtime voice thread does not belong to workgroup: " + threadUid);
        }
        // 匿名访客模型下 visitorUid 不是强凭证：此处校验的是"请求方声明的访客与 thread 创建时一致"，
        // 任一侧缺失即拒绝，不因缺信息而放行。防冒用不在本层承诺范围（见规划 §3.4）。
        String threadVisitorUid = resolveVisitorUidFromThread(thread);
        String requestVisitorUid = resolveVisitorUidForThreadTopic(visitorRequest);
        if (!StringUtils.hasText(threadVisitorUid) || !StringUtils.hasText(requestVisitorUid)) {
            throw new IllegalArgumentException(
                    "realtime voice handoff requires visitor identity on both thread and request: " + threadUid);
        }
        if (!threadVisitorUid.equals(requestVisitorUid)) {
            throw new IllegalArgumentException("realtime voice thread visitor mismatch: " + threadUid);
        }
        if (!thread.isRoboting()) {
            throw new IllegalArgumentException(
                    "realtime voice thread is not in roboting state for transfer: " + thread.getUid()
                            + ", status=" + thread.getStatus());
        }
        log.info("realtime voice handoff thread validated - threadUid: {}, workgroupUid: {}", thread.getUid(),
                workgroup.getUid());
        return thread;
    }

    private ServiceSettingsResponseVisitor parseRealtimeVoiceExtra(ThreadEntity thread) {
        if (thread == null || !StringUtils.hasText(thread.getExtra())) {
            return null;
        }
        try {
            return JSON.parseObject(thread.getExtra(), ServiceSettingsResponseVisitor.class);
        } catch (Exception e) {
            return null;
        }
    }

    /** 从 thread.user（访客 protobuf JSON）解析访客 UID */
    /**
     * 从 thread.user（VisitorProtobuf JSON）解析访客标识：优先 visitorUid，缺失时退回 uid。
     * 实时语音 thread 创建时两者均写入同一个值。
     */
    private String resolveVisitorUidFromThread(ThreadEntity thread) {
        if (thread == null || !StringUtils.hasText(thread.getUser())) {
            return null;
        }
        try {
            JSONObject user = JSON.parseObject(thread.getUser());
            String visitorUid = user.getString("visitorUid");
            return StringUtils.hasText(visitorUid) ? visitorUid : user.getString("uid");
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 处理现有工作组会话
     * 
     * @return 如果是现有活跃会话则返回相应消息，否则返回null继续新会话流程
     */
    private MessageProtobuf handleExistingWorkgroupThread(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        log.debug("开始处理现有工作组会话 - threadUid: {}, 状态: {}", thread.getUid(), thread.getStatus());

        if (thread.isNew()) {
            log.debug("线程处于新建状态，继续路由流程");
            return null; // 继续新会话流程
        }

        if (thread.isRoboting()) {
            log.info("发现现有机器人会话，进入机器人处理流程");
            return handleExistingRobotThread(visitorRequest, thread, workgroup);
        }

        if (thread.isChatting()) {
            log.info("发现现有聊天会话，进入聊天处理流程");
            return handleExistingChatThread(visitorRequest, thread, workgroup);
        }

        if (thread.isQueuing()) {
            log.info("发现现有排队会话，检查是否可直接接入空闲客服");
            return handleExistingQueuingWorkgroupThread(visitorRequest, thread, workgroup, callType);
        }

        if (thread.isOffline()) {
            log.info("发现现有离线会话，进入离线处理流程");
            return handleExistingOfflineThread(visitorRequest, thread, workgroup, callType);
        }

        log.debug("线程状态不匹配任何已知处理流程，继续新会话流程 - 状态: {}", thread.getStatus());
        return null; // 其他状态继续新会话流程
    }

    /**
     * 处理现有排队会话：刷新/重入时，如果此刻存在空闲客服则直接接入，否则继续排队。
     */
    private MessageProtobuf handleExistingQueuingWorkgroupThread(VisitorRequest visitorRequest,
            ThreadEntity threadFromRequest,
            WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        if (threadFromRequest.getTagRoutingEvaluated() != null && callType == VisitorCallTypeEnum.TEXT
                && !routingTransaction.isActive()) {
            return routingTransaction.execute(threadFromRequest.getUid(), latest -> {
                if (!latest.isQueuing()) {
                    return handleExistingWorkgroupThread(visitorRequest, latest, workgroup, callType);
                }
                return handleExistingQueuingWorkgroupThreadLocked(visitorRequest, latest, workgroup, callType);
            });
        }
        return handleExistingQueuingWorkgroupThreadLocked(visitorRequest, threadFromRequest, workgroup, callType);
    }

    private MessageProtobuf handleExistingQueuingWorkgroupThreadLocked(VisitorRequest visitorRequest,
            ThreadEntity threadFromRequest, WorkgroupEntity workgroup, VisitorCallTypeEnum callType) {

        // MANUAL 模式：排队态仅表示“等待手动接入”，不自动分配客服
        if (WorkgroupRoutingModeEnum.MANUAL.name().equalsIgnoreCase(workgroup.getRoutingMode())) {
            ThreadEntity latest = getThreadByUid(threadFromRequest.getUid());
            // 发起口径旁路：该分支不经过 routeToAgent，强制转人工在此入池等待也计一次
            if (shouldProcessForceTransfer(visitorRequest, latest)) {
                emitRobotToAgentSystemMessage(latest);
                markRobotToAgentRequested(latest);
            }
            if (Boolean.FALSE.equals(latest.getTagRoutingEvaluated())
                    && shouldProcessForceTransfer(visitorRequest, latest)) {
                return routeToManualRoutingPool(visitorRequest, latest, workgroup, callType);
            }
            return getWorkgroupRoutingPoolMessage(visitorRequest, latest);
        }

        // 以最新线程状态为准，避免并发下重复接入
        ThreadEntity latestThread = getThreadByUid(threadFromRequest.getUid());
        if (!latestThread.isQueuing()) {
            log.info("排队线程状态已变化，按最新状态返回 - threadUid: {}, status: {}",
                    latestThread.getUid(), latestThread.getStatus());
            return handleExistingWorkgroupThread(visitorRequest, latestThread, workgroup, callType);
        }

        // 关键词触发/强制转人工：需要确保该线程真实入队并对客服端可见
        boolean forceTransfer = shouldProcessForceTransfer(visitorRequest, latestThread);

        // 不在服务时间内，保持当前排队（避免刷新时意外切换流程）
        if (!resolveIsInServiceTime(visitorRequest, workgroup)) {
            if (forceTransfer) {
                emitRobotToAgentSystemMessage(latestThread);
                // 发起口径：非服务时间降级为离线留言前记录请求事实
                markRobotToAgentRequested(latestThread);
                log.info("关键词/强制转人工命中非服务时间，按正常转人工逻辑降级为离线留言 - threadUid: {}", latestThread.getUid());
                return routeToOfflineMessage(visitorRequest, latestThread, workgroup);
            }
            log.debug("不在服务时间内，继续返回排队消息 - threadUid: {}", latestThread.getUid());
            return getWorkgroupQueueMessage(visitorRequest, latestThread);
        }

        List<AgentEntity> availableAgents = presenceFacadeService.getAvailableAgentsForCallType(workgroup, callType);
        if (availableAgents == null || availableAgents.isEmpty()) {
            if (forceTransfer) {
                emitRobotToAgentSystemMessage(latestThread);
                // 发起口径：无在线客服降级（备用路由/离线留言）前记录请求事实
                markRobotToAgentRequested(latestThread);
                log.info("关键词/强制转人工时无在线可用客服，复用正常转人工逻辑降级 - threadUid: {}", latestThread.getUid());
                return routeToBackupOrOffline(visitorRequest, latestThread, workgroup, callType);
            }
            log.debug("当前无在线可用客服，继续排队 - threadUid: {}", latestThread.getUid());
            return getWorkgroupQueueMessage(visitorRequest, latestThread);
        }

        AgentEntity availableAgentWithCapacity = (forceTransfer
                ? selectFirstRoutingTagAgent(latestThread, workgroup, callType) : Optional.<AgentEntity>empty())
                .orElseGet(() -> agentCapacityService.findAvailableAgentWithCapacity(
                        workgroup, latestThread, availableAgents));
        QueueMemberEntity queueMemberEntity = null;
        if (availableAgentWithCapacity == null) {
            log.debug("当前无空闲客服(均满员)，继续排队 - threadUid: {}", latestThread.getUid());
            if (forceTransfer) {
                // 若此前仅被动标记为 QUEUING（例如关键词监听器提前切状态），这里确保队列成员存在
                queueMemberEntity = queueService.enqueueWorkgroup(latestThread, null, workgroup, visitorRequest);
                handleForceAgentTransfer(visitorRequest, latestThread, queueMemberEntity);
                return handleQueuedWorkgroupWithoutAgent(visitorRequest, latestThread, workgroup, queueMemberEntity);
            }
            return getWorkgroupQueueMessage(visitorRequest, latestThread);
        }

        log.info("排队会话检测到空闲客服，准备直接接入 - threadUid: {}, agentUid: {}",
                latestThread.getUid(), availableAgentWithCapacity.getUid());

        // 复用已有队列成员，并把 agentQueue 绑定到该成员（不产生重复入队）
        queueMemberEntity = queueService.enqueueWorkgroup(
                latestThread, availableAgentWithCapacity.toUserProtobuf(), workgroup, visitorRequest);

        // 关键词/强制转人工场景：补齐“转人工事件”，确保客服端能主动收到会话变化
        if (forceTransfer) {
            handleForceAgentTransfer(visitorRequest, latestThread, queueMemberEntity);
        }

        return handleAvailableWorkgroup(visitorRequest, latestThread, availableAgentWithCapacity, queueMemberEntity);
    }

    /**
     * 关键词触发转人工时，listener 可能先把线程标记为 QUEUING 并设置 TRANSFER_PENDING。
     * 此处统一判断是否需要按“强制转人工”路径补齐事件/通知。
     */
    private boolean shouldProcessForceTransfer(VisitorRequest visitorRequest, ThreadEntity thread) {
        if (thread != null && Boolean.TRUE.equals(thread.getTagRoutingEvaluated())) {
            return false;
        }
        if (visitorRequest != null && visitorRequest.getForceAgent()) {
            return true;
        }
        String transferStatus = thread != null ? thread.getTransferStatus() : null;
        return StringUtils.hasText(transferStatus)
                && ThreadTransferStatusEnum.TRANSFER_PENDING.name().equalsIgnoreCase(transferStatus);
    }

    /**
     * 处理现有机器人会话
     */
    private MessageProtobuf handleExistingRobotThread(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup) {
        log.info("Found existing robot thread");

        if (!visitorRequest.getForceAgent()) {
            // 重新初始化机器人会话
            RobotEntity robotEntity = workgroup.getSettings() != null
                    && workgroup.getSettings().getRobotSettings() != null
                            ? workgroup.getSettings().getRobotSettings().getRobot()
                            : null;
            if (robotEntity != null) {
                // AI 权益门控：权益不通过时不再续接机器人会话，与 forceAgent 路径一致返回 null，
                // 由后续 routeNewWorkgroupThread → routeToAgent 走现有人工降级链
                if (!isRobotEntitlementAllowed(workgroup, "existing_robot_thread", thread.getUid())) {
                    return null;
                }
                thread = visitorThreadService.reInitWorkgroupThreadExtra(visitorRequest, thread, workgroup);
                // 使用精简版存储机器人信息，避免 prompt 过长导致字段超限
                String robotString = ConvertAiUtils.convertToRobotProtobufBasicString(robotEntity);
                thread.setRobot(robotString);
                ThreadEntity savedThread = saveThread(thread);

                log.info("Continuing existing robot thread: {}", thread.getTopic());
                return getRobotContinueMessage(robotEntity, savedThread);
            }
        }
        // 强制转人工的情况下继续后续流程
        return null;
    }

    /**
     * 处理现有聊天会话
     */
    private MessageProtobuf handleExistingChatThread(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup) {
        log.info("Found existing chat thread");

        // 重新初始化会话
        thread = visitorThreadService.reInitWorkgroupThreadExtra(visitorRequest, thread, workgroup);
        log.info("Continuing existing chat thread: {}", thread.getTopic());
        return getWorkgroupContinueMessage(visitorRequest, thread);
    }

    /**
     * 处理现有离线会话
     */
    private MessageProtobuf handleExistingOfflineThread(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        log.info("Found existing offline thread");

        // 如果没有可用客服，继续使用现有离线会话
        if (presenceFacadeService.getAvailableAgentsForCallType(workgroup, callType).isEmpty()) {
            return null; // 继续使用现有会话
        }
        return null; // 有可用客服时重新路由
    }

    /**
     * 路由新工作组会话
     */
    private MessageProtobuf routeNewWorkgroupThread(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        log.debug("开始新工作组会话路由决策 - threadUid: {}, workgroupUid: {}",
                thread.getUid(), workgroup.getUid());

        // 决定路由方向：机器人 or 人工
        boolean shouldUseRobot = shouldRouteToRobot(visitorRequest, workgroup, callType);
        if (shouldUseRobot) {
            log.info("命中机器人路由条件，直接路由到机器人 - workgroupUid: {}", workgroup.getUid());
            return routeToRobot(visitorRequest, thread, workgroup);
        } else {
            log.info("路由到人工客服处理");
            return routeToAgent(visitorRequest, thread, workgroup, callType);
        }
    }

    /**
     * 判断是否应该路由到机器人
     */
    private boolean shouldRouteToRobot(VisitorRequest visitorRequest, WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        log.debug("开始机器人路由决策判断");

        if (callType == VisitorCallTypeEnum.WEBRTC
                || callType == VisitorCallTypeEnum.PHONE) {
            return false;
        }

        // 强制转人工
        if (visitorRequest.getForceAgent()) {
            log.info("用户强制要求转人工，不使用机器人");
            return false;
        }

        // 检查机器人配置和服务时间
        boolean isOffline = !presenceFacadeService.hasAvailableAgents(workgroup);
        boolean isInServiceTime = resolveIsInServiceTime(visitorRequest, workgroup);

        log.debug("路由决策参数 - 工作组离线状态: {}, 在服务时间内: {}",
                isOffline, isInServiceTime);

        boolean transferToRobot = false;
        if (workgroup.getSettings() != null && workgroup.getSettings().getRobotSettings() != null) {
            boolean defaultRobot = Boolean.TRUE.equals(workgroup.getSettings().getRobotSettings().getDefaultRobot());
            boolean offlineRobot = !defaultRobot
                && Boolean.TRUE.equals(workgroup.getSettings().getRobotSettings().getOfflineRobot());
            boolean nonWorktimeRobot = Boolean.TRUE
                .equals(workgroup.getSettings().getRobotSettings().getNonWorktimeRobot());

            transferToRobot = defaultRobot || (offlineRobot && isOffline)
                    || (nonWorktimeRobot && !isInServiceTime);
            log.debug(
                "机器人设置决策结果: {}, defaultRobot: {}, offlineRobot: {}, nonWorktimeRobot: {}, offWorktime: {}",
                transferToRobot, defaultRobot, offlineRobot, nonWorktimeRobot, !isInServiceTime);
        }

        if (transferToRobot) {
            RobotEntity robot = workgroup.getSettings() != null && workgroup.getSettings().getRobotSettings() != null
                    ? workgroup.getSettings().getRobotSettings().getRobot()
                    : null;
            if (robot != null) {
                // AI 权益门控：/ai 菜单 enabled 且 组织 vipLevel >= /ai 菜单 vipLevel，
                // 未通过则降级为人工路由（复用现有 routeToAgent 降级链）
                if (!isRobotEntitlementAllowed(workgroup, "new_thread", null)) {
                    return false;
                }
            log.info("满足机器人路由条件，将路由到机器人 - robotUid: {}, offline: {}, in service time: {}",
                robot.getUid(), isOffline, isInServiceTime);
                return true;
            } else {
                log.warn("机器人路由条件满足但未找到机器人实体 - workgroupUid: {}", workgroup.getUid());
            }
        } else {
            log.debug("不满足机器人路由条件，将路由到人工客服");
        }

        return false;
    }

    /**
     * 路由到机器人
     */
    private MessageProtobuf routeToRobot(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup) {
        RobotEntity robot = workgroup.getSettings() != null && workgroup.getSettings().getRobotSettings() != null
                ? workgroup.getSettings().getRobotSettings().getRobot()
                : null;
        if (robot == null) {
            throw new IllegalStateException("Workgroup robot not found");
        }

        // 重新初始化会话
        thread = visitorThreadService.reInitWorkgroupThreadExtra(visitorRequest, thread, workgroup);

        return routeToRobot(visitorRequest, thread, robot, workgroup);
    }

    /**
     * 路由到人工客服
     */
    private MessageProtobuf routeToAgent(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        if (thread.getTagRoutingEvaluated() != null && callType == VisitorCallTypeEnum.TEXT
                && !routingTransaction.isActive()) {
            return routingTransaction.execute(thread.getUid(), latest -> {
                if (latest.isChatting() || latest.isQueuing()) {
                    return handleExistingWorkgroupThread(visitorRequest, latest, workgroup, callType);
                }
                if (latest.isClosed()) {
                    throw new IllegalStateException("Workgroup thread closed during allocation; retry with a new session");
                }
                return routeToAgentLocked(visitorRequest, latest, workgroup, callType);
            });
        }
        return routeToAgentLocked(visitorRequest, thread, workgroup, callType);
    }

    private MessageProtobuf routeToAgentLocked(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup, VisitorCallTypeEnum callType) {
        if (thread.getTagRoutingEvaluated() != null) {
            visitorRequest.setRoutingTags(thread.getRoutingTagSnapshot());
        }
        log.debug("开始路由到人工客服 - threadUid: {}, workgroupUid: {}",
                thread.getUid(), workgroup.getUid());

        if (shouldProcessForceTransfer(visitorRequest, thread)) {
            emitRobotToAgentSystemMessage(thread);
            // 发起口径：请求已通过校验并进入路由，无论后续离线/排队/满员/溢出均计一次转人工
            markRobotToAgentRequested(thread);
        }

        // 检查是否在工作时间内
        boolean isInServiceTime = resolveIsInServiceTime(visitorRequest, workgroup);
        log.debug("服务时间检查 - 是否在服务时间内: {}", isInServiceTime);

        if (!isInServiceTime) {
            log.info("不在服务时间内，路由到离线留言");
            return routeToOfflineMessage(visitorRequest, thread, workgroup);
        }

        return routeToAgentDuringServiceTime(visitorRequest, thread, workgroup, callType);
    }

    /**
     * 机器人转人工发起事实（发起口径）：
     * 请求通过校验进入人工路由即持久化标记，不等待人工接入成功；
     * 幂等：成员存在则复用并异步保存，布尔只 false->true、时间保留首次值（实体侧保证）。
     * 覆盖非服务时间、无在线客服、MANUAL 路由池、全忙排队、溢出留言等所有后续分支。
     */
    private void markRobotToAgentRequested(ThreadEntity thread) {
        if (thread == null || !StringUtils.hasText(thread.getUid())) {
            return;
        }
        try {
            queueMemberRestService.findByThreadUid(thread.getUid()).ifPresent(member -> {
                member.transferRobotToAgent();
                saveRoutingQueueMember(member);
            });
        } catch (Exception e) {
            log.warn("Failed to mark robot-to-agent request fact - threadUid: {}, error: {}",
                    thread.getUid(), e.getMessage(), e);
            if (routingTransaction.isActive()) {
                throw new IllegalStateException("Could not persist robot-to-agent request fact", e);
            }
        }
    }

    /**
     * 在服务时间内分配客服并根据在线/负载状态进行路由
     */
    private MessageProtobuf routeToAgentDuringServiceTime(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        log.debug("在服务时间内，开始选择客服");

        if (WorkgroupRoutingModeEnum.MANUAL.name().equalsIgnoreCase(workgroup.getRoutingMode())) {
            log.info("Workgroup routingMode=MANUAL, divert to routing_pool - workgroupUid: {}, threadUid: {}",
                    workgroup.getUid(), thread.getUid());
            return routeToManualRoutingPool(visitorRequest, thread, workgroup, callType);
        }

        List<AgentEntity> availableAgents = presenceFacadeService.getAvailableAgentsForCallType(workgroup, callType);
        if (availableAgents.isEmpty()) {
            log.info("无在线客服可用，降级为离线留言");
            return routeToBackupOrOffline(visitorRequest, thread, workgroup, callType);
        }

        // 首先判断是否有空闲客服（有接待名额的客服）
        long selectStartTime = System.currentTimeMillis();
        AgentEntity availableAgentWithCapacity = selectFirstRoutingTagAgent(thread, workgroup, callType)
                .orElseGet(() -> agentCapacityService.findAvailableAgentWithCapacity(workgroup, thread,
                        availableAgents));
        log.info("空闲客服查找完成 - 耗时: {}ms, 找到空闲客服: {}",
                System.currentTimeMillis() - selectStartTime, availableAgentWithCapacity != null);

        // 如果所有客服都满员，需要排队，入队时不设置 agent
        if (availableAgentWithCapacity == null) {
            log.info("所有在线客服均已满员，进入排队流程 - workgroupUid: {}, 在线客服数: {}",
                    workgroup.getUid(), availableAgents.size());
            return handleAllAgentsFullQueuing(visitorRequest, thread, workgroup);
        }

        // 有空闲客服，可以直接接入
        log.info("找到空闲客服，准备直接接入 - agentUid: {}, agentName: {}",
                availableAgentWithCapacity.getUid(), availableAgentWithCapacity.getNickname());

        // 加入队列（此时设置 agent，因为有空闲客服可以直接接入）
        log.debug("开始将线程加入工作组队列");
        long enqueueStartTime = System.currentTimeMillis();
        QueueMemberEntity queueMemberEntity = queueService.enqueueWorkgroup(thread,
                availableAgentWithCapacity.toUserProtobuf(),
                workgroup, visitorRequest);
        QueueEntity workgroupQueue = queueMemberEntity.getWorkgroupQueue();
        log.info("工作组队列加入完成 - queueMemberUid: {}, 耗时: {}ms", queueMemberEntity.getUid(),
                System.currentTimeMillis() - enqueueStartTime);

        QueueSettingsEntity queueSettings = getWorkgroupQueueSettings(visitorRequest, workgroup);
        if (shouldForceLeaveMessage(workgroupQueue, queueSettings)) {
            int queuingCount = workgroupQueue != null ? workgroupQueue.getQueuingCount() : 0;
            int maxWaiting = resolveMaxWaiting(queueSettings);
            log.info(
                    "Workgroup queue limit reached, diverting to leave message - workgroupUid: {}, queueSize: {}, maxWaiting: {}",
                    workgroup.getUid(), queuingCount, maxWaiting);
            // 发起口径：溢出留言提前返回，不经过后续 handleForceAgentTransfer，此处补记请求事实
            if (shouldProcessForceTransfer(visitorRequest, thread)) {
                markRobotToAgentRequested(thread);
            }
            return handleRoutingQueueOverflow(thread, queueMemberEntity);
        }

        if (visitorRequest.getForceAgent()) {
            log.debug("处理强制转人工标记");
            handleForceAgentTransfer(visitorRequest, thread, queueMemberEntity);
        }

        // 直接进入接待流程
        log.info("客服有接待名额，进入接待流程 - agentUid: {}, agentName {}", availableAgentWithCapacity.getUid(),
                availableAgentWithCapacity.getNickname());
        return handleAvailableWorkgroup(visitorRequest, thread, availableAgentWithCapacity, queueMemberEntity);
    }

    /**
     * MANUAL 模式：会话进入路由池等待客服手动接入。
     */
    private MessageProtobuf routeToManualRoutingPool(VisitorRequest visitorRequest, ThreadEntity threadFromRequest,
            WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {

        // 重新初始化会话 extra 等（保持与常规人工路径一致）
        ThreadEntity thread = visitorThreadService.reInitWorkgroupThreadExtra(visitorRequest, threadFromRequest,
                workgroup);

        String tip = resolveManualRoutingTip(workgroup);

        // 先写入 routing_pool（name 使用 threadUid，避免 name+orgUid+type 去重造成覆盖）
        RoutingPoolRequest routingPoolRequest = RoutingPoolRequest.builder()
                .name("manual_" + thread.getUid())
                .description(tip)
                .type(RoutingPoolTypeEnum.MANUAL_THREAD.name())
                .status(RoutingPoolStatusEnum.WAITING.name())
                .level(LevelEnum.ORGANIZATION.name())
                .orgUid(thread.getOrgUid())
                .workgroupUid(workgroup.getUid())
                .threadUid(thread.getUid())
                .threadTopic(thread.getTopic())
                .userJson(thread.getUser() != null ? thread.getUser() : null)
                .build();

        RoutingPoolResponse routingPool = routingPoolRestService.createSystemRoutingPool(routingPoolRequest);

        // 设置线程为 QUEUING（用于 acceptByAgent 校验）并写入结构化 ThreadContent
        RoutingPoolContent content = RoutingPoolContent.builder()
                .content(tip)
                .routingPoolUid(routingPool != null ? routingPool.getUid() : null)
                .threadUid(thread.getUid())
                .serverTimestamp(System.currentTimeMillis())
                .build();

        thread.setQueuing().setContent(ThreadContent.of(MessageTypeEnum.ROUTING_POOL, tip, content.toJson()).toJson());
        ThreadEntity savedThread = saveThread(thread);

        // 保证所有会话 thread 在 queue_member 中都有唯一记录（MANUAL 路由池也必须存在 QueueMember）
        try {
            if (savedThread != null) {
                queueService.enqueueWorkgroup(savedThread, null, workgroup, visitorRequest);
            }
        } catch (Exception e) {
            log.warn("MANUAL routing pool enqueueWorkgroup failed - threadUid: {}, workgroupUid: {}, error: {}",
                    savedThread != null ? savedThread.getUid() : null,
                    workgroup != null ? workgroup.getUid() : null,
                    e.getMessage(), e);
            if (routingTransaction.isActive()) {
                throw new IllegalStateException("Could not enqueue manual workgroup routing", e);
            }
        }

        // 同步订阅 topic（含 internal），避免首条消息因订阅延迟而丢失
        subscribeAfterRoutingCommit(savedThread);

        // 发布事件
        routingTransaction.afterCommit(
                () -> bytedeskEventPublisher.publishEvent(new ThreadProcessCreateEvent(this, savedThread)));

        // 发送访客侧“等待手动接入”消息
        MessageProtobuf visitorMsg = ThreadMessageUtil.getThreadRoutingPoolMessage(content, savedThread);
        sendAfterRoutingCommit(visitorMsg);

        // 通知工作组内所有在线可用客服
        routingTransaction.afterCommit(
                () -> notifyAvailableAgentsOfRoutingPool(workgroup, savedThread, routingPool, content, callType));

        return visitorMsg;
    }

    private String resolveManualRoutingTip(WorkgroupEntity workgroup) {
        if (workgroup != null && workgroup.getSettings() != null
                && StringUtils.hasText(workgroup.getSettings().getManualRoutingTip())) {
            return workgroup.getSettings().getManualRoutingTip();
        }
        return I18Consts.I18N_WORKGROUP_MANUAL_ROUTING_POOL_WAITING_TIP;
    }

    private void notifyAvailableAgentsOfRoutingPool(WorkgroupEntity workgroup, ThreadEntity thread,
            RoutingPoolResponse routingPool, RoutingPoolContent content, VisitorCallTypeEnum callType) {
        List<AgentEntity> availableAgents = presenceFacadeService.getAvailableAgentsForCallType(workgroup, callType);
        if (availableAgents == null || availableAgents.isEmpty()) {
            log.debug("工作组暂无在线可用客服，不发送路由池通知 - workgroupUid: {}", workgroup.getUid());
            return;
        }

        for (AgentEntity agent : availableAgents) {
            try {
                ThreadEntity agentNoticeThread = queueMemberRestService.createAgentQueueThread(agent);

                try {
                    subscribeThreadTopics(agentNoticeThread, topicSubscriptionRestService);
                } catch (Exception e) {
                    log.debug("Failed to subscribe agent notice thread topic - agentUid: {}, error: {}", agent.getUid(),
                            e.getMessage());
                }

                UserProtobuf visitor = null;
                try {
                    if (StringUtils.hasText(thread.getUser())) {
                        visitor = UserProtobuf.fromJson(thread.getUser());
                    }
                } catch (Exception ignore) {
                    // ignore
                }

                RoutingPoolNotification payload = RoutingPoolNotification.builder()
                        .routingPoolUid(routingPool != null ? routingPool.getUid()
                                : (content != null ? content.getRoutingPoolUid() : null))
                        .threadUid(thread.getUid())
                        .threadTopic(thread.getTopic())
                        .workgroupUid(workgroup.getUid())
                        .serverTimestamp(System.currentTimeMillis())
                        .user(visitor)
                        .build();

                MessageProtobuf agentNoticeMessage = ThreadMessageUtil.getAgentRoutingPoolNoticeMessage(payload,
                        agentNoticeThread);
                messageSendService.sendProtobufMessage(agentNoticeMessage);

                log.info("工作组路由池通知已发送 - workgroupUid: {}, agentUid: {}, routingPoolUid: {}",
                        workgroup.getUid(), agent.getUid(), payload.getRoutingPoolUid());
            } catch (Exception e) {
                log.error("工作组路由池通知发送失败 - workgroupUid: {}, agentUid: {}, error: {}",
                        workgroup.getUid(), agent.getUid(), e.getMessage(), e);
            }
        }

        // 补推：向「离线但有推送能力」的坐席发送移动端推送（规划 2026-10-13 §4.5）
        notifyOfflineAgentsViaPush(workgroup, thread,
                availableAgents != null ? availableAgents : java.util.Collections.emptyList(),
                "thread_routing_pool", 0);
    }

    private MessageProtobuf getWorkgroupRoutingPoolMessage(VisitorRequest visitorRequest, ThreadEntity thread) {
        RoutingPoolContent rpc = null;
        try {
            ThreadContent tc = ThreadContent.fromStored(thread.getContent());
            String payload = tc != null ? tc.getPayload() : thread.getContent();
            if (payload != null && payload.trim().startsWith("{")) {
                rpc = JSON.parseObject(payload, RoutingPoolContent.class);
            }
        } catch (Exception e) {
            log.debug("Parse routing pool content failed, fallback to text - threadUid: {}, error: {}", thread.getUid(),
                    e.getMessage());
        }
        if (rpc == null) {
            rpc = RoutingPoolContent.builder()
                    .content(ThreadContent.fromStored(thread.getContent()) != null
                            ? ThreadContent.fromStored(thread.getContent()).getDisplayText()
                            : (thread.getContent() != null ? thread.getContent()
                                    : I18Consts.I18N_WORKGROUP_MANUAL_ROUTING_POOL_WAITING_TIP))
                    .threadUid(thread.getUid())
                    .serverTimestamp(System.currentTimeMillis())
                    .build();
        }
        return ThreadMessageUtil.getThreadRoutingPoolMessage(rpc, thread);
    }

    private MessageProtobuf tryRouteToBackup(VisitorRequest visitorRequest, WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        if (visitorRequest == null || workgroup == null) {
            return null;
        }
        if (isBackupHopExceeded(visitorRequest)) {
            return null;
        }
        MessageLeaveSettingsEntity settings = resolveEffectiveMessageLeaveSettings(visitorRequest, workgroup);
        if (settings == null) {
            return null;
        }

        // 1) 备选客服
        if (Boolean.TRUE.equals(settings.getMessageLeaveBackupAgentEnabled())
                && StringUtils.hasText(settings.getMessageLeaveBackupAgentUid())) {
            try {
                Optional<AgentEntity> backupAgentOpt = agentRestService
                        .findByUid(settings.getMessageLeaveBackupAgentUid());
                if (backupAgentOpt.isPresent()
                        && presenceFacadeService.isAgentOnlineAndAvailableForCallType(backupAgentOpt.get(), callType)) {
                    VisitorRequest backupReq = buildBackupRequest(visitorRequest,
                            settings.getMessageLeaveBackupAgentUid(), ThreadTypeEnum.AGENT);
                    log.info("Workgroup all offline, divert to backup agent - fromWorkgroupUid: {}, backupAgentUid: {}",
                            workgroup.getUid(), settings.getMessageLeaveBackupAgentUid());
                    return threadRoutingContextProvider.getObject().createCsThread(backupReq);
                }
            } catch (Exception e) {
                log.warn("Divert to backup agent failed - backupAgentUid: {}, error: {}",
                        settings.getMessageLeaveBackupAgentUid(), e.getMessage());
            }
        }

        // 2) 备选工作组
        if (Boolean.TRUE.equals(settings.getMessageLeaveBackupWorkgroupEnabled())
                && StringUtils.hasText(settings.getMessageLeaveBackupWorkgroupUid())
                && !settings.getMessageLeaveBackupWorkgroupUid().equals(workgroup.getUid())) {
            try {
                VisitorRequest backupReq = buildBackupRequest(visitorRequest,
                        settings.getMessageLeaveBackupWorkgroupUid(), ThreadTypeEnum.WORKGROUP);
                log.info(
                        "Workgroup all offline, divert to backup workgroup - fromWorkgroupUid: {}, backupWorkgroupUid: {}",
                        workgroup.getUid(), settings.getMessageLeaveBackupWorkgroupUid());
                return threadRoutingContextProvider.getObject().createCsThread(backupReq);
            } catch (Exception e) {
                log.warn("Divert to backup workgroup failed - backupWorkgroupUid: {}, error: {}",
                        settings.getMessageLeaveBackupWorkgroupUid(), e.getMessage());
            }
        }

        return null;
    }

    private MessageLeaveSettingsEntity resolveEffectiveMessageLeaveSettings(VisitorRequest visitorRequest,
            WorkgroupEntity workgroup) {
        WorkgroupSettingsEntity wgSettings = workgroup.getSettings();
        if (wgSettings == null) {
            return null;
        }
        boolean useDraft = isDraftEnabled(visitorRequest);
        if (useDraft && wgSettings.getDraftMessageLeaveSettings() != null) {
            return wgSettings.getDraftMessageLeaveSettings();
        }
        if (wgSettings.getMessageLeaveSettings() != null) {
            return wgSettings.getMessageLeaveSettings();
        }
        return wgSettings.getDraftMessageLeaveSettings();
    }

    private boolean isBackupHopExceeded(VisitorRequest visitorRequest) {
        try {
            String extra = visitorRequest.getExtra();
            if (!StringUtils.hasText(extra)) {
                return false;
            }
            JSONObject obj = JSON.parseObject(extra);
            Integer hop = obj != null ? obj.getInteger("backupHop") : null;
            return hop != null && hop >= 1;
        } catch (Exception e) {
            return false;
        }
    }

    private VisitorRequest buildBackupRequest(VisitorRequest original, String sid, ThreadTypeEnum type) {
        VisitorRequest backup = new VisitorRequest();
        BeanUtils.copyProperties(original, backup);
        backup.setSid(sid);
        backup.setForceNewThread(Boolean.TRUE);
        backup.setExtra(incrementBackupHop(original.getExtra()));
        if (type == ThreadTypeEnum.AGENT) {
            backup.setAgentType();
        } else if (type == ThreadTypeEnum.WORKGROUP) {
            backup.setWorkgroupType();
        }
        return backup;
    }

    private String incrementBackupHop(String extra) {
        try {
            JSONObject obj = StringUtils.hasText(extra) ? JSON.parseObject(extra) : new JSONObject();
            if (obj == null) {
                obj = new JSONObject();
            }
            Integer hop = obj.getInteger("backupHop");
            obj.put("backupHop", hop == null ? 1 : hop + 1);
            return obj.toJSONString();
        } catch (Exception e) {
            return extra;
        }
    }

    /**
     * 处理所有客服满员时的排队逻辑
     * 入队时不设置 agent，等待有客服空闲时再分配
     */
    private MessageProtobuf handleAllAgentsFullQueuing(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup) {
        // 加入队列时不设置 agent（传入 null）
        log.debug("开始将线程加入工作组队列（无指定客服）");
        long enqueueStartTime = System.currentTimeMillis();
        QueueMemberEntity queueMemberEntity = queueService
                .enqueueWorkgroup(thread, null, workgroup, visitorRequest);
        QueueEntity workgroupQueue = queueMemberEntity.getWorkgroupQueue();
        log.info("工作组队列加入完成（排队等待分配）- queueMemberUid: {}, 耗时: {}ms", queueMemberEntity.getUid(),
                System.currentTimeMillis() - enqueueStartTime);

        QueueSettingsEntity queueSettings = getWorkgroupQueueSettings(visitorRequest, workgroup);
        if (shouldForceLeaveMessage(workgroupQueue, queueSettings)) {
            int queuingCount = workgroupQueue != null ? workgroupQueue.getQueuingCount() : 0;
            int maxWaiting = resolveMaxWaiting(queueSettings);
            log.info(
                    "Workgroup queue limit reached, diverting to leave message - workgroupUid: {}, queueSize: {}, maxWaiting: {}",
                    workgroup.getUid(), queuingCount, maxWaiting);
            // 发起口径：全忙排队溢出留言提前返回，此处补记请求事实
            if (shouldProcessForceTransfer(visitorRequest, thread)) {
                markRobotToAgentRequested(thread);
            }
            return handleRoutingQueueOverflow(thread, queueMemberEntity);
        }

        if (visitorRequest.getForceAgent()) {
            log.debug("处理强制转人工标记");
            handleForceAgentTransfer(visitorRequest, thread, queueMemberEntity);
        }

        // 进入排队流程（无指定客服）
        log.info("所有客服满员，进入排队等待 - workgroupUid: {}", workgroup.getUid());
        return handleQueuedWorkgroupWithoutAgent(visitorRequest, thread, workgroup, queueMemberEntity);
    }

    /**
     * 处理排队（无指定客服）
     */
    private MessageProtobuf handleQueuedWorkgroupWithoutAgent(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup, QueueMemberEntity queueMemberEntity) {
        log.info("处理排队（无指定客服）- workgroupUid: {}", workgroup.getUid());

        // 获取最新线程状态
        ThreadEntity latestThread = getThreadByUid(thread.getUid());

        // 获取排队配置
        QueueSettingsEntity queueSettings = getWorkgroupQueueSettings(visitorRequest, workgroup);
        int avgWaitTimePerPerson = queueSettings != null && queueSettings.getAvgWaitTimePerPerson() != null
                ? queueSettings.getAvgWaitTimePerPerson()
                : QueueTipTemplateUtils.DEFAULT_AVG_WAIT_TIME_PER_PERSON;

        // 生成排队消息文本（使用模板）
        QueueEntity workgroupQueue = queueMemberEntity.getWorkgroupQueue();
        int queuingCount = workgroupQueue != null ? workgroupQueue.getQueuingCount() : 0;
        boolean forceTransferQueueTip = shouldProcessForceTransfer(visitorRequest, latestThread);
        int aheadCount = forceTransferQueueTip ? Math.max(queuingCount - 1, 0) : queuingCount;
        boolean readyTipOnly = forceTransferQueueTip && aheadCount == 0;
        String queueContentText = readyTipOnly
                ? QueueTipTemplateUtils.resolveTemplate(queueSettings, 0, queuingCount, avgWaitTimePerPerson)
                : forceTransferQueueTip
                        ? QueueTipTemplateUtils.resolveTemplate(queueSettings, aheadCount, queuingCount,
                                avgWaitTimePerPerson)
                        : generateWorkgroupQueueMessage(visitorRequest, workgroup, queuingCount, avgWaitTimePerPerson);

        // 计算等待时间
        int waitSeconds = aheadCount * avgWaitTimePerPerson;
        String estimatedWaitTime = QueueTipTemplateUtils.formatWaitTime(waitSeconds);

        // 构建结构化 QueueContent
        QueueContent.QueueContentBuilder<?, ?> builder = QueueContent.builder()
                .content(queueContentText)
                .queueSize(queuingCount)
                .serverTimestamp(System.currentTimeMillis());
        if (!readyTipOnly) {
            builder.position(aheadCount)
                    .waitSeconds(waitSeconds)
                    .estimatedWaitTime(estimatedWaitTime);
        }
        QueueContent queueContent = builder.build();

        // 设置线程状态（ThreadContent + payload=QueueContent JSON）
        latestThread.setQueuing().setContent(
                ThreadContent.of(MessageTypeEnum.QUEUE, queueContentText, queueContent.toJson()).toJson());

        // 保存线程
        ThreadEntity savedThread = saveThread(latestThread);

        // 同步订阅 topic（含 internal），避免首条排队消息因订阅延迟而丢失
        subscribeAfterRoutingCommit(savedThread);

        // 发布事件
        routingTransaction.afterCommit(
                () -> bytedeskEventPublisher.publishEvent(new ThreadProcessCreateEvent(this, savedThread)));

        // 发送结构化排队消息
        MessageProtobuf messageProtobuf = ThreadMessageUtil.getThreadQueueMessage(queueContent, savedThread);
        sendAfterRoutingCommit(messageProtobuf);

        routingTransaction.afterCommit(() -> notifyAvailableAgentsOfQueue(workgroup, savedThread, queueMemberEntity,
                queuingCount, waitSeconds, visitorRequest.formatCallType()));

        return messageProtobuf;
    }

    /**
     * 向工作组内在线可用客服广播排队通知
     */
    private void notifyAvailableAgentsOfQueue(WorkgroupEntity workgroup, ThreadEntity queuedThread,
            QueueMemberEntity queueMemberEntity, int queuingCount, int waitSeconds,
            VisitorCallTypeEnum callType) {
        List<AgentEntity> availableAgents = presenceFacadeService.getAvailableAgentsForCallType(workgroup, callType);
        if (availableAgents == null || availableAgents.isEmpty()) {
            log.debug("工作组暂无在线可用客服，不发送排队通知 - workgroupUid: {}", workgroup.getUid());
            return;
        }

        for (AgentEntity agent : availableAgents) {
            try {
                ThreadEntity agentQueueThread = queueMemberRestService.createAgentQueueThread(agent);

                // 确保客服已订阅其排队通知线程 topic，避免通知丢失（同步 best-effort）
                try {
                    subscribeThreadTopics(agentQueueThread, topicSubscriptionRestService);
                } catch (Exception e) {
                    log.debug("Failed to subscribe agent queue thread topic - agentUid: {}, error: {}", agent.getUid(),
                            e.getMessage());
                }

                QueueNotification queueNotification = QueueNotification.builder()
                        .queueMemberUid(queueMemberEntity.getUid())
                        .threadUid(queuedThread.getUid())
                        .threadTopic(queuedThread.getTopic())
                        .position(queuingCount)
                        .queueSize(queuingCount)
                        .estimatedWaitMs((long) waitSeconds * 1000)
                        .serverTimestamp(System.currentTimeMillis())
                        .user(queuedThread.getUser())
                        .build();

                MessageProtobuf agentNoticeMessage = ThreadMessageUtil
                        .getAgentQueueNoticeMessage(queueNotification, agentQueueThread);
                messageSendService.sendProtobufMessage(agentNoticeMessage);

                log.info("工作组排队通知已发送 - workgroupUid: {}, agentUid: {}, queueMemberUid: {}",
                        workgroup.getUid(), agent.getUid(), queueMemberEntity.getUid());
            } catch (Exception e) {
                log.error("工作组排队通知发送失败 - workgroupUid: {}, agentUid: {}, error: {}",
                        workgroup.getUid(), agent.getUid(), e.getMessage(), e);
            }
        }

        // 补推：向「离线但有推送能力」的坐席发送移动端推送（规划 2026-10-13 §4.5）
        notifyOfflineAgentsViaPush(workgroup, queuedThread,
                availableAgents != null ? availableAgents : java.util.Collections.emptyList(),
                "thread_queue", queuingCount);
    }

    /**
     * 向工作组内「离线 + AVAILABLE + 有推送绑定」的坐席补发移动端推送。
     *
     * <p>不改变路由语义：仅补通知，不把离线坐席加入分配候选（属 2026-09-20 规划阶段 1）。
     * 节流：workgroup 维度 60s 窗口，避免大工作组重复轰炸。
     *
     * @param onlineAgents   已收到站内通知的在线坐席集合（补推时排除）
     * @param reachType      触达类型：thread_queue（排队）/ thread_routing_pool（路由池）
     * @param queuingCount   排队位置（路由池场景传 0）
     */
    private void notifyOfflineAgentsViaPush(WorkgroupEntity workgroup, ThreadEntity thread,
            List<AgentEntity> onlineAgents, String reachType, int queuingCount) {
        if (!pushReachProperties.getThreadQueue().isEnabled()) {
            return;
        }
        PushMobileService mobilePush = mobilePushProvider.getIfAvailable();
        if (mobilePush == null) {
            log.debug("离线坐席补推跳过：无 PushMobileService bean（社区版）");
            return;
        }

        java.util.Set<String> onlineAgentUids = new java.util.HashSet<>();
        for (AgentEntity agent : onlineAgents) {
            onlineAgentUids.add(agent.getUid());
        }

        String visitorNickname = resolveThreadUserNickname(thread);
        String title = "thread_queue".equals(reachType) ? "新访客请求" : "新会话待接入";
        String body = queuingCount > 0
                ? String.format("访客 %s 正在排队（第 %d 位）", visitorNickname, queuingCount)
                : String.format("访客 %s 正在等待接入", visitorNickname);

        for (AgentEntity agent : workgroup.getAgents()) {
            if (agent == null || onlineAgentUids.contains(agent.getUid())) {
                continue;
            }
            // 仅推坐席状态 AVAILABLE 的（离线但未下班的移动端坐席）
            if (!Boolean.TRUE.equals(agent.isAvailable())) {
                continue;
            }
            try {
                String agentUserUid = agent.getMember() != null && agent.getMember().getUser() != null
                        ? agent.getMember().getUser().getUid()
                        : null;
                if (!org.springframework.util.StringUtils.hasText(agentUserUid)) {
                    continue;
                }
                // 离线判定 + workgroup 维度节流；无推送绑定时 provider 内部短路（记录 failure）
                if (!agentPushGateService.shouldPush(agentUserUid, workgroup.getUid())) {
                    continue;
                }
                java.util.Map<String, String> extras = new java.util.HashMap<>();
                extras.put("type", reachType);
                extras.put("threadUid", thread.getUid());
                extras.put("threadTopic", thread.getTopic());
                extras.put("workgroupUid", workgroup.getUid());
                extras.put("orgUid", thread.getOrgUid());
                // 发送方（访客）uid：推送记录 sender 列 + 客户端深链可用
                extras.put("senderUid", resolveThreadUserUid(thread));
                extras.put("serverTimestamp", String.valueOf(System.currentTimeMillis()));
                mobilePush.pushNotificationToUser(agentUserUid, title, body, thread.getUid(), reachType, extras);
                log.info("离线坐席补推已发送 - reachType: {}, workgroupUid: {}, agentUid: {}", reachType, workgroup.getUid(), agent.getUid());
            } catch (Exception e) {
                log.error("离线坐席补推失败 - reachType: {}, workgroupUid: {}, agentUid: {}, error: {}",
                        reachType, workgroup.getUid(), agent.getUid(), e.getMessage(), e);
            }
        }
    }

    private String resolveThreadUserNickname(ThreadEntity thread) {
        if (thread == null || !org.springframework.util.StringUtils.hasText(thread.getUser())) {
            return "访客";
        }
        try {
            UserProtobuf user = UserProtobuf.fromJson(thread.getUser());
            return user != null && org.springframework.util.StringUtils.hasText(user.getNickname())
                    ? user.getNickname()
                    : "访客";
        } catch (Exception e) {
            return "访客";
        }
    }

    /** thread.user（访客）uid：推送记录 sender 列 + 客户端深链可用 */
    private String resolveThreadUserUid(ThreadEntity thread) {
        if (thread == null || !org.springframework.util.StringUtils.hasText(thread.getUser())) {
            return null;
        }
        try {
            UserProtobuf user = UserProtobuf.fromJson(thread.getUser());
            return user != null ? user.getUid() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 不满足服务时间或无在线客服时，统一进入离线留言流程
     */
    private MessageProtobuf routeToOfflineMessage(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup) {
        AgentEntity messageLeaveAgent = workgroup.getMessageLeaveAgent();
        if (messageLeaveAgent == null) {
            log.error("离线留言接待客服不存在，请配置工作组留言接待客服 - workgroupUid: {}", workgroup.getUid());
            throw new IllegalStateException("Workgroup message leave agent not found");
        }
        log.debug("使用离线留言接待客服 - agentUid: {}", messageLeaveAgent.getUid());
        QueueMemberEntity queueMemberEntity = queueService
                .enqueueWorkgroup(thread, messageLeaveAgent.toUserProtobuf(), workgroup, visitorRequest);
        return getOfflineMessage(visitorRequest, thread, messageLeaveAgent, workgroup, queueMemberEntity);
    }

    /**
     * 处理强制转人工
     */
    private void handleForceAgentTransfer(VisitorRequest visitorRequest, ThreadEntity thread,
            QueueMemberEntity queueMemberEntity) {
        if (thread != null && Boolean.TRUE.equals(thread.getTagRoutingEvaluated())) {
            return;
        }
        boolean forceTransfer = visitorRequest != null && Boolean.TRUE.equals(visitorRequest.getForceAgent());
        boolean pendingTransfer = thread != null
                && StringUtils.hasText(thread.getTransferStatus())
                && ThreadTransferStatusEnum.TRANSFER_PENDING.name().equalsIgnoreCase(thread.getTransferStatus());
        if (!forceTransfer && !pendingTransfer) {
            return;
        }

        log.info("Processing force agent transfer - threadUid: {}, forceAgent: {}, transferStatus: {}",
                thread != null ? thread.getUid() : null,
                forceTransfer,
                thread != null ? thread.getTransferStatus() : null);

        // 发布转人工事件
        routingTransaction.afterCommit(
                () -> bytedeskEventPublisher.publishEvent(new ThreadTransferToAgentEvent(this, thread)));

        // 更新队列状态
        if (queueMemberEntity != null) {
            queueMemberEntity.transferRobotToAgent();
            saveRoutingQueueMember(queueMemberEntity);
        }

        emitRobotToAgentSystemMessage(thread);
    }

    private void emitRobotToAgentSystemMessage(ThreadEntity thread) {
        if (thread == null || !StringUtils.hasText(thread.getUid())) {
            return;
        }

        Optional<MessageEntity> latestMessageOptional = messageRestService.findLatestByThreadUid(thread.getUid());
        if (latestMessageOptional.isPresent()) {
            MessageEntity latestMessage = latestMessageOptional.get();
            if (isRobotToAgentTipMessage(latestMessage)) {
                return;
            }
        }

        MessageEntity message = ThreadMessageUtil.getThreadSystemMessage(I18Consts.I18N_ROBOT_TO_AGENT_TIP, thread);
        messageRestService.save(message);
        MessageProtobuf messageProtobuf = ServiceConvertUtils.convertToMessageProtobuf(message, thread);
        sendAfterRoutingCommit(messageProtobuf);
    }

    /**
     * 判断消息是否已是"机器人转人工"系统提示。
     *
     * <p>
     * content 历史上直接存储 i18n key，现在存储 SystemContent JSON
     * （{"content":"i18n.robot.to.agent.tip","title":"...","type":"SYSTEM"}），
     * 需同时兼容两种格式，否则同一次转人工流程中 routeToAgent 与 handleForceAgentTransfer
     * 各发送一次，去重判断永远不命中，导致重复落库两条相同提示。
     */
    private boolean isRobotToAgentTipMessage(MessageEntity message) {
        if (message == null || !MessageTypeEnum.SYSTEM.name().equalsIgnoreCase(message.getType())) {
            return false;
        }
        String content = message.getContent();
        if (!StringUtils.hasText(content)) {
            return false;
        }
        if (I18Consts.I18N_ROBOT_TO_AGENT_TIP.equals(content)) {
            return true;
        }
        // SystemContent.fromJson 对非 JSON 字符串有兜底（原串作为 content），且不会抛异常
        SystemContent systemContent = SystemContent.fromJson(content);
        return systemContent != null
                && I18Consts.I18N_ROBOT_TO_AGENT_TIP.equals(systemContent.getContent());
    }

    /**
     * 处理可用工作组客服
     */
    private MessageProtobuf handleAvailableWorkgroup(VisitorRequest visitorRequest, ThreadEntity threadFromRequest,
            AgentEntity agentEntity,
            QueueMemberEntity queueMemberEntity) {
        log.info("Handling available workgroup agent: {}", agentEntity.getNickname());

        // 获取最新线程状态
        ThreadEntity thread = getThreadByUid(threadFromRequest.getUid());

        // 设置欢迎内容和线程状态
        String welcomeTip = getAgentWelcomeMessage(visitorRequest, agentEntity);
        thread.setUserUid(agentEntity.getUid());
        WelcomeContent welcomeContent = WelcomeContentUtils.buildAgentWelcomeContent(agentEntity, welcomeTip);
        String welcomePayload = welcomeContent != null ? welcomeContent.toJson() : null;
        thread.setChatting().setContent(ThreadContent.of(MessageTypeEnum.WELCOME, welcomeTip, welcomePayload).toJson());

        // 设置线程所有者
        setThreadOwner(thread, agentEntity);

        // 设置客服信息
        UserProtobuf agentProtobuf = agentEntity.toUserProtobuf();
        thread.setAgent(agentProtobuf.toJson());

        // 关键词触发转人工：成功分配客服后将 pending -> accepted，避免一直停留在待处理状态
        if (StringUtils.hasText(thread.getTransferStatus())
                && ThreadTransferStatusEnum.TRANSFER_PENDING.name().equalsIgnoreCase(thread.getTransferStatus())) {
            thread.setTransferStatus(ThreadTransferStatusEnum.TRANSFER_ACCEPTED.name());
        }

        // 保存线程
        ThreadEntity savedThread = saveThread(thread);

        // 同步订阅 topic（含 internal），放在发消息之前，避免首条离线消息丢失
        subscribeAfterRoutingCommit(savedThread);

        // 更新队列状态为自动接受
        updateQueueMemberForAgentAccept(queueMemberEntity);

        // 发布事件
        // publishWorkgroupThreadEvents(savedThread);

        // 发送欢迎消息（结构化 WelcomeContent）
        MessageProtobuf messageProtobuf = ThreadMessageUtil.getThreadWelcomeMessage(welcomeContent, savedThread);
        sendAfterRoutingCommit(messageProtobuf);

        // 音视频接入意图：客服接入成功后自动发起邀请（失败不影响文本会话主流程）
        routingTransaction.afterCommit(
                () -> triggerAutoCallInviteIfNeeded(visitorRequest, savedThread, agentEntity));

        return messageProtobuf;
    }

    private VisitorCallTypeEnum normalizeCallType(VisitorRequest visitorRequest) {
        VisitorCallTypeEnum callType = visitorRequest != null ? visitorRequest.formatCallType()
                : VisitorCallTypeEnum.TEXT;
        if (visitorRequest == null) {
            return callType;
        }
        visitorRequest.setCallType(callType.name());
        visitorRequest.setExtra(mergeCallTypeToExtra(visitorRequest.getExtra(), callType.name()));
        return callType;
    }

    private String mergeCallTypeToExtra(String extra, String callType) {
        try {
            JSONObject obj = StringUtils.hasText(extra) ? JSON.parseObject(extra) : new JSONObject();
            if (obj == null) {
                obj = new JSONObject();
            }
            obj.put("callType", callType);
            return obj.toJSONString();
        } catch (Exception e) {
            return extra;
        }
    }

    private void triggerAutoCallInviteIfNeeded(VisitorRequest visitorRequest, ThreadEntity thread, AgentEntity agent) {
        if (visitorRequest == null || thread == null || agent == null) {
            return;
        }
        if (Boolean.TRUE.equals(visitorRequest.getVisitorInitiatedCall())) {
            // 访客端自行发起邀请（TTS 实时语音转人工等），服务端不再自动呼叫，避免重复邀请
            log.debug("skip workgroup auto call invite: visitor initiated call, threadUid={}", thread.getUid());
            return;
        }
        if (!visitorRequest.shouldTriggerWebrtcInvite()) {
            return;
        }
        String inviteVideoMode = visitorRequest.resolveWebrtcInviteVideoMode();

        String callerUid = resolveVisitorUidForThreadTopic(visitorRequest);
        if (!StringUtils.hasText(callerUid) || !StringUtils.hasText(agent.getUid())) {
            log.warn("skip workgroup auto call invite: invalid caller/callee, threadUid={}, callerUid={}, calleeUid={}",
                    thread.getUid(), callerUid, agent.getUid());
            return;
        }

        try {
            WebrtcInviteRequest inviteRequest = new WebrtcInviteRequest();
            inviteRequest.setThreadUid(thread.getUid());
            inviteRequest.setCallerUid(callerUid);
            inviteRequest.setCalleeUid(agent.getUid());
            inviteRequest.setCallType(VisitorCallTypeEnum.WEBRTC);
            inviteRequest.setVideoMode(inviteVideoMode);
            webrtcService.invite(inviteRequest);
            log.info(
                    "workgroup auto call invite sent, threadUid={}, callType={}, videoMode={}, callerUid={}, calleeUid={}",
                    thread.getUid(), VisitorCallTypeEnum.WEBRTC.name(), inviteVideoMode, callerUid, agent.getUid());
        } catch (Exception e) {
            log.warn("workgroup auto call invite failed, threadUid={}, callType={}, videoMode={}, reason={}",
                    thread.getUid(), VisitorCallTypeEnum.WEBRTC.name(), inviteVideoMode, e.getMessage());
        }
    }

    /**
     * 获取离线消息
     */
    public MessageProtobuf getOfflineMessage(VisitorRequest visitorRequest, ThreadEntity threadFromRequest,
            AgentEntity agentEntity, WorkgroupEntity workgroup, QueueMemberEntity queueMemberEntity) {
        log.info("Handling offline message for agent: {}", agentEntity.getNickname());

        // 获取最新线程状态
        ThreadEntity thread = getThreadByUid(threadFromRequest.getUid());
        thread = visitorThreadService.reInitWorkgroupThreadExtra(visitorRequest, thread, workgroup);

        // 设置离线内容
        String offlineContent = getWorkgroupOfflineMessage(visitorRequest, workgroup);
        thread.setOffline()
                .setContent(ThreadContent.of(MessageTypeEnum.LEAVE_MSG, offlineContent, offlineContent).toJson());

        // 设置客服信息
        UserProtobuf agentProtobuf = agentEntity.toUserProtobuf();
        thread.setAgent(agentProtobuf.toJson());

        // 保存线程
        ThreadEntity savedThread = saveThread(thread);

        // 更新队列状态为离线
        queueMemberEntity.setAgentOffline(true);
        saveRoutingQueueMember(queueMemberEntity);

        // 创建离线消息
        MessageEntity message = ThreadMessageUtil.getThreadOfflineMessage(offlineContent, savedThread);
        messageRestService.save(message);

        // 发送离线消息
        MessageProtobuf messageProtobuf = ServiceConvertUtils.convertToMessageProtobuf(message, savedThread);
        sendAfterRoutingCommit(messageProtobuf);

        // 发布离线事件
        routingTransaction.afterCommit(
                () -> bytedeskEventPublisher.publishEvent(new ThreadAgentOfflineEvent(this, savedThread)));

        return messageProtobuf;
    }

    /**
     * 路由到机器人
     */
    public MessageProtobuf routeToRobot(VisitorRequest visitorRequest, ThreadEntity threadFromRequest,
            RobotEntity robotEntity, WorkgroupEntity workgroup) {

        validateThread(threadFromRequest, "route to robot");
        if (robotEntity == null) {
            throw new IllegalArgumentException("RobotEntity must not be null");
        }

        // 获取最新线程状态
        ThreadEntity thread = getThreadByUid(threadFromRequest.getUid());

        // 加入队列
        UserProtobuf robotProtobuf = robotEntity.toUserProtobuf();
        QueueMemberEntity queueMemberEntity = queueService
                .enqueueWorkgroup(thread, robotProtobuf, workgroup, visitorRequest);
        log.info("Robot enqueued to queue: {}", queueMemberEntity.getUid());

        // 设置机器人接待状态
        String welcomeContent = getRobotWelcomeMessage(visitorRequest, robotEntity);
        WelcomeContent wc = WelcomeContentUtils.buildRobotWelcomeContent(robotEntity, welcomeContent);
        String welcomePayload = wc != null ? wc.toJson() : null;
        thread.setUserUid(robotEntity.getUid());
        thread.setRoboting()
                .setContent(ThreadContent.of(MessageTypeEnum.WELCOME, welcomeContent, welcomePayload).toJson());

        // 回切机器人接待时，清理人工接待残留状态，避免 RobotService 误判为“正在转人工”而跳过回复
        thread.setAgent(BytedeskConsts.EMPTY_JSON_STRING);
        thread.setTransfer(BytedeskConsts.EMPTY_JSON_STRING);
        thread.setTransferStatus(ThreadTransferStatusEnum.NONE.name());

        // 设置机器人信息（使用精简版，避免 prompt 过长导致字段超限）
        String robotString = ConvertAiUtils.convertToRobotProtobufBasicString(robotEntity);
        thread.setRobot(robotString);

        // 保存线程
        ThreadEntity savedThread = saveThread(thread);
        // 更新队列状态
        updateQueueMemberForRobotAccept(queueMemberEntity);
        // 发布事件
        bytedeskEventPublisher.publishEvent(new ThreadProcessCreateEvent(this, savedThread));

        // 创建欢迎消息（结构化 WelcomeContent）
        MessageEntity message = ThreadMessageUtil.getThreadRobotWelcomeMessage(wc, savedThread);
        messageRestService.save(message);

        return ServiceConvertUtils.convertToMessageProtobuf(message, savedThread);
    }

    /**
     * 获取工作组继续对话消息
     */
    private MessageProtobuf getWorkgroupContinueMessage(VisitorRequest visitorRequest, ThreadEntity thread) {
        UserProtobuf user = JSON.parseObject(thread.getAgent(), UserProtobuf.class);
        log.info("Getting workgroup continue message for user: {}", user.getNickname());

        // 继续会话
        MessageProtobuf messageProtobuf = ThreadMessageUtil.getThreadContinueMessage(user, thread);

        // 微信公众号等渠道不能重复推送"继续会话"消息
        if (!visitorRequest.isWeChat()) {
            messageSendService.sendProtobufMessage(messageProtobuf);
        }

        return messageProtobuf;
    }

    /**
     * 获取工作组排队消息
     */
    private MessageProtobuf getWorkgroupQueueMessage(VisitorRequest visitorRequest, ThreadEntity thread) {

        // 线程content通常为结构化QueueContent JSON；解析失败则降级为仅文本
        QueueContent qc = null;
        try {
            ThreadContent tc = ThreadContent.fromStored(thread.getContent());
            String payload = tc != null ? tc.getPayload() : thread.getContent();
            if (payload != null && payload.trim().startsWith("{")) {
                qc = JSON.parseObject(payload, QueueContent.class);
            }
        } catch (Exception e) {
            log.debug("Parse queue content failed, fallback to text - threadUid: {}, error: {}", thread.getUid(),
                    e.getMessage());
        }
        if (qc == null) {
            qc = QueueContent.builder()
                    .content(ThreadContent.fromStored(thread.getContent()) != null
                            ? ThreadContent.fromStored(thread.getContent()).getDisplayText()
                            : thread.getContent())
                    .serverTimestamp(System.currentTimeMillis())
                    .build();
        }
        return ThreadMessageUtil.getThreadQueueMessage(qc, thread);
    }

    /**
     * 获取机器人继续对话消息
     */
    private MessageProtobuf getRobotContinueMessage(RobotEntity robotEntity, ThreadEntity thread) {
        validateThread(thread, "get robot continue message");

        WelcomeContent wc = WelcomeContentUtils.buildRobotWelcomeContent(robotEntity);
        MessageEntity message = ThreadMessageUtil.getThreadRobotWelcomeMessage(wc, thread);
        messageRestService.save(message);

        return ServiceConvertUtils.convertToMessageProtobuf(message, thread);
    }

    // ==================== 辅助方法 ====================

    /**
     * 获取客服欢迎消息
     */
    private boolean isDraftEnabled(VisitorRequest visitorRequest) {
        return visitorRequest != null && Boolean.TRUE.equals(visitorRequest.getDraft());
    }

    private String getAgentWelcomeMessage(VisitorRequest visitorRequest, AgentEntity agentEntity) {
        String customMessage = null;
        boolean useDraft = isDraftEnabled(visitorRequest);
        if (agentEntity.getSettings() != null) {
            if (useDraft && agentEntity.getSettings().getDraftServiceSettings() != null) {
                customMessage = agentEntity.getSettings().getDraftServiceSettings().getWelcomeTip();
            }
            if (!StringUtils.hasText(customMessage) && agentEntity.getSettings().getServiceSettings() != null) {
                customMessage = agentEntity.getSettings().getServiceSettings().getWelcomeTip();
            }
        }
        return getValidWelcomeMessage(customMessage);
    }

    /**
     * 获取机器人欢迎消息
     */
    private String getRobotWelcomeMessage(VisitorRequest visitorRequest, RobotEntity robotEntity) {
        String customMessage = null;
        boolean useDraft = isDraftEnabled(visitorRequest);
        if (robotEntity.getSettings() != null) {
            if (useDraft && robotEntity.getSettings().getDraftServiceSettings() != null) {
                customMessage = robotEntity.getSettings().getDraftServiceSettings().getWelcomeTip();
            }
            if (!StringUtils.hasText(customMessage) && robotEntity.getSettings().getServiceSettings() != null) {
                customMessage = robotEntity.getSettings().getServiceSettings().getWelcomeTip();
            }
        }
        return getValidWelcomeMessage(customMessage);
    }

    /**
     * 获取工作组离线消息
     */
    private String getWorkgroupOfflineMessage(VisitorRequest visitorRequest, WorkgroupEntity workgroup) {
        // 非工作时间提示优先（用于“营业时间外”场景）
        if (!resolveIsInServiceTime(visitorRequest, workgroup)) {
            WorktimeSettingEntity worktimeSettings = resolveEffectiveWorktimeSettings(visitorRequest, workgroup);
            if (worktimeSettings != null && StringUtils.hasText(worktimeSettings.getNonWorktimeTip())) {
                return worktimeSettings.getNonWorktimeTip();
            }
        }

        String customMessage = null;
        boolean useDraft = isDraftEnabled(visitorRequest);
        if (workgroup.getSettings() != null) {
            if (useDraft && workgroup.getSettings().getDraftMessageLeaveSettings() != null) {
                customMessage = workgroup.getSettings().getDraftMessageLeaveSettings().getMessageLeaveTip();
            }
            if (!StringUtils.hasText(customMessage) && workgroup.getSettings().getMessageLeaveSettings() != null) {
                customMessage = workgroup.getSettings().getMessageLeaveSettings().getMessageLeaveTip();
            }
        }
        if (customMessage == null || customMessage.isEmpty()) {
            customMessage = I18Consts.I18N_WORKGROUP_OFFLINE_FALLBACK_MESSAGE;
        }
        return customMessage;
    }

    /**
     * 获取工作组排队配置
     */
    private QueueSettingsEntity getWorkgroupQueueSettings(VisitorRequest visitorRequest, WorkgroupEntity workgroup) {
        if (workgroup.getSettings() == null) {
            return null;
        }
        boolean useDraft = isDraftEnabled(visitorRequest);
        if (useDraft && workgroup.getSettings().getDraftQueueSettings() != null) {
            return workgroup.getSettings().getDraftQueueSettings();
        }
        QueueSettingsEntity settings = workgroup.getSettings().getQueueSettings();
        if (settings == null) {
            settings = workgroup.getSettings().getDraftQueueSettings();
        }
        return settings;
    }

    private boolean shouldForceLeaveMessage(QueueEntity queue, QueueSettingsEntity settings) {
        if (queue == null) {
            return false;
        }
        int limit = resolveMaxWaiting(settings);
        return limit > 0 && queue.getQueuingCount() >= limit;
    }

    private int resolveMaxWaiting(QueueSettingsEntity settings) {
        if (settings == null) {
            return QueueSettingsEntity.DEFAULT_MAX_WAITING;
        }
        return settings.resolveMaxWaiting();
    }

    /**
     * 生成工作组排队消息（使用模板）
     * 
     * @param workgroup            工作组实体
     * @param queuingCount         当前排队人数
     * @param avgWaitTimePerPerson 每人平均等待时长（秒）
     * @return 替换模板变量后的排队提示语
     */
    private String generateWorkgroupQueueMessage(VisitorRequest visitorRequest, WorkgroupEntity workgroup,
            int queuingCount, int avgWaitTimePerPerson) {
        log.debug("开始生成工作组排队消息 - workgroupUid: {}, 排队数: {}", workgroup.getUid(), queuingCount);

        QueueSettingsEntity queueSettings = getWorkgroupQueueSettings(visitorRequest, workgroup);
        if (queueSettings != null && StringUtils.hasText(queueSettings.getQueueTip())) {
            log.debug("使用自定义排队提示语模板 - workgroupUid: {}, 模板: {}", workgroup.getUid(), queueSettings.getQueueTip());
        }

        // 使用模板工具类解析并替换变量
        String queueMessage = QueueTipTemplateUtils.resolveTemplate(
                queueSettings,
                queuingCount, // position = 排队人数（前面的人）
                queuingCount, // queueSize = 当前队列总人数
                avgWaitTimePerPerson);

        log.info("工作组排队消息生成完成 - workgroupUid: {}, 排队数: {}, 消息: {}",
                workgroup.getUid(), queuingCount, queueMessage);
        return queueMessage;
    }

    /**
     * 设置线程所有者
     */
    private void setThreadOwner(ThreadEntity thread, AgentEntity agentEntity) {
        if (agentEntity.getMember() != null) {
            log.debug("Setting owner for thread: {}", agentEntity.getMember().getUser().getNickname());
            thread.setOwner(agentEntity.getMember().getUser());
        } else {
            log.warn("AgentEntity {} does not have a member associated, owner will not be set.", agentEntity.getUid());
            throw new IllegalStateException("AgentEntity member not found, cannot set owner for thread.");
        }
    }

    /**
     * 更新队列成员状态为客服自动接受
     */
    private void updateQueueMemberForAgentAccept(QueueMemberEntity queueMemberEntity) {
        try {
            queueMemberEntity.agentAutoAcceptThread();
            // queueMemberEntity 来自 queueService.enqueueWorkgroup，可能已脱离持久化上下文，
            // 必须显式异步保存，否则 agentAcceptedAt/agentAcceptType 不会落库，
            // 导致 acceptedThreadCount、接通率、机器人转人工数等指标少算（与 updateQueueMemberForRobotAccept 保持一致）
            saveRoutingQueueMember(queueMemberEntity);

            log.debug("Updated queue member status for agent auto-accept: {}", queueMemberEntity.getUid());
        } catch (Exception e) {
            log.error("Failed to update queue member for agent auto-accept: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to update queue member status", e);
        }
    }

    /**
     * 更新队列成员状态为机器人自动接受
     */
    private void updateQueueMemberForRobotAccept(QueueMemberEntity queueMemberEntity) {
        try {
            if (queueMemberEntity.getRobotAcceptedAt() != null
                    && StringUtils.hasText(queueMemberEntity.getRobotAcceptType())) {
                log.debug("Skip duplicate robot auto-accept update for queue member: {}", queueMemberEntity.getUid());
                return;
            }
            queueMemberEntity.robotAutoAcceptThread();
            queueMemberRestService.saveAsyncBestEffort(queueMemberEntity);
            log.debug("Queued async queue member update for robot auto-accept: {}", queueMemberEntity.getUid());
        } catch (Exception e) {
            // best-effort: 不影响主流程
            log.warn("Failed to queue async update for robot auto-accept: {}", e.getMessage(), e);
        }
    }

    private boolean resolveIsInServiceTime(VisitorRequest visitorRequest, WorkgroupEntity workgroup) {
        WorktimeSettingEntity effective = worktimeSettingsResolver.resolve(visitorRequest,
                workgroup.getSettings());
        return worktimeService.isInServiceTime(effective);
    }

    private WorktimeSettingEntity resolveEffectiveWorktimeSettings(VisitorRequest visitorRequest,
            WorkgroupEntity workgroup) {
        return worktimeSettingsResolver.resolve(visitorRequest, workgroup.getSettings());
    }

    private void sendAfterRoutingCommit(MessageProtobuf message) {
        routingTransaction.afterCommit(() -> messageSendService.sendProtobufMessage(message));
    }

    private Optional<AgentEntity> selectFirstRoutingTagAgent(ThreadEntity thread, WorkgroupEntity workgroup,
            VisitorCallTypeEnum callType) {
        return Boolean.FALSE.equals(thread.getTagRoutingEvaluated())
                ? tagRoutingService.selectAgent(thread, workgroup, callType) : Optional.empty();
    }

    private void subscribeAfterRoutingCommit(ThreadEntity thread) {
        routingTransaction.afterCommit(() -> subscribeThreadTopics(thread, topicSubscriptionRestService));
    }

    private void saveRoutingQueueMember(QueueMemberEntity member) {
        if (routingTransaction.isActive()) {
            if (queueMemberRestService.save(member) == null) {
                throw new IllegalStateException("Could not save workgroup routing queue member");
            }
        } else {
            queueMemberRestService.saveAsyncBestEffort(member);
        }
    }

    private MessageProtobuf handleRoutingQueueOverflow(ThreadEntity thread, QueueMemberEntity member) {
        if (routingTransaction.isActive()) {
            return visitorThreadTimeoutService.handleQueueOverflowLeaveMessage(
                    thread, member, this::sendAfterRoutingCommit);
        }
        return visitorThreadTimeoutService.handleQueueOverflowLeaveMessage(thread, member);
    }

    private MessageProtobuf routeToBackupOrOffline(VisitorRequest request, ThreadEntity thread,
            WorkgroupEntity workgroup, VisitorCallTypeEnum callType) {
        if (routingTransaction.isActive()) {
            request.setRoutingTags(thread.getRoutingTagSnapshot());
            return routingTransaction.deferResult(() -> routeToBackupOrOffline(request, thread, workgroup, callType));
        }
        MessageProtobuf backup = tryRouteToBackup(request, workgroup, callType);
        if (backup != null) {
            return backup;
        }
        if (thread.getTagRoutingEvaluated() != null && callType == VisitorCallTypeEnum.TEXT) {
            return routingTransaction.execute(thread.getUid(), latest -> {
                if (latest.isChatting() || latest.isQueuing()) {
                    return handleExistingWorkgroupThread(request, latest, workgroup, callType);
                }
                if (latest.isClosed()) {
                    throw new IllegalStateException("Workgroup thread closed during allocation; retry with a new session");
                }
                return routeToOfflineMessage(request, latest, workgroup);
            });
        }
        return routeToOfflineMessage(request, thread, workgroup);
    }

}
