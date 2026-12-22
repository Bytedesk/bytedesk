/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-03-22 16:44:41
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-23 15:27:34
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.robot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.modelmapper.ModelMapper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Caching;
// import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.context.annotation.Description;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.robot.RobotJsonLoader.Robot;
import com.bytedesk.ai.robot.RobotJsonLoader.RobotConfiguration;
import com.bytedesk.ai.robot.enums.RobotTypeEnum;
import com.bytedesk.ai.robot_settings.RobotSettingsEntity;
import com.bytedesk.ai.robot_settings.RobotSettingsRestService;
import com.bytedesk.ai.utils.ConvertAiUtils;
import com.bytedesk.core.base.BaseRestServiceWithExport;
import com.bytedesk.core.category.CategoryTypeEnum;
import com.bytedesk.core.category.CategoryEntity;
import com.bytedesk.core.category.CategoryRequest;
import com.bytedesk.core.category.CategoryResponse;
import com.bytedesk.core.category.CategoryRestService;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.exception.NotLoginException;
import com.bytedesk.core.llm.LlmProviderConfigDefault;
import com.bytedesk.core.exception.NotFoundException;
import com.bytedesk.core.enums.LanguageEnum;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.rbac.user.UserProtobuf;
import com.bytedesk.core.thread.ThreadConvertUtils;
import com.bytedesk.core.thread.ThreadEntity;
import com.bytedesk.core.thread.ThreadRequest;
import com.bytedesk.core.thread.ThreadResponse;
import com.bytedesk.core.thread.ThreadRestService;
import com.bytedesk.core.thread.enums.ThreadTypeEnum;
import com.bytedesk.core.topic.TopicUtils;
import com.bytedesk.core.constant.AvatarConsts;
import com.bytedesk.core.constant.BytedeskConsts;
import com.bytedesk.core.uid.UidUtils;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
@Description("Robot Management Service - AI robot and chatbot management service")
public class RobotRestService extends BaseRestServiceWithExport<RobotEntity, RobotRequest, RobotResponse, RobotExcel> {

    // Cache names (best-practice: separate caches by access pattern for
    // fine-grained eviction)
    private static final String CACHE_ENTITY = "robot:entity";
    private static final String CACHE_RESP = "robot:resp";
    private static final String CACHE_NAME_ORG = "robot:nameOrg";
    private static final String CACHE_EXISTS = "robot:exists";

    private final RobotRepository robotRepository;

    private final ModelMapper modelMapper;

    private final UidUtils uidUtils;

    private final ThreadRestService threadRestService;

    private final RobotJsonLoader robotJsonLoader;

    private final CategoryRestService categoryRestService;

    private final LlmProviderRestService llmProviderRestService;

    private final RobotSettingsRestService robotSettingsRestService;

    // @Cacheable(value = CACHE_ENTITY, key = "'uid_' + #uid", condition = "#uid !=
    // null", unless = "T(org.springframework.util.ObjectUtils).isEmpty(#result)")
    @Override
    public Optional<RobotEntity> findByUid(String uid) {
        return robotRepository.findByUid(uid);
    }

    // 根据名称和组织id查询机器人，并且未删除
    // @Cacheable(value = CACHE_NAME_ORG, key = "'name_org_' + #name + '_' +
    // #orgUid", condition = "#name != null && #orgUid != null", unless =
    // "T(org.springframework.util.ObjectUtils).isEmpty(#result)")
    public Optional<RobotEntity> findByNameAndOrgUidAndDeletedFalse(String name, String orgUid) {
        return robotRepository.findByNameAndOrgUidAndDeletedFalse(name, orgUid);
    }

    /** Includes soft-deleted robots so explicit initialization can restore fixed demo records. */
    public Optional<RobotEntity> findByNameAndOrgUid(String name, String orgUid) {
        return robotRepository.findByNameAndOrgUid(name, orgUid);
    }

    // @Cacheable(value = CACHE_EXISTS, key = "'exists_' + #uid", condition = "#uid
    // != null", unless = "#result == null")
    public Boolean existsByUid(String uid) {
        return robotRepository.existsByUidAndDeleted(uid, false);
    }

    // @Cacheable(value = CACHE_RESP, key = "'uid_' + #request.uid", condition =
    // "#request != null && #request.uid != null", unless = "#result == null")
    @Override
    public RobotResponse queryByUid(RobotRequest request) {
        Optional<RobotEntity> robotOptional = findByUid(request.getUid());
        if (!robotOptional.isPresent()) {
            throw new RuntimeException("robot not found by uid: " + request.getUid());
        }
        return convertToResponse(robotOptional.get());
    }

    /**
     * 批量按 uid 查询机器人轻量详情（群机器人展示用）。
     * 只返回展示字段，不暴露 provider/模型/提示词等配置；上限 50 个；
     * 失效 uid 以 valid=false 标记，保证前端能区分「已删除的群机器人」。
     */
    public List<Map<String, Object>> queryLightweightByUids(List<String> uids) {
        int MAX_BATCH = 50;
        if (uids == null || uids.isEmpty()) {
            throw new RuntimeException("uids required");
        }
        List<String> normalized = uids.stream()
                .filter(StringUtils::hasText)
                .map(uid -> uid.trim())
                .distinct()
                .collect(Collectors.toList());
        if (normalized.isEmpty()) {
            throw new RuntimeException("uids required");
        }
        if (normalized.size() > MAX_BATCH) {
            throw new RuntimeException("uids size exceeds limit: " + MAX_BATCH);
        }
        //
        List<RobotEntity> robots = robotRepository.findByUidInAndDeletedFalse(normalized);
        return normalized.stream().map(uid -> {
            RobotEntity robot = robots.stream()
                    .filter(item -> uid.equals(item.getUid()))
                    .findFirst()
                    .orElse(null);
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("uid", uid);
            if (robot == null) {
                item.put("valid", false);
                item.put("nickname", uid);
                item.put("avatar", "");
                item.put("description", "");
                item.put("type", "");
            } else {
                item.put("valid", true);
                item.put("nickname", robot.getNickname());
                item.put("avatar", robot.getAvatar());
                item.put("description", robot.getDescription());
                item.put("type", robot.getType());
            }
            return item;
        }).collect(Collectors.toList());
    }

