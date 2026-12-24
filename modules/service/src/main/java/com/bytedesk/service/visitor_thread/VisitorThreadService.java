/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-06-29 13:08:52
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-08-27 11:56:18
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 * 
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.service.visitor_thread;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Optional;

import org.modelmapper.ModelMapper;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.alibaba.fastjson2.JSON;
import com.bytedesk.ai.robot.RobotEntity;
import com.bytedesk.ai.utils.ConvertAiUtils;
import com.bytedesk.core.base.BaseRestService;
import com.bytedesk.core.constant.BytedeskConsts;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.rbac.user.UserProtobuf;
import com.bytedesk.core.rbac.user.UserTypeEnum;
import com.bytedesk.core.enums.ChannelEnum;
import com.bytedesk.core.thread.ThreadEntity;
import com.bytedesk.core.thread.ThreadExtra;
import com.bytedesk.core.thread.ThreadRestService;
import com.bytedesk.core.thread.enums.ThreadTypeEnum;
import com.bytedesk.core.topic.TopicUtils;
import com.bytedesk.core.uid.UidUtils;
import com.bytedesk.service.agent.AgentEntity;
import com.bytedesk.service.agent.AgentRestService;
import com.bytedesk.service.queue_member.QueueMemberEntity;
import com.bytedesk.service.queue_member.QueueMemberRestService;
import com.bytedesk.service.utils.ServiceConvertUtils;
import com.bytedesk.service.visitor.VisitorRequest;
import com.bytedesk.service.visitor.VisitorRoutingTags;
import com.bytedesk.core.enums.VisitorCallTypeEnum;
import com.bytedesk.service.workgroup.WorkgroupEntity;
import com.bytedesk.service.agent_settings.AgentSettingsEntity;
import com.bytedesk.service.agent_settings.AgentSettingsRestService;
import com.bytedesk.service.robot_to_agent_settings.RobotToAgentSettingsEntity;
import com.bytedesk.service.workgroup_settings.WorkgroupSettingsEntity;
import com.bytedesk.service.workgroup_settings.WorkgroupSettingsRestService;
import com.bytedesk.ai.robot.settings.RobotRoutingSettingsEntity;
import com.bytedesk.ai.robot_settings.RobotSettingsEntity;
import com.bytedesk.ai.robot_settings.RobotSettingsRestService;
import com.bytedesk.core.utils.BdDateUtils;
import com.bytedesk.core.workflow.WorkflowEntity;
import com.bytedesk.kbase.settings_service.ServiceSettingsResponseVisitor;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
public class VisitorThreadService
        extends BaseRestService<VisitorThreadEntity, VisitorThreadRequest, VisitorThreadResponse> {

    private final VisitorThreadRepository visitorThreadRepository;

    private final ThreadRestService threadRestService;

    private final ModelMapper modelMapper;

    private final UidUtils uidUtils;

    private final QueueMemberRestService queueMemberRestService;

    private final AgentRestService agentRestService;

    // For debug preview: allow overriding settings by uid when debug=true
    private final AgentSettingsRestService agentSettingsRestService;
    private final RobotSettingsRestService robotSettingsRestService;
    private final WorkgroupSettingsRestService workgroupSettingsRestService;

    @Cacheable(value = "visitor_thread", key = "#uid", unless = "#result == null")
    @Override
    public Optional<VisitorThreadEntity> findByUid(String uid) {
        return visitorThreadRepository.findByUid(uid);
    }

    public Boolean existsByUid(String uid) {
        return visitorThreadRepository.existsByUid(uid);
    }

    @Cacheable(value = "visitor_thread", key = "#topic", unless = "#result == null")
    public Optional<VisitorThreadEntity> findFirstByTopic(String topic) {
        return visitorThreadRepository.findFirstByTopic(topic);
    }

    /**
     * 主动触发：判断“访客长时间未发送消息”是否达到阈值，并用 QueueMember.lastNotifiedAt 做节流。
     * 同时检查 maxTriggerCount 防止无限触发。
     *
     * 规则：
     * - 优先使用 QueueMember.visitorLastMessageAt 作为基准时间
     * - 若为空，则使用 visitorEnqueueAt 作为兜底
     * - 达到 noResponseTimeoutSeconds 才允许触发
     * - 触发后写入 lastNotifiedAt，避免每分钟重复触发
     * - maxTriggerCount 不为 null 时，notifiedCount >= maxTriggerCount 则拒绝触发
     */
    public boolean consumeVisitorNoResponseTriggerPermit(String threadUid, int noResponseTimeoutSeconds,
            Integer maxTriggerCount) {
        if (!StringUtils.hasText(threadUid) || noResponseTimeoutSeconds <= 0) {
            return false;
        }

        Optional<QueueMemberEntity> queueMemberOpt = queueMemberRestService.findByThreadUid(threadUid);
        if (!queueMemberOpt.isPresent()) {
            return false;
        }

        QueueMemberEntity queueMember = queueMemberOpt.get();
        ZonedDateTime now = BdDateUtils.now();

        ZonedDateTime baseTime = queueMember.getVisitorLastMessageAt();
        if (baseTime == null) {
            baseTime = queueMember.getVisitorEnqueueAt();
        }
        if (baseTime == null) {
            return false;
        }

        long silentSeconds = Duration.between(baseTime, now).getSeconds();
        if (silentSeconds < 0) {
            return false;
        }
        if (silentSeconds < noResponseTimeoutSeconds) {
            return false;
        }

        if (queueMember.getLastNotifiedAt() != null) {
            long sinceNotifySeconds = Duration.between(queueMember.getLastNotifiedAt(), now).getSeconds();
            if (sinceNotifySeconds >= 0 && sinceNotifySeconds < noResponseTimeoutSeconds) {
                return false;
            }
        }

        // maxTriggerCount 不为 null 时，检查已触发次数是否达到上限
        if (maxTriggerCount != null && maxTriggerCount > 0) {
            int currentCount = queueMember.getNotifiedCount() != null ? queueMember.getNotifiedCount() : 0;
            if (currentCount >= maxTriggerCount) {
                return false;
            }
            queueMember.setNotifiedCount(currentCount + 1);
        }

        queueMember.setLastNotifiedAt(now);
        queueMemberRestService.saveAsyncBestEffort(queueMember);
        return true;
    }

    public ThreadEntity createWorkgroupThread(VisitorRequest visitorRequest, WorkgroupEntity workgroup, String topic) {
        //
        String user = ServiceConvertUtils.convertToVisitorProtobufJSONString(visitorRequest);
        String workgroupString = ServiceConvertUtils.convertToUserProtobufJSONString(workgroup);
        //
        String extra = buildWorkgroupExtra(visitorRequest, workgroup);
        //
        ThreadEntity thread = ThreadEntity.builder()
                .uid(uidUtils.getUid())
                .topic(topic)
                .type(ThreadTypeEnum.WORKGROUP.name())
                .user(user)
                .workgroup(workgroupString)
                .extra(extra)
                .channel(visitorRequest.getChannel())
                .orgUid(workgroup.getOrgUid())
                .build();
        if (visitorRequest.formatCallType() == VisitorCallTypeEnum.TEXT) {
            thread.setRoutingTagSnapshot(VisitorRoutingTags.normalize(visitorRequest.getRoutingTags()));
            thread.setTagRoutingEvaluated(false);
        }
        // 保存
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save visitor thread");
        }
        return savedEntity;
    }

    public ThreadEntity reInitWorkgroupThreadExtra(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkgroupEntity workgroup) {
        //
        String extra = buildWorkgroupExtra(visitorRequest, workgroup);
        // 实时语音 thread 转人工时复用同一 thread：重建 extra 必须保留 realtime 元数据（规划 2026-12-23 §3.3 第 5 点）
        extra = preserveRealtimeVoiceExtra(thread.getExtra(), extra);
        String workgroupString = ServiceConvertUtils.convertToUserProtobufJSONString(workgroup);
        thread.setExtra(extra);
        thread.setWorkgroup(workgroupString);
        // 保存
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save visitor thread");
        }
        return savedEntity;
    }

    /**
     * 将已有 thread.extra 中的 realtimeVoice* 字段合并到新构建的 extra 中。
     * 任一侧解析失败时原样返回新 extra，不阻断转人工流程。
     */
    static String preserveRealtimeVoiceExtra(String existingExtra, String newExtra) {
        if (!StringUtils.hasText(existingExtra) || !StringUtils.hasText(newExtra)) {
            return newExtra;
        }
        try {
            ServiceSettingsResponseVisitor existing = JSON.parseObject(existingExtra,
                    ServiceSettingsResponseVisitor.class);
            if (existing == null || !Boolean.TRUE.equals(existing.getRealtimeVoice())) {
                return newExtra;
            }
            ServiceSettingsResponseVisitor merged = JSON.parseObject(newExtra, ServiceSettingsResponseVisitor.class);
            if (merged == null) {
                return newExtra;
            }
            merged.setRealtimeVoice(existing.getRealtimeVoice());
            merged.setRealtimeVoiceUid(existing.getRealtimeVoiceUid());
            merged.setRealtimeVoiceConfig(existing.getRealtimeVoiceConfig());
            merged.setRealtimeVoiceRecordingIncomplete(existing.getRealtimeVoiceRecordingIncomplete());
            merged.setRealtimeVoiceAudioStatus(existing.getRealtimeVoiceAudioStatus());
            merged.setRealtimeVoiceVisitorAudio(existing.getRealtimeVoiceVisitorAudio());
            merged.setRealtimeVoiceAssistantAudio(existing.getRealtimeVoiceAssistantAudio());
            return JSON.toJSONString(merged);
        } catch (Exception e) {
            log.warn("preserveRealtimeVoiceExtra failed, fallback to new extra: {}", e.getMessage());
            return newExtra;
        }
    }

    /**
     * 创建 AI 实时语音专用 thread（规划 2026-12-23 §3.3）。
     * 使用带唯一 realtime 命名空间的 topic，不参与标准 topic 的未关闭会话复用；
     * extra 中写入 realtimeVoice 标记、连接 UID 与配置快照。
     * 本方法只保存基础 thread 并置为 ROBOTING/绑定机器人，不写欢迎消息、不入队。
     */
    public ThreadEntity createRealtimeVoiceThread(VisitorRequest visitorRequest, WorkgroupEntity workgroup,
            String realtimeVoiceUid, RobotEntity robot, String realtimeVoiceConfigJson) {
        String visitorUid = StringUtils.hasText(visitorRequest.getVisitorUid())
                ? visitorRequest.getVisitorUid()
                : visitorRequest.getUid();
        String topic = TopicUtils.formatOrgWorkgroupRealtimeVoiceThreadTopic(workgroup.getUid(), visitorUid,
                realtimeVoiceUid);
        String user = ServiceConvertUtils.convertToVisitorProtobufJSONString(visitorRequest);
        String workgroupString = ServiceConvertUtils.convertToUserProtobufJSONString(workgroup);
        String extra = buildRealtimeVoiceExtra(visitorRequest, workgroup, realtimeVoiceUid, realtimeVoiceConfigJson);

        ThreadEntity thread = ThreadEntity.builder()
                .uid(uidUtils.getUid())
                .topic(topic)
                .type(ThreadTypeEnum.WORKGROUP.name())
                .user(user)
                .workgroup(workgroupString)
                .extra(extra)
                .channel(visitorRequest.getChannel())
                .orgUid(workgroup.getOrgUid())
                .build();
        thread.setRoboting();
        if (robot != null) {
            thread.setUserUid(robot.getUid());
            thread.setRobot(ConvertAiUtils.convertToRobotProtobufBasicString(robot));
        }
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save realtime voice thread");
        }
        return savedEntity;
    }

    /**
     * 创建一对一教学实时语音 thread。与普通机器人文字会话 topic 隔离，且不触发机器人自动回复流程。
     */
    public ThreadEntity createTutorRealtimeVoiceThread(VisitorRequest visitorRequest, String orgUid,
            String realtimeVoiceUid, RobotEntity robot, String realtimeVoiceConfigJson, String sceneId,
            String sceneTitle, String levelId, String levelLabel, String operatorUid, boolean adultConfirmed,
            boolean recordingConsentConfirmed) {
        if (visitorRequest == null || robot == null || !StringUtils.hasText(robot.getUid())
                || !StringUtils.hasText(orgUid) || !StringUtils.hasText(realtimeVoiceUid)) {
            throw new IllegalArgumentException("tutor realtime voice thread parameters are invalid");
        }
        String visitorUid = StringUtils.hasText(visitorRequest.getVisitorUid())
                ? visitorRequest.getVisitorUid()
                : visitorRequest.getUid();
        if (!StringUtils.hasText(visitorUid)) {
            throw new IllegalArgumentException("visitor uid is required");
        }
        String topic = TopicUtils.formatOrgRobotRealtimeVoiceThreadTopic(robot.getUid(), visitorUid,
                realtimeVoiceUid);
        String user = ServiceConvertUtils.convertToVisitorProtobufJSONString(visitorRequest);
        ServiceSettingsResponseVisitor settings = new ServiceSettingsResponseVisitor();
        settings.setRealtimeVoice(Boolean.TRUE);
        settings.setRealtimeVoiceUid(realtimeVoiceUid);
        settings.setRealtimeVoiceConfig(realtimeVoiceConfigJson);
        settings.setRealtimeVoiceRecordingIncomplete(Boolean.FALSE);
        settings.setTutorSceneId(sceneId);
        settings.setTutorSceneTitle(sceneTitle);
        settings.setTutorLevelId(levelId);
        settings.setTutorLevelLabel(levelLabel);
        settings.setTutorOperatorUid(operatorUid);
        settings.setTutorAdultConfirmed(adultConfirmed);
        settings.setTutorRecordingConsentConfirmed(recordingConsentConfirmed);

        ThreadEntity thread = ThreadEntity.builder()
                .uid(uidUtils.getUid())
                .topic(topic)
                .type(ThreadTypeEnum.ROBOT.name())
                .user(user)
                .robot(ConvertAiUtils.convertToRobotProtobufBasicString(robot))
                .extra(JSON.toJSONString(settings))
                .channel(visitorRequest.getChannel())
                .orgUid(orgUid)
                .build();
        thread.setRoboting();
        thread.setUserUid(robot.getUid());
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save tutor realtime voice thread");
        }
        return savedEntity;
    }

    private String buildRealtimeVoiceExtra(VisitorRequest visitorRequest, WorkgroupEntity workgroup,
            String realtimeVoiceUid, String realtimeVoiceConfigJson) {
        String base = buildWorkgroupExtra(visitorRequest, workgroup);
        try {
            ServiceSettingsResponseVisitor extra = StringUtils.hasText(base)
                    ? JSON.parseObject(base, ServiceSettingsResponseVisitor.class)
                    : new ServiceSettingsResponseVisitor();
            if (extra == null) {
                extra = new ServiceSettingsResponseVisitor();
            }
            extra.setRealtimeVoice(Boolean.TRUE);
            extra.setRealtimeVoiceUid(realtimeVoiceUid);
            extra.setRealtimeVoiceConfig(realtimeVoiceConfigJson);
            extra.setRealtimeVoiceRecordingIncomplete(Boolean.FALSE);
            return JSON.toJSONString(extra);
        } catch (Exception e) {
            throw new IllegalStateException("build realtime voice extra failed", e);
        }
    }

    /**
     * 创建调试模式实时语音 thread（规划 2026-12-23 §3.6）：type=ROBOT，归属系统组织，
     * topic 带唯一 debug session UID，不参与任何标准 topic 复用，不接受转人工。
     * caller 为申请票据的已认证操作者，以 visitor 身份写入 thread.user 供审计回查。
     */
    public ThreadEntity createRealtimeVoiceDebugThread(String debugOperatorUid, String debugOperatorNickname,
            String debugOperatorAvatar, String model, String realtimeVoiceUid, String realtimeVoiceConfigJson,
            String systemOrgUid) {
        String topic = TopicUtils.formatOrgRobotLlmThreadTopic("realtime-voice-debug", debugOperatorUid,
                realtimeVoiceUid);
        String user = JSON.toJSONString(UserProtobuf.builder()
                .uid(debugOperatorUid)
                .nickname(debugOperatorNickname)
                .avatar(debugOperatorAvatar)
                .type(UserTypeEnum.VISITOR.name())
                .build());
        ServiceSettingsResponseVisitor extra = new ServiceSettingsResponseVisitor();
        extra.setRealtimeVoice(Boolean.TRUE);
        extra.setRealtimeVoiceUid(realtimeVoiceUid);
        extra.setRealtimeVoiceConfig(realtimeVoiceConfigJson);
        extra.setRealtimeVoiceRecordingIncomplete(Boolean.FALSE);

        ThreadEntity thread = ThreadEntity.builder()
                .uid(uidUtils.getUid())
                .topic(topic)
                .type(ThreadTypeEnum.ROBOT.name())
                .userUid("realtime-voice-debug")
                .user(user)
                .channel(ChannelEnum.WEB.name())
                .orgUid(systemOrgUid)
                .extra(JSON.toJSONString(extra))
                .build();
        thread.setRoboting();
        thread.setContent(model);
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save realtime voice debug thread");
        }
        return savedEntity;
    }

    public ThreadEntity createAgentThread(VisitorRequest visitorRequest, AgentEntity agent, String topic) {
        //
        // 为避免从缓存加载导致 member/user 为空，这里需要保证 owner 永不为 null
        // 如果发现关联为空，则从数据库重新加载一次
        AgentEntity effectiveAgent = agent;
        if (effectiveAgent == null || !StringUtils.hasText(effectiveAgent.getUid())) {
            throw new IllegalArgumentException("agent and agent.uid must not be null");
        }

        if (effectiveAgent.getMember() == null || effectiveAgent.getMember().getUser() == null) {
            Optional<AgentEntity> refreshedOpt = agentRestService.findByUidFromDatabase(effectiveAgent.getUid());
            if (refreshedOpt.isPresent()) {
                effectiveAgent = refreshedOpt.get();
            }
        }

        UserEntity owner = (effectiveAgent.getMember() != null) ? effectiveAgent.getMember().getUser() : null;
        if (owner == null) {
            throw new IllegalStateException(
                    "Agent owner must not be null (agent.uid=" + effectiveAgent.getUid() + ")");
        }

        // 考虑到客服信息发生变化，更新客服信息
        UserProtobuf agentProtobuf = effectiveAgent.toUserProtobuf();
        // 访客信息
        String user = ServiceConvertUtils.convertToVisitorProtobufJSONString(visitorRequest);
        // 生成 thread.extra（支持 debug 下 settingsUid 覆盖）
        String extra = buildAgentExtra(visitorRequest, effectiveAgent);
        //
        String orgUid = effectiveAgent.getOrgUid();

        ThreadEntity thread = ThreadEntity.builder()
                .uid(uidUtils.getUid())
                .topic(topic)
                .type(ThreadTypeEnum.AGENT.name())
                .agent(agentProtobuf.toJson())
                .userUid(effectiveAgent.getUid()) // 客服uid
                .owner(owner)
                .user(user)
                .extra(extra)
                .channel(visitorRequest.getChannel())
                .orgUid(orgUid)
                .build();
        //
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save visitor thread");
        }
        return savedEntity;
    }

    public ThreadEntity reInitAgentThreadExtra(VisitorRequest visitorRequest, ThreadEntity thread, AgentEntity agent) {
        // 生成 thread.extra（支持 debug 下 settingsUid 覆盖）
        String extra = buildAgentExtra(visitorRequest, agent);
        thread.setExtra(extra);
        if (StringUtils.hasText(thread.getTransfer())
                && !BytedeskConsts.EMPTY_JSON_STRING.equals(thread.getTransfer())) {
            // 如果有转接信息，则使用转接信息
            UserProtobuf transferUser = thread.getTransferProtobuf();
            transferUser.setType(UserTypeEnum.AGENT.name());
            thread.setAgent(transferUser.toJson());
        } else {
            UserProtobuf agentProtobuf = agent.toUserProtobuf();
            thread.setAgent(agentProtobuf.toJson()); // 人工客服
        }
        // 保存
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save visitor thread");
        }
        return savedEntity;
    }

    public ThreadEntity createRobotThread(VisitorRequest visitorRequest, RobotEntity robot, String topic) {
        // 使用精简版存储机器人信息，避免 prompt 过长导致字段超限
        String robotString = ConvertAiUtils.convertToRobotProtobufBasicString(robot);
        String user = ServiceConvertUtils.convertToVisitorProtobufJSONString(visitorRequest);
        // 生成 thread.extra（支持 debug 下 settingsUid 覆盖）
        String extra = buildRobotExtra(visitorRequest, robot);
        //
        ThreadEntity thread = ThreadEntity.builder()
                .uid(uidUtils.getUid())
                .topic(topic)
                .type(ThreadTypeEnum.ROBOT.name())
                // .agent(robotString) // 人工客服
                .robot(robotString) // 机器人
                .userUid(robot.getUid()) // 机器人uid
                .user(user)
                .channel(visitorRequest.getChannel())
                .orgUid(robot.getOrgUid())
                .extra(extra)
                .build();
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save visitor thread");
        }
        return savedEntity;
    }

    public ThreadEntity reInitRobotThreadExtra(VisitorRequest visitorRequest, ThreadEntity thread, RobotEntity robot) {
        //
        String extra = buildRobotExtra(visitorRequest, robot);
        thread.setExtra(extra);
        // 使用精简版存储机器人信息，避免 prompt 过长导致字段超限
        String robotString = ConvertAiUtils.convertToRobotProtobufBasicString(robot);
        // thread.setAgent(robotString); // 人工客服
        thread.setRobot(robotString); // 机器人
        // 保存
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save visitor thread");
        }
        //
        return savedEntity;
    }

    public ThreadEntity createWorkflowThread(VisitorRequest visitorRequest, WorkflowEntity workflow, String topic) {
        //
        String workflowString = ServiceConvertUtils.convertToWorkflowProtobufString(workflow);
        String user = ServiceConvertUtils.convertToVisitorProtobufJSONString(visitorRequest);
        // 生成 thread.extra（工作流暂时不支持 debug 预览）
        String extra = buildWorkflowExtra(visitorRequest, workflow);
        //
        ThreadEntity thread = ThreadEntity.builder()
                .uid(uidUtils.getUid())
                .topic(topic)
                .type(ThreadTypeEnum.WORKFLOW.name())
                .workflow(workflowString) // 工作流
                .userUid(workflow.getUid()) // 工作流uid
                .user(user)
                .channel(visitorRequest.getChannel())
                .orgUid(workflow.getOrgUid())
                .extra(extra)
                .build();
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save visitor thread");
        }
        return savedEntity;
    }

    public ThreadEntity reInitWorkflowThreadExtra(VisitorRequest visitorRequest, ThreadEntity thread,
            WorkflowEntity workflow) {
        //
        String extra = buildWorkflowExtra(visitorRequest, workflow);
        thread.setExtra(extra);
        // 设置工作流信息
        String workflowString = ServiceConvertUtils.convertToWorkflowProtobufString(workflow);
        thread.setWorkflow(workflowString); // 工作流
        // 保存
        ThreadEntity savedEntity = threadRestService.save(thread);
        if (savedEntity == null) {
            throw new RuntimeException("Could not save visitor thread");
        }
        //
        return savedEntity;
    }

    /**
     * 根据请求与工作流实体构建 thread.extra
     * - 工作流暂时不支持 debug 预览
     */
    private String buildWorkflowExtra(VisitorRequest visitorRequest, WorkflowEntity workflow) {
        return ThreadExtra.builder()
                .showQuickButtons(false)
                .workflowCurrentNodeId(null)
                .workflowWaitingChoiceNodeId(null)
                .workflowWaitingQuestionNodeId(null)
            .workflowWaitingFormNodeId(null)
                .workflowQuestionVariable(null)
                .workflowQuestionAnswer(null)
            .workflowFormResponseData(null)
                .workflowSelectedOptionValue(null)
                .workflowCompleted(false)
                .build()
                .toJson();
    }

    /**
     * 根据请求与工作组实体构建 thread.extra
     * - 社交渠道：直接使用请求中的 extra
     * - 普通渠道：构建 ServiceSettingsResponseVisitor JSON
     * 若 debug=true 且 settingsUid 非空，则优先使用指定 settings 进行预览
     */
    private String buildWorkgroupExtra(VisitorRequest visitorRequest, WorkgroupEntity workgroup) {
        // 社交渠道直接透传
        if (visitorRequest.isSocial()) {
            return visitorRequest.getExtra();
        }

        boolean debug = Boolean.TRUE.equals(visitorRequest.getDebug());
        boolean draft = Boolean.TRUE.equals(visitorRequest.getDraft());
        boolean preview = debug || draft;

        // 默认使用实体上的 settings
        WorkgroupSettingsEntity settings = workgroup.getSettings();
        // debug 预览指定 settings
        if (debug && StringUtils.hasText(visitorRequest.getSettingsUid())) {
            try {
                settings = workgroupSettingsRestService
                        .findByUid(visitorRequest.getSettingsUid())
                        .orElse(settings);
            } catch (Exception e) {
                log.warn("Debug preview: workgroup settingsUid not found: {}", visitorRequest.getSettingsUid());
            }
        }

        ServiceSettingsResponseVisitor extra = ServiceConvertUtils.buildServiceSettingsResponseVisitor(settings,
                preview);

        RobotToAgentSettingsEntity robotToAgentSettings = null;
        if (settings != null) {
            if (preview && settings.getDraftRobotToAgentSettings() != null) {
                robotToAgentSettings = settings.getDraftRobotToAgentSettings();
            } else {
                robotToAgentSettings = settings.getRobotToAgentSettings();
            }
        }

        boolean allowVisitorManualTransfer = robotToAgentSettings != null
                && Boolean.TRUE.equals(robotToAgentSettings.getEnabled())
                && Boolean.TRUE.equals(robotToAgentSettings.getAllowVisitorManualTransfer());
        extra.setAllowVisitorManualTransfer(allowVisitorManualTransfer);
        if (allowVisitorManualTransfer && robotToAgentSettings != null
                && StringUtils.hasText(robotToAgentSettings.getManualTransferLabel())) {
            extra.setManualTransferLabel(robotToAgentSettings.getManualTransferLabel());
        } else {
            extra.setManualTransferLabel(null);
        }

        // 读取工作组关联机器人的 hideThinkingProcess 设置，使工作组会话中的 RobotBubble 也能响应
        RobotRoutingSettingsEntity robotRoutingSettings = null;
        if (settings != null) {
            if (preview && settings.getDraftRobotSettings() != null) {
                robotRoutingSettings = settings.getDraftRobotSettings();
            } else {
                robotRoutingSettings = settings.getRobotSettings();
            }
        }
        if (robotRoutingSettings != null && robotRoutingSettings.getRobot() != null) {
            RobotSettingsEntity robotSettings = robotRoutingSettings.getRobot().getSettings();
            if (robotSettings != null) {
                extra.setHideThinkingProcess(Boolean.TRUE.equals(robotSettings.getHideThinkingProcess()));
            }
        }

        // 平台客服溯源：合并 originThreadUid/originOrgUid 到 extra（非法值已被 sanitize 为 null）
        applyOriginThreadInfo(extra, visitorRequest);

        return JSON.toJSONString(extra);
    }

    /**
     * 根据请求与客服实体构建 thread.extra
     * - 普通渠道：构建 ServiceSettingsResponseVisitor JSON
     * 若 debug=true 且 settingsUid 非空，则优先使用指定 settings 进行预览
     */
    private String buildAgentExtra(VisitorRequest visitorRequest, AgentEntity agent) {
        AgentSettingsEntity settings = agent.getSettings();
        if (Boolean.TRUE.equals(visitorRequest.getDebug()) && StringUtils.hasText(visitorRequest.getSettingsUid())) {
            try {
                settings = agentSettingsRestService
                        .findByUid(visitorRequest.getSettingsUid())
                        .orElse(settings);
            } catch (Exception e) {
                log.warn("Debug preview: agent settingsUid not found: {}", visitorRequest.getSettingsUid());
            }
        }
        boolean preview = Boolean.TRUE.equals(visitorRequest.getDebug())
                || Boolean.TRUE.equals(visitorRequest.getDraft());
        ServiceSettingsResponseVisitor extra = ServiceConvertUtils.buildServiceSettingsResponseVisitor(settings,
                preview);
        // 平台客服溯源：与 workgroup 路由对称支持
        applyOriginThreadInfo(extra, visitorRequest);
        return JSON.toJSONString(extra);
    }

    /**
     * 合并平台客服溯源信息到 thread.extra：
     * originThreadUid 非空（且格式合法）时记录 originThreadUid 与 originOrgUid（均可选）。
     * 非法格式值在 getSanitizedOrigin* 中被归一为 null，不会写入 extra。
     */
    private void applyOriginThreadInfo(ServiceSettingsResponseVisitor extra, VisitorRequest visitorRequest) {
        String originThreadUid = visitorRequest.getSanitizedOriginThreadUid();
        if (!StringUtils.hasText(originThreadUid)) {
            return;
        }
        extra.setOriginThreadUid(originThreadUid);
        String originOrgUid = visitorRequest.getSanitizedOriginOrgUid();
        if (StringUtils.hasText(originOrgUid)) {
            extra.setOriginOrgUid(originOrgUid);
        } else {
            extra.setOriginOrgUid(null);
        }
    }

    /**
     * 根据请求与机器人实体构建 thread.extra
     * - 普通渠道：构建 ServiceSettingsResponseVisitor JSON
     * 若 debug=true 且 settingsUid 非空，则优先使用指定 settings 进行预览
     */
    private String buildRobotExtra(VisitorRequest visitorRequest, RobotEntity robot) {
        RobotSettingsEntity settings = robot.getSettings();
        if (Boolean.TRUE.equals(visitorRequest.getDebug()) && StringUtils.hasText(visitorRequest.getSettingsUid())) {
            try {
                settings = robotSettingsRestService
                        .findByUid(visitorRequest.getSettingsUid())
                        .orElse(settings);
            } catch (Exception e) {
                log.warn("Debug preview: robot settingsUid not found: {}", visitorRequest.getSettingsUid());
            }
        }
        boolean preview = Boolean.TRUE.equals(visitorRequest.getDebug())
                || Boolean.TRUE.equals(visitorRequest.getDraft());
        return ServiceConvertUtils.convertToServiceSettingsResponseVisitorJSONString(
                settings, preview);
    }

    public VisitorThreadEntity update(ThreadEntity thread) {
        Optional<VisitorThreadEntity> visitorThreadOpt = findByUid(thread.getUid());
        if (visitorThreadOpt.isPresent()) {
            VisitorThreadEntity visitorThread = visitorThreadOpt.get();
            visitorThread.setStatus(thread.getStatus());
            //
            return save(visitorThread);
        }
        return null;
    }

    @Override
    public VisitorThreadResponse create(VisitorThreadRequest request) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'create'");
    }

    @Override
    public VisitorThreadResponse update(VisitorThreadRequest request) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'update'");
    }

    @Override
    protected VisitorThreadEntity doSave(VisitorThreadEntity entity) {
        return visitorThreadRepository.save(entity);
    }

    @Override
    public void deleteByUid(String uid) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'deleteByUid'");
    }

    @Override
    public void delete(VisitorThreadRequest entity) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'delete'");
    }

    @Override
    public VisitorThreadEntity handleOptimisticLockingFailureException(ObjectOptimisticLockingFailureException e,
            VisitorThreadEntity entity) {
        try {
            Optional<VisitorThreadEntity> latest = findByUid(entity.getUid());
            if (latest.isPresent()) {
                VisitorThreadEntity latestEntity = latest.get();
                // 合并关键信息
                latestEntity.setStatus(entity.getStatus());
                return visitorThreadRepository.save(latestEntity);
            }
        } catch (Exception ex) {
            log.error("无法处理乐观锁冲突", ex);
            throw new RuntimeException("无法处理乐观锁冲突: " + ex.getMessage(), ex);
        }
        return null;
    }

    @Override
    public VisitorThreadResponse convertToResponse(VisitorThreadEntity entity) {
        return modelMapper.map(entity, VisitorThreadResponse.class);
    }

    @Override
    protected Specification<VisitorThreadEntity> createSpecification(VisitorThreadRequest request) {
        return VisitorThreadSpecification.search(request, authService);
    }

    @Override
    protected Page<VisitorThreadEntity> executePageQuery(Specification<VisitorThreadEntity> spec, Pageable pageable) {
        return visitorThreadRepository.findAll(spec, pageable);
    }

}
