/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-06-23 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-06-23 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 */
package com.bytedesk.core.email_push;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 邮件发送结果
 */
@Data
@AllArgsConstructor
public class EmailSendResult {

    private boolean success;

    private String errorMessage;

    /** 发送失败时的脱敏错误类别（AUTH_FAILED / CONNECT_FAILED / RECIPIENT_REJECTED / SEND_FAILED），成功时为 null */
    private String errorCategory;

    public static EmailSendResult success() {
        return new EmailSendResult(true, null, null);
    }

    public static EmailSendResult failure(String errorMessage) {
        return new EmailSendResult(false, errorMessage, resolveErrorCategory(null));
    }

    public static EmailSendResult failure(String errorMessage, Exception cause) {
        return new EmailSendResult(false, errorMessage, resolveErrorCategory(cause));
    }

    /**
     * 仅按异常类名归类，不把 SMTP 主机/账号/响应返回给上层业务（避免泄露给前端）。
     */
    public static String resolveErrorCategory(Exception e) {
        if (e == null) {
            return "SEND_FAILED";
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
        return "SEND_FAILED";
    }
}
