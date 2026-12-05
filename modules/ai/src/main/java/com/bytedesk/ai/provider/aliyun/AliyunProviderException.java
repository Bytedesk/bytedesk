/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun;

import lombok.Getter;

/**
 * 百炼扩展接口（向量 / 重排 / 翻译 / 文件 / 模型管理 / 账单）的统一错误。
 *
 * <p>规划 D8：区分本地参数 / 认证授权 / 配置 / 上游错误；{@code status} 为上游 HTTP 状态
 * （本地错误为 0），{@code code} 与 {@code requestId} 为上游返回的可安全公开字段，Controller 据此映射
 * 到 HTTP 状态与 {@code JsonResult}。</p>
 */
@Getter
public class AliyunProviderException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Kind {
        /** 本地参数校验失败 → 400 */
        INVALID_ARGUMENT,
        /** 未登录 / 无权限 / 跨租户 → 403 */
        FORBIDDEN,
        /** 功能关闭或凭据/配置缺失 → 503 */
        NOT_CONFIGURED,
        /** 上游 4xx → 400（保留上游 code） */
        UPSTREAM_CLIENT,
        /** 上游 5xx / 网络 → 502 */
        UPSTREAM_SERVER
    }

    private final Kind kind;

    private final int status;

    private final String code;

    private final String requestId;

    public AliyunProviderException(Kind kind, String message) {
        this(kind, message, 0, null, null, null);
    }

    public AliyunProviderException(Kind kind, String message, Throwable cause) {
        this(kind, message, 0, null, null, cause);
    }

    public AliyunProviderException(Kind kind, String message, int status, String code, String requestId) {
        this(kind, message, status, code, requestId, null);
    }

    public AliyunProviderException(Kind kind, String message, int status, String code, String requestId, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.status = status;
        this.code = code;
        this.requestId = requestId;
    }

    public static AliyunProviderException invalid(String message) {
        return new AliyunProviderException(Kind.INVALID_ARGUMENT, message);
    }

    public static AliyunProviderException forbidden(String message) {
        return new AliyunProviderException(Kind.FORBIDDEN, message);
    }

    public static AliyunProviderException notConfigured(String message) {
        return new AliyunProviderException(Kind.NOT_CONFIGURED, message);
    }

    public boolean isUpstream() {
        return kind == Kind.UPSTREAM_CLIENT || kind == Kind.UPSTREAM_SERVER;
    }

    /** HTTP 状态码映射：上游 4xx 保留原状态，5xx 统一 502，本地错误按 Kind。 */
    public int httpStatus() {
        return switch (kind) {
            case INVALID_ARGUMENT -> 400;
            case FORBIDDEN -> 403;
            case NOT_CONFIGURED -> 503;
            case UPSTREAM_CLIENT -> status >= 400 && status < 500 ? status : 400;
            case UPSTREAM_SERVER -> 502;
        };
    }
}