    @Transactional
    @Override
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse create(RobotRequest request) {
        // 如果uid不为空，判断是否存在
        if (StringUtils.hasText(request.getUid()) && existsByUid(request.getUid())) {
            throw new RuntimeException("robot " + request.getUid() + " already exists");
        }
        //
        RobotEntity robot = RobotEntity.builder().build();
        if (StringUtils.hasText(request.getUid())) {
            robot.setUid(request.getUid());
        } else {
            robot.setUid(uidUtils.getUid());
        }
        if (StringUtils.hasText(request.getAvatar())) {
            robot.setAvatar(request.getAvatar());
        } else {
            robot.setAvatar(AvatarConsts.getDefaultRobotAvatar());
        }
        robot.setName(request.getName());
        robot.setNickname(request.getNickname());
        robot.setType(request.getType());
        robot.setOrgUid(request.getOrgUid());
        if (StringUtils.hasText(request.getLevel())) {
            robot.setLevel(request.getLevel());
        }
        // robot.setKbEnabled(request.getKbEnabled()); // 后台在faq对话测试时，创建机器人时会用到
        // robot.setKbUid(request.getKbUid()); // 后台在faq对话测试时，创建机器人时会用到

        // 设置配置：若传入 settingsUid 则按 uid 关联，否则使用组织默认配置
        try {
            if (StringUtils.hasText(request.getSettingsUid())) {
                Optional<RobotSettingsEntity> settingsOpt = robotSettingsRestService
                        .findByUid(request.getSettingsUid());
                if (settingsOpt.isPresent()) {
                    robot.setSettings(settingsOpt.get());
                } else {
                    log.warn("create robot: settings not found by uid={}, fallback to default",
                            request.getSettingsUid());
                    robot.setSettings(robotSettingsRestService.getOrCreateDefault(request.getOrgUid()));
                }
            } else {
                robot.setSettings(robotSettingsRestService.getOrCreateDefault(request.getOrgUid()));
            }
        } catch (Exception ex) {
            log.warn("create robot settings resolve failed, fallback to default. orgUid={}, err={}",
                    request.getOrgUid(), ex.getMessage());
            robot.setSettings(robotSettingsRestService.getOrCreateDefault(request.getOrgUid()));
        }
        // LLM 配置
        // 设置llm相关属性
        if (request.getLlm() != null) {
            RobotLlm llm = request.getLlm();
            // Get default model config if not provided
            LlmProviderConfigDefault modelConfig = llmProviderRestService.getLlmProviderConfigDefault();

            // Set default chat provider and model if not provided
            if (!StringUtils.hasText(llm.getTextProvider()) || !StringUtils.hasText(llm.getTextModel())) {
                llm.setTextProvider(
                        llm.getTextProvider() != null ? llm.getTextProvider() : modelConfig.getDefaultChatProvider());
                llm.setTextModel(llm.getTextModel() != null ? llm.getTextModel() : modelConfig.getDefaultChatModel());
            }

            // Set default vision provider and model if not provided
            // if (!StringUtils.hasText(llm.getVisionProvider()) ||
            // !StringUtils.hasText(llm.getVisionModel())) {
            // llm.setVisionProvider(llm.getVisionProvider() != null ?
            // llm.getVisionProvider() : modelConfig.getDefaultVisionProvider());
            // llm.setVisionModel(llm.getVisionModel() != null ? llm.getVisionModel() :
            // modelConfig.getDefaultVisionModel());
            // }

            // Set default voice provider and model if not provided
            if (!StringUtils.hasText(llm.getAudioProvider()) || !StringUtils.hasText(llm.getAudioModel())) {
                llm.setAudioProvider(llm.getAudioProvider() != null ? llm.getAudioProvider()
                        : modelConfig.getDefaultVoiceProvider());
                llm.setAudioModel(
                        llm.getAudioModel() != null ? llm.getAudioModel() : modelConfig.getDefaultVoiceModel());
            }

            // 语音识别（ASR）默认值：模型默认 paraformer-v2，语言默认 zh，开关默认 false（RobotLlm 字段初始化已保证）
            if (!StringUtils.hasText(llm.getAsrModel())) {
                llm.setAsrModel("paraformer-v2");
            }
            if (!StringUtils.hasText(llm.getAsrLanguage())) {
                llm.setAsrLanguage("zh");
            }

            // Set default rerank provider and model if not provided
            if (!StringUtils.hasText(llm.getRerankProvider()) || !StringUtils.hasText(llm.getRerankModel())) {
                llm.setRerankProvider(llm.getRerankProvider() != null ? llm.getRerankProvider()
                        : modelConfig.getDefaultRerankProvider());
                llm.setRerankModel(
                        llm.getRerankModel() != null ? llm.getRerankModel() : modelConfig.getDefaultRerankModel());
            }

            // 回填 textProviderUid：保证新建机器人后即可直接对话，无需用户在抽屉里手动选择模型
            resolveTextProviderUid(llm, request.getOrgUid());
            // 实时语音配置规范化：未提供时给默认值（enabled=false），避免嵌入对象整体为 null
            llm.setRealtimeVoice(RobotRealtimeVoice.normalize(llm.getRealtimeVoice()));
            robot.setLlm(llm);
        } else {
            RobotLlm robotLlm = RobotLlm.builder().build();
            // 默认 RobotLlm 仅设置了 textProvider/textModel，textProviderUid 为空，这里同样回填
            resolveTextProviderUid(robotLlm, request.getOrgUid());
            robot.setLlm(robotLlm);
        }

        //
        RobotEntity updatedRobot = save(robot);
        if (updatedRobot == null) {
            throw new RuntimeException("save robot failed");
        }
        return convertToResponse(updatedRobot);
    }

