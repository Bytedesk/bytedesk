/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:35:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.asr;

import java.util.Map;

import org.springframework.stereotype.Component;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.core.rbac.user.UserEntity;

import lombok.RequiredArgsConstructor;

/**
 * 异步音频任务的归属账本（规划 §4.4 / R9）。
 *
 * <p>百炼任务 ID 由上游账号全局分配，多个租户共用同一个 API Key 时，仅凭 ID 不能证明归属。
 * 提交任务时记录 {@code taskId → (providerUid, orgUid, userUid)}；查询时只有同一组织的用户
 * （或超级管理员）才能读取。账本未命中（进程重启、其他实例提交）时回退到管理员门禁，避免误拒又防止越权。</p>
 *
 * <p>内存态实现为单实例语义；多实例部署需改为共享存储（规划 D6）。</p>
 */
@Component
@RequiredArgsConstructor
public class DashscopeAudioTaskOwnership {

    private static final int MAX_ENTRIES = 10_000;

    private final Map<String, Owner> owners = new java.util.concurrent.ConcurrentHashMap<>();

    private final AliyunRestClientSupport support;

    /** Owner of a submitted task. */
    public record Owner(String providerUid, String orgUid, String userUid) {
    }

    /** Record who submitted {@code taskId}. */
    public void record(String taskId, String providerUid) {
        if (taskId == null || taskId.isBlank()) {
            return;
        }
        if (owners.size() >= MAX_ENTRIES) {
            // Bound memory: drop the ledger rather than grow without limit. Misses fall back to the admin gate.
            owners.clear();
        }
        UserEntity user = support.currentUser();
        String orgUid = user == null || user.getCurrentOrganization() == null ? null : user.getCurrentOrganization().getUid();
        owners.put(taskId, new Owner(providerUid, orgUid, user == null ? null : user.getUid()));
    }

    /**
     * Require that the current user may read {@code taskId}: a ledger hit must match the organization
     * (or the user must be a super user); a miss requires organization-admin rights.
     */
    public void requireAccess(String taskId, String providerUid) {
        Owner owner = owners.get(taskId);
        if (owner == null) {
            if (!support.isOrgAdminOrSuperUser()) {
                throw AliyunProviderException.forbidden(
                        "Task is not owned by this organization; only organization administrators may query unknown tasks");
            }
            return;
        }
        if (providerUid != null && !providerUid.isBlank() && !providerUid.equals(owner.providerUid())) {
            throw AliyunProviderException.forbidden("Task does not belong to the requested provider");
        }
        UserEntity user = support.currentUser();
        if (user == null) {
            throw AliyunProviderException.forbidden("Authentication is required");
        }
        if (user.isSuperUser()) {
            return;
        }
        String orgUid = user.getCurrentOrganization() == null ? null : user.getCurrentOrganization().getUid();
        if (orgUid == null || !orgUid.equals(owner.orgUid())) {
            throw AliyunProviderException.forbidden("Task does not belong to the current organization");
        }
    }
}
