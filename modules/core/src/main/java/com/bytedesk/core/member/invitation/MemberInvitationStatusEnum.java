package com.bytedesk.core.member.invitation;

/**
 * 邀请状态：
 * - OPEN：有效，可接受（LINK 被接受后仍为 OPEN）
 * - ACCEPTED：EMAIL 邀请已被接受
 * - REVOKED：管理员撤销
 * - EXPIRED：已过期（定时任务批量刷新；接受时仍按 expiresAt 强制校验）
 */
public enum MemberInvitationStatusEnum {

    OPEN,

    ACCEPTED,

    REVOKED,

    EXPIRED

}
