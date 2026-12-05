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

import com.bytedesk.core.constant.I18Consts;

/**
 * 审计日志「失败原因」的稳定 key 集合。
 *
 * <p>尽量复用登录链路已有的 i18n key（前端可直接翻译）；对没有 i18n key 的分支
 * （如 OrgMaxMembersExceededException 携带的是翻译后的文案）定义独立 key，
 * 并在 messages*.properties 中补充对应文案（规划 D8）。</p>
 */
public final class LoginLogFailReasons {

    private LoginLogFailReasons() {
    }

    // ---- 直接复用登录链路的 i18n key ----
    public static final String USERNAME_OR_PASSWORD_INCORRECT = I18Consts.I18N_USERNAME_OR_PASSWORD_INCORRECT;
    public static final String CAPTCHA_ERROR = I18Consts.I18N_AUTH_CAPTCHA_ERROR;
    public static final String CAPTCHA_VALIDATE_FAILED = I18Consts.I18N_AUTH_CAPTCHA_VALIDATE_FAILED;
    public static final String USERNAME_REQUIRED = I18Consts.I18N_AUTH_USERNAME_REQUIRED;
    public static final String PASSWORD_REQUIRED = I18Consts.I18N_AUTH_PASSWORD_REQUIRED;
    public static final String PASSWORD_DECRYPT_FAILED = I18Consts.I18N_AUTH_PASSWORD_DECRYPT_FAILED;
    public static final String USER_NOT_REGISTERED = I18Consts.I18N_AUTH_USER_NOT_REGISTERED;
    public static final String ACCESS_TOKEN_INVALID = I18Consts.I18N_AUTH_ACCESS_TOKEN_INVALID;
    public static final String USERNAME_MOBILE_MISMATCH = I18Consts.I18N_AUTH_USERNAME_MOBILE_MISMATCH;
    public static final String MEMBER_FORCE_LOGOUT = I18Consts.I18N_FORCE_LOGOUT_REASON;

    // ---- 审计专用 key（文案见 messages*.properties） ----
    /** 账号已锁定 / 失败次数用尽（AuthLoginRetryHelper 返回的带参数文案不落库，统一记此 key） */
    public static final String ACCOUNT_LOCKED = I18Consts.I18N_LOGIN_LOG_REASON_ACCOUNT_LOCKED;
    /** 组织成员数已达上限（OrgMaxMembersExceededException） */
    public static final String ORG_MAX_MEMBERS_EXCEEDED = I18Consts.I18N_LOGIN_LOG_REASON_ORG_MAX_MEMBERS;
    /** 旧密码错误（change/password） */
    public static final String OLD_PASSWORD_INCORRECT = I18Consts.I18N_LOGIN_LOG_REASON_OLD_PASSWORD_INCORRECT;
    /** 验证码错误或已过期（reset/password） */
    public static final String VERIFY_CODE_INVALID = I18Consts.I18N_LOGIN_LOG_REASON_VERIFY_CODE_INVALID;
    /** 目标用户不存在（admin/change/password） */
    public static final String USER_NOT_FOUND = I18Consts.I18N_LOGIN_LOG_REASON_USER_NOT_FOUND;
    /** 兜底：未归类的异常 */
    public static final String UNKNOWN = I18Consts.I18N_LOGIN_LOG_REASON_UNKNOWN;

    // ---- 第三方登录（enterprise）专用 key ----
    /** 第三方登录开关未开启（bytedesk.oauth.<provider>.enabled=false） */
    public static final String PROVIDER_DISABLED = I18Consts.I18N_LOGIN_LOG_REASON_PROVIDER_DISABLED;
    /** 未携带 code / ticket / idToken（凭证本身不记录） */
    public static final String CODE_REQUIRED = I18Consts.I18N_LOGIN_LOG_REASON_CODE_REQUIRED;
    /** 第三方 provider 校验失败或不可用（code 换 token、ticket 校验、userinfo 拉取失败） */
    public static final String PROVIDER_VERIFY_FAILED = I18Consts.I18N_LOGIN_LOG_REASON_PROVIDER_VERIFY_FAILED;
    /** 第三方未返回可用的用户标识 / 邮箱 */
    public static final String PROVIDER_NO_IDENTIFIER = I18Consts.I18N_LOGIN_LOG_REASON_PROVIDER_NO_IDENTIFIER;
}
