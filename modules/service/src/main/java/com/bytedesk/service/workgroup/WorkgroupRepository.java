/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-01-29 16:19:51
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-08-11 09:28:39
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *  Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  仅支持企业内部员工自用，严禁用于销售、二次销售或者部署SaaS方式销售 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.service.workgroup;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.bytedesk.service.agent.AgentEntity;

public interface WorkgroupRepository extends JpaRepository<WorkgroupEntity, Long>, JpaSpecificationExecutor<WorkgroupEntity> {

    Optional<WorkgroupEntity> findByUid(String uid);

    Optional<WorkgroupEntity> findByUidAndOrgUidAndDeletedFalse(String uid, String orgUid);

    /**
     * 按 uid 查询并一次性预加载运行时所需的全部 settings 关联（published + draft）及 agents。
     * 替代原先在 service 层通过 toString() 逐个触发懒加载的做法（每次 40+ 条 SQL），消除 N+1 查询。
     * 注意：admins 与 agents 均为 List（bag），Hibernate 不允许在同一查询中同时 fetch 多个 bag
     * （MultipleBagFetchException），因此 admins 在 service 层单独初始化。
     */
    @EntityGraph(attributePaths = { "settings",
            "settings.serviceSettings", "settings.draftServiceSettings",
            "settings.triggerSettings", "settings.draftTriggerSettings",
            "settings.queueSettings", "settings.draftQueueSettings",
            "settings.messageLeaveSettings", "settings.draftMessageLeaveSettings",
            "settings.robotSettings", "settings.draftRobotSettings",
            "settings.autoReplySettings", "settings.draftAutoReplySettings",
            "settings.worktimeSettings", "settings.draftWorktimeSettings",
            "settings.robotToAgentSettings", "settings.draftRobotToAgentSettings",
            "settings.webrtcSettings", "settings.draftWebrtcSettings",
            "settings.inviteSettings", "settings.draftInviteSettings",
            "settings.intentionSettings", "settings.draftIntentionSettings",
            "settings.emotionSettings", "settings.draftEmotionSettings",
            "settings.summarySettings", "settings.draftSummarySettings",
            "settings.autoResolvedSettings", "settings.draftAutoResolvedSettings",
            "agents", "messageLeaveAgent" })
    Optional<WorkgroupEntity> findWithSettingsByUid(String uid);

    boolean existsByUid(String uid);

    List<WorkgroupEntity> findByDeletedFalse();

    List<WorkgroupEntity> findByOrgUidAndDeletedFalse(String orgUid);

    Page<WorkgroupEntity> findByOrgUidAndDeletedFalse(String orgUid, Pageable pageable);

    long countByOrgUidAndDeletedFalse(String orgUid);

    /**
     * 查找包含指定客服的所有工作组
     * 
     * @param agent 客服实体
     * @return 包含该客服的工作组列表
     */
    List<WorkgroupEntity> findByAgentsContaining(AgentEntity agent);
    
    /**
     * 通过客服UID查找包含该客服的所有工作组
     * 
     * @param agentUid 客服UID
     * @return 包含该客服的工作组列表
     */
    @Query("SELECT w FROM WorkgroupEntity w JOIN w.agents a WHERE a.uid = :agentUid")
    List<WorkgroupEntity> findByAgentUid(@Param("agentUid") String agentUid);

    /**
     * 通过管理员客服UID查找其管理的工作组
     */
    @Query("SELECT w FROM WorkgroupEntity w JOIN w.admins a WHERE a.uid = :agentUid")
    List<WorkgroupEntity> findByAdminAgentUid(@Param("agentUid") String agentUid);

    /**
     * 批量查询多个管理员客服所管理的工作组，并预加载匹配到的 admins 关系。
     */
    @Query("SELECT DISTINCT w FROM WorkgroupEntity w JOIN FETCH w.admins a WHERE a.uid IN :agentUids AND w.deleted = false AND (:orgUid IS NULL OR :orgUid = '' OR w.orgUid = :orgUid)")
    List<WorkgroupEntity> findByAdminAgentUids(@Param("agentUids") List<String> agentUids, @Param("orgUid") String orgUid);

    @Query("SELECT w.uid FROM WorkgroupEntity w WHERE w.settings.uid = :settingsUid AND w.deleted = false")
    List<String> findUidsBySettingsUid(@Param("settingsUid") String settingsUid);
}
