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

import com.bytedesk.core.base.BaseEntity;
import com.bytedesk.core.constant.BytedeskConsts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

/**
 * 登录 / 登录尝试 / 修改密码 审计日志。
 *
 * <p>与 {@code bytedesk_core_action}（操作日志，只记成功操作、user 为 ManyToOne）分开：
 * 这里每次尝试（不论成败）一行，身份信息用快照列保存，便于用户不存在 / 用户后来改了手机号时仍可追溯。</p>
 *
 * <p>数据库表：bytedesk_core_login_log。
 * 复用 BaseEntity 的 uid / userUid / orgUid / platform / createdAt / deleted 列。</p>
 *
 * <p>安全边界：本表<b>绝不</b>保存密码明文、AES 密文、passwordSalt、验证码、access token、OAuth code/ticket。</p>
 *
 * <p>规划：docs/plans/2026-12-03-login-password-audit-log-plan.md §4.1</p>
 */
@Data
@Entity
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "bytedesk_core_login_log", indexes = {
        @Index(name = "idx_login_log_created_at", columnList = "created_at"),
        @Index(name = "idx_login_log_category_result", columnList = "category, result"),
        @Index(name = "idx_login_log_user_uid", columnList = "user_uid"),
        @Index(name = "idx_login_log_identifier", columnList = "identifier"),
        @Index(name = "idx_login_log_ip", columnList = "ip")
})
public class LoginLogEntity extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** {@link LoginLogCategoryEnum#name()}：LOGIN / PASSWORD */
    @Column(name = "category", length = 16, nullable = false)
    private String category;

    /** {@link LoginMethodEnum#name()} */
    @Column(name = "method", length = 32, nullable = false)
    private String method;

    /** {@link LoginLogResultEnum#name()}：SUCCESS / FAILURE */
    @Column(name = "result", length = 16, nullable = false)
    private String result;

    /**
     * 失败原因的稳定 i18n key（如 i18n.auth.username.or.password.incorrect），
     * 不保存翻译后的文案；成功时为 null。
     */
    @Column(name = "fail_reason", length = 64)
    private String failReason;

    /** 用户提交的原始身份标识：用户名 / 手机号(含国家码) / 邮箱 / 第三方 openid 等 */
    @Column(name = "identifier", length = 255)
    private String identifier;

    /** USERNAME / MOBILE / EMAIL / OPEN_ID / LDAP_UID，便于按类型分别筛选 */
    @Column(name = "identifier_type", length = 16)
    private String identifierType;

    /** 命中用户的用户名快照（失败且账号不存在时为 null） */
    @Column(name = "username", length = 64)
    private String username;

    /** 命中用户的昵称快照 */
    @Column(name = "nickname", length = 64)
    private String nickname;

    /** 命中用户的手机号快照，格式与 UserEntity.mobile 一致 */
    @Column(name = "mobile", length = 32)
    private String mobile;

    /** 命中用户的邮箱快照 */
    @Column(name = "email", length = 128)
    private String email;

    /** 仅管理员重置他人密码时有值：执行操作的管理员 uid；其它场景等于 userUid */
    @Column(name = "operator_uid", length = 64)
    private String operatorUid;

    /** 客户端 IP（已处理代理头） */
    @Column(name = "ip", length = 64)
    private String ip;

    /** IP 归属地（ip2region） */
    @Column(name = "ip_location", length = 255)
    private String ipLocation;

    /** 客户端渠道，如 WEB_ADMIN / DESKTOP */
    @Column(name = "channel", length = 32)
    private String channel;

    /** 客户端 User-Agent（超长截断） */
    @Column(name = "user_agent", length = 512)
    private String userAgent;

    /** 预留 JSON，禁止放密码/密文/盐/验证码/token */
    @Builder.Default
    @Column(name = "extra", length = BytedeskConsts.COLUMN_EXTRA_LENGTH)
    private String extra = BytedeskConsts.EMPTY_JSON_STRING;
}
