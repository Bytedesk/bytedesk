/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18
 * @Description: bytedesk.com https://github.com/bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.member.invitation;

import java.time.ZonedDateTime;

import com.bytedesk.core.base.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

/**
 * 成员邀请记录。token 仅以 SHA-256 hash 形式落库，明文只在创建/轮换时返回一次。
 *
 * Database Table: bytedesk_team_member_invitation
 */
@Entity
@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "bytedesk_team_member_invitation")
public class MemberInvitationEntity extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 被邀请邮箱，链接邀请为 null */
    @Column(length = 255)
    private String email;

    /** 可选，邮件称呼用 */
    @Column(length = 128)
    private String nickname;

    @Builder.Default
    @Column(name = "invite_type", length = 32, nullable = false)
    private String inviteType = MemberInvitationTypeEnum.LINK.name();

    /** 32 字节随机 token（无 padding base64url）的 SHA-256 hex */
    @Column(name = "token_hash", length = 64, nullable = false, unique = true)
    private String tokenHash;

    @Builder.Default
    @Column(name = "status", length = 32, nullable = false)
    private String status = MemberInvitationStatusEnum.OPEN.name();

    /** 成功接受次数，与接受记录在同一事务内更新 */
    @Builder.Default
    @Column(name = "accepted_count", nullable = false)
    private int acceptedCount = 0;

    @Column(name = "expires_at")
    private ZonedDateTime expiresAt;

    @Column(name = "revoked_at")
    private ZonedDateTime revokedAt;

    @Column(name = "revoked_reason", length = 255)
    private String revokedReason;

    @Column(name = "email_last_sent_at")
    private ZonedDateTime emailLastSentAt;

    @Builder.Default
    @Column(name = "email_send_attempts", nullable = false)
    private int emailSendAttempts = 0;

    /** 最近一次邮件发送失败的脱敏错误码，不保存原始异常 */
    @Column(name = "last_email_error_code", length = 64)
    private String lastEmailErrorCode;

    public boolean isOpen() {
        return MemberInvitationStatusEnum.OPEN.name().equalsIgnoreCase(status);
    }

    public boolean isEmailType() {
        return MemberInvitationTypeEnum.EMAIL.name().equalsIgnoreCase(inviteType);
    }

    public boolean isLinkType() {
        return MemberInvitationTypeEnum.LINK.name().equalsIgnoreCase(inviteType);
    }

    /** 以服务端时间判断是否过期 */
    public boolean isExpired(ZonedDateTime now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

}