    @Transactional
    @Override
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse update(RobotRequest request) {

        Optional<RobotEntity> robotOptional = findByUid(request.getUid());
        if (!robotOptional.isPresent()) {
            throw new RuntimeException("robot " + request.getUid() + " not found");
        }
        //
        RobotEntity robot = robotOptional.get();
        // robot.setName(request.getName());
        robot.setNickname(request.getNickname());
        robot.setAvatar(request.getAvatar());
        robot.setDescription(request.getDescription());
        // robot.setPublished(request.getPublished());
        robot.setKbSourceEnabled(request.getKbSourceEnabled());
        robot.setKbEnabled(request.getKbEnabled());
        robot.setKbUid(request.getKbUid());

        // 如果传入新的 settingsUid，则更新关联的配置
        if (StringUtils.hasText(request.getSettingsUid())) {
            try {
                Optional<RobotSettingsEntity> settingsOpt = robotSettingsRestService
                        .findByUid(request.getSettingsUid());
                if (settingsOpt.isPresent()) {
                    if (robot.getSettings() == null || !request.getSettingsUid().equals(robot.getSettings().getUid())) {
                        robot.setSettings(settingsOpt.get());
                    }
                } else {
                    log.warn("update robot: settings not found by uid={}, keep original settings",
                            request.getSettingsUid());
                }
            } catch (Exception ex) {
                log.warn("update robot settings resolve failed, uid={}, err={}", request.getSettingsUid(),
                        ex.getMessage());
            }
        }
        // 设置llm相关属性
        if (request.getLlm() != null) {
            // 诊断日志：确认 rag/advisor 字段是否从前端正确传递到后端
            log.info("update robot llm: ragRewriteEnabled={}, ragMultiQueryEnabled={}, safeGuardEnabled={}, memoryEnabled={}, reReadingEnabled={}",
                    request.getLlm().getRagRewriteEnabled(),
                    request.getLlm().getRagMultiQueryEnabled(),
                    request.getLlm().getSafeGuardEnabled(),
                    request.getLlm().getMemoryEnabled(),
                    request.getLlm().getReReadingEnabled());
            // 回填 textProviderUid：编辑保存时若 UID 缺失也尝试按 type 补全，避免历史数据对话失败
            RobotLlm requestLlm = request.getLlm();
            resolveTextProviderUid(requestLlm, robot.getOrgUid());
            // 实时语音配置合并：旧客户端/其他编辑入口提交的 llm 不含 realtimeVoice（为 null）时保留已保存配置，
            // 避免整体 setLlm 把新字段清空；显式关闭须传 realtimeVoice.enabled=false。
            requestLlm.setRealtimeVoice(
                    RobotRealtimeVoice.merge(robot.getLlm() != null ? robot.getLlm().getRealtimeVoice() : null,
                            requestLlm.getRealtimeVoice()));
            robot.setLlm(requestLlm);
        }
        //
        RobotEntity updateRobot = save(robot);
        if (updateRobot == null) {
            throw new RuntimeException("update robot failed");
        }

        return convertToResponse(updateRobot);
    }

    @Transactional
    public ThreadResponse createLlmThread(ThreadRequest request) {
        UserEntity owner = authService.getUser();
        if (owner == null) {
            throw new NotLoginException("login required");
        }
        RobotProtobuf robotProtobuf = RobotProtobuf.fromJson(request.getRobot());
        if (robotProtobuf == null) {
            throw new RuntimeException("robot is required");
        }
        // 因为robotProtobuf中没有name字段，所以前端通过uid传递name
        String robotUid = robotProtobuf.getUid();
        if (!StringUtils.hasText(robotUid)) {
            throw new RuntimeException("robotUid is required");
        }
        //
        Optional<RobotEntity> robotOptional = null;
        String topic = null;
        if (RobotConsts.ROBOT_NAME_AGENT_ASSISTANT.equals(robotUid)) {
            robotOptional = findByNameAndOrgUidAndDeletedFalse(robotUid, owner.getOrgUid());
            // 客服助手 org/robot/robotUid/userUid
            topic = TopicUtils.formatOrgRobotThreadTopic(robotUid, owner.getUid());
        } else {
            robotOptional = findByUid(robotProtobuf.getUid());
            // org/robot/robotUid/userUid/randomUid
            topic = TopicUtils.formatOrgRobotLlmThreadTopic(robotUid, owner.getUid(), uidUtils.getUid());
        }
        // 如果没有强制创建新会话，则尝试获取已存在的会话并返回该会话信息
        if (!request.getForceNew()) {
            Optional<ThreadEntity> threadOptional = threadRestService.findFirstByTopicAndOwner(topic, owner);
            if (threadOptional.isPresent()) {
                return threadRestService.convertToResponse(threadOptional.get());
            }
        }
        if (!robotOptional.isPresent()) {
            throw new RuntimeException("robot " + robotUid + " not found");
        }
        //
        RobotEntity robotEntity = robotOptional.get();

        // 从 UserProtobuf 中获取昵称和头像，如果没有则使用机器人默认值
        UserProtobuf userProtobuf = request.getUser();
        String userNickname = null;
        String userAvatar = null;
        if (userProtobuf != null) {
            userNickname = StringUtils.hasText(userProtobuf.getNickname())
                    ? userProtobuf.getNickname()
                    : robotEntity.getNickname();
            userAvatar = StringUtils.hasText(userProtobuf.getAvatar())
                    ? userProtobuf.getAvatar()
                    : AvatarConsts.getLlmThreadDefaultAvatar();
        } else {
            userNickname = robotEntity.getNickname();
            userAvatar = AvatarConsts.getLlmThreadDefaultAvatar();
        }

        // 构建 UserProtobuf
        UserProtobuf threadUser = UserProtobuf.builder()
                .uid(robotUid)
                .nickname(userNickname)
                .avatar(userAvatar)
                .build();
        String user = threadUser.toJson();
        // 存精简版机器人信息（uid/nickname/avatar/type/orgUid），与 createRobotThread 等既有模式一致：
        // thread.robot/agent 仅存身份信息，完整 LLM 配置由对话管线按 uid 从数据库重载（buildRobotFromThread），
        // 避免 prompt 等大字段灌进 thread 列（2026-09-14 列宽收敛 TEXT 决策）
        String robot = ConvertAiUtils.convertToRobotProtobufBasicString(robotEntity);
        // 创建新的 ThreadEntity 并手动设置属性，而不是使用 ModelMapper
        ThreadEntity thread = ThreadEntity.builder()
                .uid(uidUtils.getUid())
                .topic(topic)
                .type(ThreadTypeEnum.LLM.name())
                // .unreadCount(0)
                .hide(request.getHide())
                .user(user)
                .agent(robot)
                .robot(robot)
                .userUid(owner.getUid())
                .owner(owner)
                .level(LevelEnum.ORGANIZATION.name())
                .orgUid(owner.getOrgUid())
                .build();
        //
        ThreadEntity savedThread = threadRestService.save(thread);
        if (savedThread == null) {
            throw new RuntimeException("thread save failed");
        }
        return threadRestService.convertToResponse(savedThread);
    }

