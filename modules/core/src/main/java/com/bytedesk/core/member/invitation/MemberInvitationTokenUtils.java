package com.bytedesk.core.member.invitation;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.util.StringUtils;

/**
 * 邀请 token：32 字节 CSPRNG，无 padding base64url（URL/fragment 安全）；数据库只存 SHA-256 hex。
 */
public final class MemberInvitationTokenUtils {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;
    /** base64url(32 bytes) 无 padding = 43 字符；仅允许该字符集，避免把任意输入送入 hash/查询 */
    private static final String TOKEN_PATTERN = "^[A-Za-z0-9_-]{20,128}$";

    private MemberInvitationTokenUtils() {
    }

    public static String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** 校验格式后再做 hash：格式非法直接返回 null，避免无意义查询 */
    public static boolean isWellFormed(String token) {
        return StringUtils.hasText(token) && token.matches(TOKEN_PATTERN);
    }

    public static String sha256Hex(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /** 邮箱脱敏：a***@domain.com；local part ≤1 时用 *** */
    public static String maskEmail(String email) {
        if (!StringUtils.hasText(email) || !email.contains("@")) {
            return "***";
        }
        int at = email.indexOf('@');
        String local = email.substring(0, at);
        String domain = email.substring(at);
        String kept = local.length() <= 1 ? "" : local.substring(0, 1);
        return kept + "***" + domain;
    }

}
