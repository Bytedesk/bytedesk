package com.bytedesk.core.member.invitation;

/**
 * 邀请类型：
 * - LINK：链接邀请，可被多名不同用户使用直到过期/撤销
 * - EMAIL：邮件邀请，限定被邀请邮箱且仅可接受一次
 */
public enum MemberInvitationTypeEnum {

    LINK,

    EMAIL

}
