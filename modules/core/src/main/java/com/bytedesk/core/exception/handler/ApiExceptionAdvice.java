/*
 * @Author: bytedesk.com https://github.com/Bytedesk/bytedesk
 * @Date: 2026-12-08
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.exception.handler;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import com.bytedesk.core.exception.ApiException;

import lombok.extern.slf4j.Slf4j;

/**
 * 字符串错误码契约（{@code {"code": "THREAD_NOT_FOUND", "message": "..."}}）的 {@link ApiException} 映射，
 * 供对外演示 / 开放 API 使用；HTTP 状态码原样透出。
 *
 * <p>与 {@link GlobalExceptionHandler#handleApiException(ApiException)} 输出的 {@code JsonResult}
 * （整数码 + {@code data.errorCode}）是两套并列契约：前者供 {@code admin} 前端 {@code response.code !== 200} 约定，
 * 本类供按字符串 {@code code} 分支的客户端（如 agentdemos 的 {@code readAirlineResponse}）。
 * 具体的 Advice 通过标记注解限定作用域，避免 core 依赖业务模块。</p>
 *
 * <p>本类为抽象类且不带 {@code @RestControllerAdvice}，不会被组件扫描注册为全局 Advice。</p>
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
public abstract class ApiExceptionAdvice {

    /** 客户端已断开（SSE 写出已停止），无需也不应再写错误响应体。 */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void disconnected(AsyncRequestNotUsableException exception) {
        log.debug("Async response is no longer usable; no error body will be written");
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> api(ApiException exception) {
        return ResponseEntity.status(exception.status()).contentType(MediaType.APPLICATION_JSON)
                .body(body(exception.code(), exception.getMessage(), exception.retryable()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, Object>> invalid(Exception exception) {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body(body("INVALID_REQUEST", "请求格式或参数不合法", false));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> unexpected(Exception exception) {
        log.error("Request failed ({})", exception.getClass().getSimpleName());
        return ResponseEntity.internalServerError().contentType(MediaType.APPLICATION_JSON)
                .body(body("INTERNAL_ERROR", "服务处理失败，请稍后重试", false));
    }

    /**
     * 响应体模板方法：默认 {@code {code, message}}；需要 {@code retryable} 的模块覆写以追加字段。
     */
    protected Map<String, Object> body(String code, String message, boolean retryable) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", code);
        map.put("message", message);
        return map;
    }
}
