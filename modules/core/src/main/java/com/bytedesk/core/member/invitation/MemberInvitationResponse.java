package com.bytedesk.core.member.invitation;

import java.time.ZonedDateTime;

import com.bytedesk.core.base.BaseResponse;
import com.bytedesk.core.rbac.user.UserResponseContact;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
public class MemberInvitationResponse extends BaseResponse {

    private static final long serialVersionUID = 1L;

    private String email;

    private String nickname;

    private String inviteType;

    private String status;

    private int acceptedCount;

    private ZonedDateTime expiresAt;

    private ZonedDateTime revokedAt;

    private String revokedReason;

    private ZonedDateTime emailLastSentAt;

    private int emailSendAttempts;

    private String lastEmailErrorCode;

    /** 邀请人信息（列表展示） */
    private UserResponseContact inviter;

    /** 创建/轮换时一次性返回的明文 token，列表永不返回 */
    private String token;

    /** 匿名预检：是否有效；无效时 reason 为泛化原因码 */
    private Boolean valid;

    private String orgName;

    private String orgLogo;

    private String reason;

}
