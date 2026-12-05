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
 * 登录/改密审计日志的「方式」。
 *
 * <p>规划：docs/plans/2026-12-03-login-password-audit-log-plan.md §4.1</p>
 */
public enum LoginMethodEnum {

    // ---- 登录方式（category = LOGIN） ----
    /** 用户名 + 密码（明文或 AES 密文传输均归此方式） */
    USERNAME,
    /** 手机号 + 验证码 */
    MOBILE,
    /** 邮箱 + 验证码 */
    EMAIL,
    /** 长期访问令牌登录（/login/accessToken） */
    ACCESS_TOKEN,
    /** 扫码登录 */
    SCAN,
    /** LDAP 账号密码 */
    LDAP,
    /** CAS 单点登录（ticket 校验） */
    CAS,
    /** OIDC */
    OIDC,
    /** OAuth2 */
    OAUTH2,
    /** GitHub OAuth */
    GITHUB,
    /** Google OAuth */
    GOOGLE,
    /** Facebook OAuth */
    FACEBOOK,
    /** 微信 OAuth / 网页授权 */
    WECHAT,
    /** 企业微信 */
    WECHAT_WORK,
    /** 钉钉 */
    DINGTALK,
    /** 飞书 */
    FEISHU,
    /** 抖音 */
    DOUYIN,
    /** Apple 登录 */
    APPLE,
    /** OpenID */
    OPENID,

    // ---- 改密方式（category = PASSWORD） ----
    /** 已登录用户凭旧密码修改自己的密码（/change/password） */
    PASSWORD_CHANGE,
    /** 用户凭短信/邮箱验证码重置密码（/reset/password） */
    PASSWORD_RESET,
    /** 管理员重置成员密码（/admin/change/password） */
    PASSWORD_ADMIN_RESET;

    /**
     * 宽松解析：忽略大小写与首尾空白，未知值返回 null（不抛异常，避免影响审计写入）。
     */
    public static LoginMethodEnum fromValue(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        for (LoginMethodEnum method : values()) {
            if (method.name().equalsIgnoreCase(trimmed)) {
                return method;
            }
        }
        return null;
    }
}
