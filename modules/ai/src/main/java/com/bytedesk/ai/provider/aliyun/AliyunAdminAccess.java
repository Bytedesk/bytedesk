/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 共享上游账号下「按 ID 操作」资源（任务查询、文件详情 / 删除）的门禁（规划 D11）。
 *
 * <p>百炼任务 ID / 文件 ID 由上游账号全局分配，多个租户共用同一个 API Key 时，凭用户自报的 ID 无法证明归属。
 * 在引入归属持久化之前，这类操作仅开放给组织管理员 / 超级管理员（他们对该上游账号拥有全范围权限）。</p>
 *
 * <p>上传与列表不受此限：列表只返回该 provider 账号下的资源，调用方须已通过 provider 租户校验。</p>
 */
@Component
@RequiredArgsConstructor
public class AliyunAdminAccess {

    private final AliyunRestClientSupport support;

    /**
     * 要求当前用户为组织管理员或超级管理员，否则抛 FORBIDDEN。
     */
    public void requireAdmin() {
        if (!support.isOrgAdminOrSuperUser()) {
            throw AliyunProviderException.forbidden(
                    "Task and file operations by id are restricted to organization administrators");
        }
    }
}
