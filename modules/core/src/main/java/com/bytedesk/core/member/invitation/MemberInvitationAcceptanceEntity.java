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
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

/**
 * 邀请接受记录。(invitation_uid, accepted_user_uid) 唯一，使同一用户重复接受幂等，
 * 并支持可重复链接追踪接受者。不存 token 或邮箱快照。
 *
 * Database Table: bytedesk_team_member_invitation_acceptance
 */
@Entity
@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "bytedesk_team_member_invitation_acceptance", uniqueConstraints = {
        @UniqueConstraint(name = "uk_member_invitation_acceptance_user",
                columnNames = { "invitation_uid", "accepted_user_uid" })
})
public class MemberInvitationAcceptanceEntity extends BaseEntity {

    private static final long serialVersionUID = 1L;

    @Column(name = "invitation_uid", length = 64, nullable = false)
    private String invitationUid;

    @Column(name = "accepted_user_uid", length = 64, nullable = false)
    private String acceptedUserUid;

    @Column(name = "accepted_member_uid", length = 64)
    private String acceptedMemberUid;

    @Builder.Default
    @Column(name = "accepted_at", nullable = false)
    private ZonedDateTime acceptedAt = ZonedDateTime.now();

}
