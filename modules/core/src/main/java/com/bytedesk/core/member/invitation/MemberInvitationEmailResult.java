package com.bytedesk.core.member.invitation;

import java.time.ZonedDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 批量邮件邀请中单个邮箱的处理结果。reasonCode 为脱敏错误码，不包含原始异常。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberInvitationEmailResult {

    /** SENT：已创建并发送成功；CREATED：已创建但邮件发送失败；FAILED：未创建 */
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_CREATED = "CREATED";
    public static final String STATUS_FAILED = "FAILED";

    public static final String REASON_ALREADY_MEMBER = "ALREADY_MEMBER";
    public static final String REASON_INVALID_EMAIL = "INVALID_EMAIL";
    public static final String REASON_DUPLICATE = "DUPLICATE";
    public static final String REASON_ADMIN_URL_NOT_CONFIGURED = "ADMIN_URL_NOT_CONFIGURED";
    public static final String REASON_EMAIL_PROVIDER_NOT_CONFIGURED = "EMAIL_PROVIDER_NOT_CONFIGURED";
    public static final String REASON_EMAIL_SEND_FAILED = "EMAIL_SEND_FAILED";

    private String email;

    private String status;

    private String reasonCode;

    /** 邀请记录 uid（创建成功时返回，便于重发） */
    private String invitationUid;

    private ZonedDateTime expiresAt;

    /**
     * 邮件异常 → 脱敏错误码。仅按异常类名归类，不把 SMTP 主机/账号/响应返回客户端。
     */
    public static String resolveEmailErrorCode(Exception e) {
        if (e == null) {
            return REASON_EMAIL_SEND_FAILED;
        }
        String name = e.getClass().getSimpleName();
        if (name.contains("Authentication")) {
            return "AUTH_FAILED";
        }
        if (name.contains("Connect") || name.contains("Timeout") || name.contains("Socket")) {
            return "CONNECT_FAILED";
        }
        if (name.contains("SendFailed") || name.contains("SMTPSendFailed")) {
            return "RECIPIENT_REJECTED";
        }
        return REASON_EMAIL_SEND_FAILED;
    }

}
