package com.bytedesk.core.member.invitation;

import org.springframework.http.HttpStatus;

import com.bytedesk.core.exception.ApiException;

/**
 * 邀请业务异常：携带稳定的 code 供前端区分（INVALID_TOKEN / EMAIL_MISMATCH / MEMBER_CAPACITY_FULL 等），
 * message 为 i18n key 或可读文案。
 */
public class MemberInvitationException extends ApiException {

    private static final long serialVersionUID = 1L;

    public static final String CODE_INVALID_TOKEN = "INVITATION_INVALID";
    public static final String CODE_EMAIL_MISMATCH = "INVITATION_EMAIL_MISMATCH";
    public static final String CODE_EMAIL_NOT_VERIFIED = "INVITATION_EMAIL_NOT_VERIFIED";
    public static final String CODE_DUPLICATE_OPEN_EMAIL = "INVITATION_DUPLICATE_OPEN_EMAIL";
    public static final String CODE_ADMIN_URL_NOT_CONFIGURED = "ADMIN_URL_NOT_CONFIGURED";
    public static final String CODE_BAD_REQUEST = "INVITATION_BAD_REQUEST";

    public MemberInvitationException(int status, String code, String message) {
        super(status, code, message, false);
    }

    public static MemberInvitationException invalidToken(String message) {
        return new MemberInvitationException(HttpStatus.BAD_REQUEST.value(), CODE_INVALID_TOKEN, message);
    }

    public static MemberInvitationException badRequest(String code, String message) {
        return new MemberInvitationException(HttpStatus.BAD_REQUEST.value(), code, message);
    }

    public static MemberInvitationException forbidden(String code, String message) {
        return new MemberInvitationException(HttpStatus.FORBIDDEN.value(), code, message);
    }

}
