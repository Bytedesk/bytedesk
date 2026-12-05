/*
 * @Author: jackning 270580156@qq.com
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.login_log;

/**
 * 登录/改密审计日志接口权限。
 *
 * <p>只有 READ / EXPORT 两个只读权限；审计日志只追加，不提供写接口。
 * 授权链：{@code RoleInitializer#initAuthority} 把权限落库 → 超级管理员经
 * {@code UserConvertUtils#filterUserGrantedAuthorities}（读库中全量 authority）自动获得；
 * {@code RoleAuthorityRules#isAdminExcludedPermission} 把两者排除在 ROLE_ADMIN 默认集之外，
 * 普通角色默认不分配；Service 层另有 superUser 强校验兜底。</p>
 */
public class LoginLogPermissions {

    public static final String LOGIN_LOG_PREFIX = "LOGIN_LOG_";

    public static final String MODULE_NAME = "LOGIN_LOG";

    public static final String LOGIN_LOG_READ = "LOGIN_LOG_READ";
    public static final String LOGIN_LOG_EXPORT = "LOGIN_LOG_EXPORT";

    public static final String HAS_LOGIN_LOG_READ = "hasAuthority('" + LOGIN_LOG_READ + "')";
    public static final String HAS_LOGIN_LOG_EXPORT = "hasAuthority('" + LOGIN_LOG_EXPORT + "')";
}