    @Transactional
    public ThreadResponse updateLlmThread(ThreadRequest request) {
        //
        String topic = request.getTopic();
        RobotProtobuf robotProtobuf = RobotProtobuf.fromJson(request.getAgent());
        //
        Optional<ThreadEntity> threadOptional = threadRestService.findFirstByTopic(topic);
        if (!threadOptional.isPresent()) {
            throw new RuntimeException("thread not found");
        }
        ThreadEntity thread = threadOptional.get();
        //
        if (robotProtobuf.getLlm() != null && StringUtils.hasText(robotProtobuf.getLlm().getTextProviderUid())) {
            String providerUid = robotProtobuf.getLlm().getTextProviderUid();
            Optional<LlmProviderEntity> llmProviderOptional = llmProviderRestService.findByUid(providerUid);
            if (llmProviderOptional.isPresent()) {
                robotProtobuf.setAvatar(llmProviderOptional.get().getLogo());
                robotProtobuf.setNickname(llmProviderOptional.get().getNickname());
            } else {
                log.warn("llm provider not found, uid: {}", providerUid);
            }
        } else {
            log.warn("skip provider lookup: textProviderUid is empty");
        }
        // 仅存精简版（uid/nickname/avatar/type/orgUid）：thread 列只存身份信息，
        // 完整 LLM 配置由对话管线按 uid 从数据库重载（buildRobotFromThread），
        // 避免前端编辑的完整 RobotProtobuf（含 prompt/tools）灌进 thread 列（2026-09-14 列宽收敛 TEXT 决策）
        String robotBasic = RobotProtobufBasic.fromProtobuf(robotProtobuf).toJson();
        thread.setAgent(robotBasic);
        thread.setRobot(robotBasic);
        thread.setUser(robotBasic);
        log.debug("update llm thread robot basic: threadUid={}", thread.getUid());
        //
        ThreadEntity savedThread = threadRestService.save(thread);
        if (savedThread == null) {
            throw new RuntimeException("thread save failed");
        }
        //
        return ThreadConvertUtils.convertToThreadResponse(savedThread);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse updateAvatar(RobotRequest request) {
        Optional<RobotEntity> robotOptional = findByUid(request.getUid());
        if (!robotOptional.isPresent()) {
            throw new RuntimeException("robot " + request.getUid() + " not found");
        }
        RobotEntity robot = robotOptional.get();
        robot.setAvatar(request.getAvatar());

        RobotEntity updateRobot = save(robot);
        if (updateRobot == null) {
            throw new RuntimeException("update robot failed");
        }
        return convertToResponse(updateRobot);
    }

    @Override
    protected RobotEntity doSave(RobotEntity entity) {
        return robotRepository.save(entity);
    }

    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, allEntries = true),
            @CacheEvict(value = CACHE_RESP, allEntries = true),
            @CacheEvict(value = CACHE_EXISTS, allEntries = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true)
    })
    public void save(List<RobotEntity> entities) {
        robotRepository.saveAll(entities);
    }

    @Override
    public RobotEntity handleOptimisticLockingFailureException(ObjectOptimisticLockingFailureException e,
            RobotEntity entity) {
        try {
            Optional<RobotEntity> latest = robotRepository.findByUid(entity.getUid());
            if (latest.isPresent()) {
                RobotEntity latestEntity = latest.get();
                // 合并需要保留的数据
                // 根据业务需求进行数据合并
                return robotRepository.save(latestEntity);
            }
        } catch (Exception ex) {
            log.error("无法处理乐观锁冲突: {}", ex.getMessage(), ex);
            throw new RuntimeException("无法处理乐观锁冲突: " + ex.getMessage(), ex);
        }
        return null;
    }

    @Override
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #uid", beforeInvocation = true),
            @CacheEvict(value = CACHE_RESP, key = "'uid_' + #uid", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #uid", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    })
    public void deleteByUid(String uid) {
        Optional<RobotEntity> robotOptional = findByUid(uid);
        robotOptional.ifPresent(robot -> {
            robot.setDeleted(true);
            RobotEntity savedEntity = save(robot);
            if (savedEntity == null) {
                throw new RuntimeException("delete robot failed");
            }
        });
    }

    @Override
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", beforeInvocation = true),
            @CacheEvict(value = CACHE_RESP, key = "'uid_' + #request.uid", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    })
    public void delete(RobotRequest request) {
        deleteByUid(request.getUid());
    }

    @Override
    protected Specification<RobotEntity> createSpecification(RobotRequest request) {
        return RobotSpecification.search(request, authService);
    }

    @Override
    protected Page<RobotEntity> executePageQuery(Specification<RobotEntity> spec, Pageable pageable) {
        return robotRepository.findAll(spec, pageable);
    }

    @Override
    public RobotResponse convertToResponse(RobotEntity entity) {
        return modelMapper.map(entity, RobotResponse.class);
    }

    // 创建一个机器人
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #uid", condition = "#uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #uid", condition = "#uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse createDefaultRobot(String orgUid, String uid) {
        // 判断uid是否已经存在
        if (StringUtils.hasText(uid) && existsByUid(uid)) {
            return convertToResponse(findByUid(uid).get());
        }
        //
        RobotRequest robotRequest = RobotRequest.builder()
                .uid(uid)
                .name(I18Consts.I18N_ROBOT_NAME)
                .nickname(I18Consts.I18N_ROBOT_NICKNAME)
                .type(RobotTypeEnum.SERVICE.name())
                .orgUid(orgUid)
                .build();
        //
        return create(robotRequest);
    }

    // 创建一个空白智能体
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #robotUid", condition = "#robotUid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #robotUid", condition = "#robotUid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse createDefaultPromptRobot(String orgUid, String robotUid) {
        // 判断uid是否已经存在
        if (StringUtils.hasText(robotUid) && existsByUid(robotUid)) {
            return convertToResponse(findByUid(robotUid).get());
        }
        // 使用组织默认 Settings（若不存在则创建）并绑定
        RobotSettingsEntity persistedSettings = robotSettingsRestService.getOrCreateDefault(orgUid);
        //
        RobotEntity robot = RobotEntity.builder()
                .uid(robotUid)
                .name(RobotConsts.ROBOT_NAME_VOID_AGENT)
                .nickname("空白智能体")
                .type(RobotTypeEnum.LLM.name())
                .orgUid(orgUid)
                .settings(persistedSettings)
                .build();
        //
        RobotEntity updatedRobot = save(robot);
        if (updatedRobot == null) {
            throw new RuntimeException("save robot failed");
        }
        return convertToResponse(updatedRobot);
    }

    public void initRobotJson(String level, String orgUid) {
        RobotConfiguration config = robotJsonLoader.loadRobots();
        List<Robot> robots = config.getRobots();
        for (Robot robotJson : robots) {
            String categoryUid = ensureRobotCategory(level, orgUid, robotJson.getCategory());
            RobotSettingsEntity persistedSettings = robotSettingsRestService.getOrCreateDefault(orgUid);

            // 默认仅初始化简体中文机器人；多语言 Prompt 由 enterprise/ai 的 Prompt 初始化负责
            createRobotIfAbsent(robotJson, level, orgUid, categoryUid, persistedSettings,
                    robotJson.getName(), resolveLocale(robotJson, LanguageEnum.ZH_CN));
        }
    }

    private String ensureRobotCategory(String level, String orgUid, String categoryName) {
        String categoryUid = null;
        Optional<CategoryEntity> categoryOptional = categoryRestService
                .findByNameAndTypeAndOrgUidAndLevelAndPlatformAndDeleted(
                        categoryName, CategoryTypeEnum.ROBOT.name(), orgUid, level, BytedeskConsts.PLATFORM_BYTEDESK);
        if (!categoryOptional.isPresent()) {
            CategoryRequest categoryRequest = CategoryRequest.builder()
                    .name(categoryName)
                    .order(0)
                    .level(level)
                    .platform(BytedeskConsts.PLATFORM_BYTEDESK)
                    .type(CategoryTypeEnum.ROBOT.name())
                    .orgUid(orgUid)
                    .build();
            CategoryResponse categoryResponse = categoryRestService.create(categoryRequest);
            if (categoryResponse != null) {
                categoryUid = categoryResponse.getUid();
            } else {
                throw new RuntimeException("create category failed");
            }
        } else {
            categoryUid = categoryOptional.get().getUid();
        }
        return categoryUid;
    }

    private RobotJsonLoader.LocaleData resolveLocale(Robot robotJson, LanguageEnum language) {
        if (robotJson == null || robotJson.getI18n() == null) {
            return null;
        }
        RobotJsonLoader.LocaleData zhCn = robotJson.getI18n().getZh_cn();
        RobotJsonLoader.LocaleData en = robotJson.getI18n().getEn();
        RobotJsonLoader.LocaleData zhTw = robotJson.getI18n().getZh_tw();

        // 尽量按目标语言取；缺失时做兜底，避免初始化时 NPE
        switch (language) {
            case EN:
                return en != null ? en : (zhCn != null ? zhCn : zhTw);
            case ZH_TW:
                return zhTw != null ? zhTw : (zhCn != null ? zhCn : en);
            case ZH_CN:
            default:
                return zhCn != null ? zhCn : (en != null ? en : zhTw);
        }
    }

    private void createRobotIfAbsent(
            Robot robotJson,
            String level,
            String orgUid,
            String categoryUid,
            RobotSettingsEntity persistedSettings,
            String robotName,
            RobotJsonLoader.LocaleData localeData) {

        if (!StringUtils.hasText(robotName)) {
            return;
        }

        Optional<RobotEntity> robotOptional = findByNameAndOrgUidAndDeletedFalse(robotName, orgUid);
        if (robotOptional.isPresent()) {
            syncRobotTypeFromJson(robotOptional.get(), robotJson);
            syncSystemRobotDefaults(robotOptional.get(), robotName, localeData);
            return;
        }

        RobotLlm robotLlm = RobotLlm.builder()
                .prompt(localeData != null ? localeData.getPrompt() : null)
                .build();

        if (RobotConsts.ROBOT_NAME_KB_TRANSLATION.equals(robotName)) {
            robotLlm.setTextProvider(com.bytedesk.core.llm.LlmDefaults.DEFAULT_CHAT_PROVIDER);
            robotLlm.setTextModel(RobotConsts.ROBOT_MODEL_KB_TRANSLATION);
            robotLlm.setTemperature(0.0);
            robotLlm.setTopP(0.8);
        }

        String robotUid = uidUtils.getUid();

        // Ensure the chosen UID is unique. If it already exists (including soft-deleted
        // records), generate a new one to avoid unique constraint violations on `uuid`.
        try {
            if (existsByUid(robotUid)) {
                log.warn("robotUid {} already exists, generating a new uid to avoid conflict", robotUid);
                do {
                    robotUid = uidUtils.getUid();
                } while (existsByUid(robotUid));
            }
        } catch (Exception ex) {
            log.warn("failed to check uid existence for {}: {}", robotUid, ex.getMessage());
            robotUid = uidUtils.getUid();
        }

        RobotEntity robot = RobotEntity.builder()
                .uid(robotUid)
                .name(robotName)
                .nickname(localeData != null ? localeData.getNickname() : null)
                .avatar(AvatarConsts.getDefaultRobotAvatar())
                .description(localeData != null ? localeData.getDescription() : null)
                .type(robotJson.getType())
                .llm(robotLlm)
                .categoryUid(categoryUid)
                .level(level)
                .orgUid(orgUid)
                .settings(persistedSettings)
                .system(true)
                .build();

        try {
            save(robot);
        } catch (org.springframework.dao.DataIntegrityViolationException dive) {
            log.warn("skipping robot creation due to DataIntegrityViolation for uid {}: {}", robotUid,
                    dive.getMessage());
        } catch (Exception ex) {
            log.error("failed to save robot {}: {}", robotUid, ex.getMessage(), ex);
        }
    }

    private void syncRobotTypeFromJson(RobotEntity robotEntity, Robot robotJson) {
        if (robotEntity == null || robotJson == null || !StringUtils.hasText(robotJson.getType())) {
            return;
        }
        if (robotJson.getType().equals(robotEntity.getType())) {
            return;
        }

        String oldType = robotEntity.getType();
        robotEntity.setType(robotJson.getType());
        try {
            save(robotEntity);
            log.info("synced robot type from robots.json, name={}, orgUid={}, oldType={}, newType={}",
                    robotEntity.getName(), robotEntity.getOrgUid(), oldType, robotJson.getType());
        } catch (Exception ex) {
            log.error("failed to sync robot type from robots.json, name={}, orgUid={}, targetType={}, err={}",
                    robotEntity.getName(), robotEntity.getOrgUid(), robotJson.getType(), ex.getMessage(), ex);
        }

    }

    private void syncSystemRobotDefaults(RobotEntity robotEntity, String robotName,
            RobotJsonLoader.LocaleData localeData) {
        if (robotEntity == null || !RobotConsts.ROBOT_NAME_KB_TRANSLATION.equals(robotName)) {
            return;
        }
        if (robotEntity.getLlm() == null) {
            robotEntity.setLlm(RobotLlm.builder().build());
        }

        boolean changed = false;
        String prompt = localeData != null ? localeData.getPrompt() : null;
        if (prompt != null && StringUtils.hasText(prompt) && !prompt.equals(robotEntity.getLlm().getPrompt())) {
            robotEntity.getLlm().setPrompt(prompt);
            changed = true;
        }
        if (!StringUtils.hasText(robotEntity.getLlm().getTextProvider())) {
            robotEntity.getLlm().setTextProvider(com.bytedesk.core.llm.LlmDefaults.DEFAULT_CHAT_PROVIDER);
            changed = true;
        }
        if (!RobotConsts.ROBOT_MODEL_KB_TRANSLATION.equals(robotEntity.getLlm().getTextModel())) {
            robotEntity.getLlm().setTextModel(RobotConsts.ROBOT_MODEL_KB_TRANSLATION);
            changed = true;
        }
        if (robotEntity.getLlm().getTemperature() == null || robotEntity.getLlm().getTemperature() != 0.0d) {
            robotEntity.getLlm().setTemperature(0.0d);
            changed = true;
        }
        if (robotEntity.getLlm().getTopP() == null || robotEntity.getLlm().getTopP() != 0.8d) {
            robotEntity.getLlm().setTopP(0.8d);
            changed = true;
        }

        if (!changed) {
            return;
        }

        try {
            save(robotEntity);
            log.info("synced kb translation robot defaults to model={} for orgUid={}",
                    RobotConsts.ROBOT_MODEL_KB_TRANSLATION, robotEntity.getOrgUid());
        } catch (Exception ex) {
            log.error("failed to sync kb translation robot defaults for orgUid={}, err={}",
                    robotEntity.getOrgUid(), ex.getMessage(), ex);
        }
    }

    // 创建智能体机器人（LLM 配置请通过 RobotSettings 进行）
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse createPromptRobot(RobotRequest request) {
        RobotEntity robot = modelMapper.map(request, RobotEntity.class);
        robot.setUid(uidUtils.getUid());
        robot.setType(RobotTypeEnum.LLM.name());
        RobotEntity savedRobot = save(robot);
        if (savedRobot == null) {
            throw new RuntimeException("create robot failed");
        }
        return convertToResponse(savedRobot);
    }

    // update prompt robot
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse updatePromptRobot(RobotRequest request) {
        Optional<RobotEntity> robotOptional = findByUid(request.getUid());
        if (!robotOptional.isPresent()) {
            throw new RuntimeException("robot " + request.getUid() + " not found");
        }
        //
        RobotEntity robot = robotOptional.get();
        // robot = modelMapper.map(request, RobotEntity.class);
        robot.setName(request.getName());
        robot.setNickname(request.getNickname());
        robot.setAvatar(request.getAvatar());
        robot.setDescription(request.getDescription());
        robot.setCategoryUid(request.getCategoryUid());
        // LLM 配置已迁移至 RobotSettings，请更新 RobotSettings 的 draftLlm 并发布
        //
        RobotEntity savedRobot = save(robot);
        if (savedRobot == null) {
            throw new RuntimeException("update robot " + request.getUid() + " failed");
        }
        return convertToResponse(savedRobot);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse updatePromptText(RobotRequest request) {
        if (!StringUtils.hasText(request.getUid())) {
            throw new IllegalArgumentException("robot uid is required");
        }
        Optional<RobotEntity> robotOptional = findByUid(request.getUid());
        if (!robotOptional.isPresent()) {
            throw new NotFoundException("Robot not found with UID: " + request.getUid());
        }
        String newPrompt = resolvePromptValue(request);
        if (!StringUtils.hasText(newPrompt)) {
            throw new IllegalArgumentException("prompt is required");
        }
        RobotEntity robot = robotOptional.get();
        RobotLlm robotLlm = robot.getLlm();
        if (robotLlm == null) {
            robotLlm = new RobotLlm();
        }
        robotLlm.setPrompt(newPrompt);
        robot.setLlm(robotLlm);
        RobotEntity savedRobot = save(robot);
        if (savedRobot == null) {
            throw new RuntimeException("update robot prompt " + request.getUid() + " failed");
        }
        return convertToResponse(savedRobot);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse updateRegisteredAgentTools(RobotRequest request) {
        if (request == null || !StringUtils.hasText(request.getUid()) || request.getLlm() == null) {
            throw new IllegalArgumentException("robot uid and tool configuration are required");
        }
        RobotEntity robot = findByUid(request.getUid())
                .orElseThrow(() -> new NotFoundException("Robot not found with UID: " + request.getUid()));
        RobotLlm llm = robot.getLlm() == null ? new RobotLlm() : robot.getLlm();
        List<String> tools = request.getLlm().getTools() == null
                ? List.of()
                : request.getLlm().getTools();
        llm.setTools(new ArrayList<>(tools));
        robot.setLlm(llm);
        RobotEntity savedRobot = save(robot);
        if (savedRobot == null) {
            throw new RuntimeException("update robot tools " + request.getUid() + " failed");
        }
        return convertToResponse(savedRobot);
    }

    // 知识库更新请通过 RobotSettings 接口更新 kbEnabled/kbUid
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse updateKbUid(RobotRequest request) {
        // Deprecated path retained for compatibility; use RobotSettings APIs instead.
        log.warn("updateKbUid is deprecated. Please use RobotSettings APIs to update kbEnabled/kbUid.");
        if (!StringUtils.hasText(request.getUid())) {
            throw new RuntimeException("robot uid is required");
        }
        Optional<RobotEntity> robotOptional = findByUid(request.getUid());
        if (!robotOptional.isPresent()) {
            throw new NotFoundException("Robot not found with UID: " + request.getUid());
        }
        robotOptional.get().setKbEnabled(request.getKbEnabled());
        robotOptional.get().setKbUid(request.getKbUid());
        RobotEntity savedEntity = save(robotOptional.get());
        if (savedEntity == null) {
            throw new RuntimeException("update robot kbUid failed");
        }
        return convertToResponse(savedEntity);
    }

    /**
     * 仅更新机器人的文本模型配置（textProvider / textProviderUid / textModel）。
     * <p>用于在机器人列表中快速切换模型供应商与模型，而无需加载完整 RobotLlm 编辑抽屉。
     * 该接口会保留机器人原有的其他 LLM 参数（temperature/topP/prompt 等），仅覆盖模型相关字段。
     * 若传入的 textProviderUid 为空但 textProvider(type) 有值，会调用 resolveTextProviderUid 尝试回填。
     */
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = CACHE_ENTITY, key = "'uid_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_EXISTS, key = "'exists_' + #request.uid", condition = "#request != null && #request.uid != null", beforeInvocation = true),
            @CacheEvict(value = CACHE_NAME_ORG, allEntries = true, beforeInvocation = true)
    }, put = {
            @CachePut(value = CACHE_RESP, key = "'uid_' + #result.uid", unless = "#result == null")
    })
    public RobotResponse updateModel(RobotRequest request) {
        if (!StringUtils.hasText(request.getUid())) {
            throw new IllegalArgumentException("robot uid is required");
        }
        Optional<RobotEntity> robotOptional = findByUid(request.getUid());
        if (!robotOptional.isPresent()) {
            throw new NotFoundException("Robot not found with UID: " + request.getUid());
        }
        RobotEntity robot = robotOptional.get();

        // 仅更新模型相关字段，保留其他 LLM 配置
        RobotLlm llm = robot.getLlm();
        if (llm == null) {
            llm = RobotLlm.builder().build();
        }
        if (request.getLlm() != null) {
            RobotLlm requestLlm = request.getLlm();
            if (StringUtils.hasText(requestLlm.getTextProvider())) {
                llm.setTextProvider(requestLlm.getTextProvider());
            }
            if (StringUtils.hasText(requestLlm.getTextProviderUid())) {
                llm.setTextProviderUid(requestLlm.getTextProviderUid());
            } else {
                // 前端切换了 provider(type) 但未带 UID 时清空，由 resolveTextProviderUid 重新回填
                llm.setTextProviderUid(null);
            }
            if (StringUtils.hasText(requestLlm.getTextModel())) {
                llm.setTextModel(requestLlm.getTextModel());
            }
        }
        // 回填 textProviderUid：保证切换后即可直接对话
        resolveTextProviderUid(llm, robot.getOrgUid());
        robot.setLlm(llm);

        RobotEntity savedEntity = save(robot);
        if (savedEntity == null) {
            throw new RuntimeException("update robot model failed");
        }
        return convertToResponse(savedEntity);
    }

    @Override
    public RobotExcel convertToExcel(RobotEntity entity) {
        RobotExcel robotExcel = modelMapper.map(entity, RobotExcel.class);
        try {
            if (entity.getSettings() != null && entity.getLlm() != null) {
                robotExcel.setPrompt(entity.getLlm().getPrompt());
            }
        } catch (Exception ignored) {
        }
        return robotExcel;
    }

    public RobotEntity convertExcelToRobot(RobotExcel excel, String kbType, String fileUid, String kbUid,
            String orgUid) {

        RobotEntity robot = modelMapper.map(excel, RobotEntity.class);
        robot.setUid(uidUtils.getUid());
        robot.setType(RobotTypeEnum.LLM.name());
        robot.setAvatar(AvatarConsts.getDefaultRobotAvatar());
        robot.setOrgUid(orgUid);

        return robot;
    }

    /**
     * 惰性回填 textProviderUid（组织级优先，平台级兜底），成功后持久化。
     * <p>robots.json 创建的系统机器人通常早于服务商配置创建，textProviderUid 可能为空，
     * 导致 DashscopeService.resolveProvider 抛出 "RobotLlm or textProviderUid is null"。
     * 此处在使用侧（如 AbstractRobotService.processSyncRequest）调用，配置好服务商后即可自愈。
     *
     * @return true 表示发生了回填并已保存
     */
    public boolean backfillTextProviderUid(RobotEntity robot) {
        if (robot == null || robot.getLlm() == null
                || StringUtils.hasText(robot.getLlm().getTextProviderUid())) {
            return false;
        }
        resolveTextProviderUid(robot.getLlm(), robot.getOrgUid());
        if (!StringUtils.hasText(robot.getLlm().getTextProviderUid())) {
            return false;
        }
        try {
            save(robot);
            log.info("backfillTextProviderUid: robot={} orgUid={} providerUid={}",
                    robot.getUid(), robot.getOrgUid(), robot.getLlm().getTextProviderUid());
            return true;
        } catch (Exception ex) {
            log.warn("backfillTextProviderUid save failed, robot={}, err={}", robot.getUid(), ex.getMessage());
            return false;
        }
    }

    /**
     * 解析并回填 textProviderUid。
     * <p>当 textProviderUid 为空但 textProvider（type）有值时，按 type 从「组织级 → 平台级」provider
     * 中查找并回填 UID。这样无论是通过 RobotModal 快速新建（不传 llm）还是通过抽屉编辑保存，
     * 只要存在对应类型的 provider 记录，机器人即可直接对话，避免 DashscopeService.resolveProvider
     * 抛出 "RobotLlm or textProviderUid is null"。
     *
     * <p>注意：本方法仅做尽力补全，找不到时不抛异常（保持原有行为，由上层服务统一报错提示）。
     */
    private void resolveTextProviderUid(RobotLlm llm, String orgUid) {
        if (llm == null) {
            return;
        }
        if (StringUtils.hasText(llm.getTextProviderUid())) {
            return;
        }
        String type = llm.getTextProvider();
        if (!StringUtils.hasText(type)) {
            return;
        }
        // 1) 组织级 provider 优先
        if (StringUtils.hasText(orgUid)) {
            try {
                Optional<LlmProviderEntity> orgProvider = llmProviderRestService.findByTypeAndOrgUid(type, orgUid);
                if (orgProvider.isPresent()) {
                    llm.setTextProviderUid(orgProvider.get().getUid());
                    log.info("resolveTextProviderUid: bound org provider uid={} type={} orgUid={}",
                            orgProvider.get().getUid(), type, orgUid);
                    return;
                }
            } catch (Exception ex) {
                log.warn("resolveTextProviderUid findByTypeAndOrgUid failed, type={}, orgUid={}, err={}",
                        type, orgUid, ex.getMessage());
            }
        }
        // 2) 回退到平台级 provider（取第一个）
        try {
            List<LlmProviderEntity> platformProviders = llmProviderRestService.findByType(type, LevelEnum.PLATFORM.name());
            if (platformProviders != null && !platformProviders.isEmpty()) {
                String platformUid = platformProviders.get(0).getUid();
                llm.setTextProviderUid(platformUid);
                log.info("resolveTextProviderUid: bound platform provider uid={} type={} orgUid={}",
                        platformUid, type, orgUid);
                return;
            }
        } catch (Exception ex) {
            log.warn("resolveTextProviderUid findByType(platform) failed, type={}, err={}", type, ex.getMessage());
        }
        log.warn("resolveTextProviderUid: no provider found for type={} orgUid={}, textProviderUid remains null",
                type, orgUid);
    }

    private String resolvePromptValue(RobotRequest request) {
        if (StringUtils.hasText(request.getPrompt())) {
            return request.getPrompt();
        }
        if (request.getLlm() != null && StringUtils.hasText(request.getLlm().getPrompt())) {
            return request.getLlm().getPrompt();
        }
        return null;
    }

}
