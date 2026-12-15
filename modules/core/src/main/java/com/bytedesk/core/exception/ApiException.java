/*
 * @Author: bytedesk.com https://github.com/Bytedesk/bytedesk
 * @Date: 2026-12-07
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.exception;

import org.springframework.http.HttpStatus;

import com.bytedesk.core.exception.handler.GlobalExceptionHandler;

/**
 * 携带 HTTP 状态码、字符串错误码与可重试标记的接口异常，供 {@code @RestControllerAdvice} 按原样映射为错误响应。
 *
 * <p>与 {@link BusinessException} 的区别：{@code BusinessException} 的 message 约定为 i18n key，
 * 由 {@link GlobalExceptionHandler} 解析为本地化文案并统一返回 HTTP 200 + 业务码；本类的 message 即为最终展示文案，
 * 状态码与错误码需原样透出（如 404 {@code THREAD_NOT_FOUND}、503 {@code CHAT_MODEL_UNAVAILABLE}）。
 * 本类<b>不应</b>继承 {@code BusinessException}，否则会被全局 handler 兜底而丢失 HTTP 状态码。</p>
 *
 * <p>两套并列的响应契约，均在 core 的 {@code exception.handler} 包内实现，业务模块无需再各自编写 handler：</p>
 * <ul>
 *   <li>默认（全局生效）：{@link GlobalExceptionHandler#handleApiException(ApiException)} 输出 {@code JsonResult}
 *       —— HTTP 状态取 {@code status}，整数码 {@code code} 同值，字符串错误码放入 {@code data.errorCode}；
 *       与 admin 前端 {@code response.code !== 200} 约定一致（航班/座位/demo 等 CRUD 接口使用）。</li>
 *   <li>字符串错误码契约：{@code {code: string, message[, retryable]}}，由 {@link com.bytedesk.core.exception.handler.ApiExceptionAdvice}
 *       提供，需要该格式的控制器使用相应的 Advice 标记注解声明响应契约。</li>
 * </ul>
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final String code;
    private final boolean retryable;

    public ApiException(int status, String code, String message) {
        this(status, code, message, false);
    }

    public ApiException(int status, String code, String message, boolean retryable) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryable = retryable;
    }

    public static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST.value(), code, message, false);
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND.value(), "NOT_FOUND", message, false);
    }

    public static ApiException unavailable(String message) {
        return unavailable("CHAT_MODEL_UNAVAILABLE", message);
    }

    public static ApiException unavailable(String code, String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE.value(), code, message, true);
    }

    public static ApiException status(int httpStatus, String code, String message, boolean retryable) {
        return new ApiException(httpStatus, code, message, retryable);
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public boolean retryable() {
        return retryable;
    }

    public HttpStatus httpStatus() {
        HttpStatus resolved = HttpStatus.resolve(status);
        return resolved != null ? resolved : HttpStatus.INTERNAL_SERVER_ERROR;
    }
}
