/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-04-26 09:31:29
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-12 15:42:43
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.exception.handler;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

import org.eclipse.jetty.websocket.core.exception.WebSocketTimeoutException; // jetty
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.jms.listener.adapter.ListenerExecutionFailedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.util.StringUtils;
import org.springframework.beans.ConversionNotSupportedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.exception.AgentCapacityExceededException;
import com.bytedesk.core.exception.ApiException;
import com.bytedesk.core.exception.BlackIpException;
import com.bytedesk.core.exception.BusinessConflictException;
import com.bytedesk.core.exception.BusinessException;
import com.bytedesk.core.exception.EmailExistsException;
import com.bytedesk.core.exception.EmailNotFoundException;
import com.bytedesk.core.exception.ExistsException;
import com.bytedesk.core.exception.ForbiddenException;
import com.bytedesk.core.exception.IpInWhitelistException;
import com.bytedesk.core.exception.LicenseException;
import com.bytedesk.core.exception.MemberForceLogoutException;
import com.bytedesk.core.exception.MobileExistsException;
import com.bytedesk.core.exception.MobileNotFoundException;
import com.bytedesk.core.exception.NotFoundException;
import com.bytedesk.core.exception.NotLoginException;
import com.bytedesk.core.exception.OrgMaxMembersExceededException;
import com.bytedesk.core.exception.TabooException;
import com.bytedesk.core.exception.UserDisabledException;
import com.bytedesk.core.exception.UsernameExistsException;
import com.bytedesk.core.push.PushCodeVerificationException;
import com.bytedesk.core.upload.UploadSecurityConfig;
import com.bytedesk.core.upload.storage.UploadStorageException;
import com.bytedesk.core.utils.ApplicationContextHolder;
import com.bytedesk.core.utils.JsonResult;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(PushCodeVerificationException.class)
    public ResponseEntity<?> handlePushCodeVerificationException(PushCodeVerificationException e) {
        HttpStatus status = e.isLocked() ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.SERVICE_UNAVAILABLE;
        String message = e.isLocked()
                ? I18Consts.withArgs(I18Consts.I18N_AUTH_ACCOUNT_LOCKED_RETRY_AFTER, "15m")
                : I18Consts.I18N_EXTERNAL_SERVICE_TEMPORARILY_UNAVAILABLE;
        return ResponseEntity.status(status).body(JsonResult.error(message, status.value(), false));
    }

    /**
     * 请求体不可读（常见于 JSON 不合法、被截断、Content-Type 与实际不符、或空 body 但声明了 JSON）
     * 这类问题通常是客户端请求构造/网络中断导致，属于 4xx，不应打印 error 级别堆栈刷屏。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleHttpMessageNotReadableException(HttpMessageNotReadableException ex) {
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                log.warn("HttpMessageNotReadable: method={} uri={} contentType={} contentLength={} msg={}",
                        request.getMethod(),
                        request.getRequestURI(),
                        request.getContentType(),
                        request.getContentLengthLong(),
                        ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : ex.getMessage());
            } else {
                log.warn("HttpMessageNotReadable: {}", ex.getMessage());
            }
        } catch (Exception ignore) {
            log.warn("HttpMessageNotReadable (failed to log request context): {}", ex.getMessage());
        }

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_INVALID_REQUEST_BODY, HttpStatus.BAD_REQUEST.value()));
    }

    @ExceptionHandler(UploadStorageException.class)
    public ResponseEntity<?> handleUploadStorageException(UploadStorageException e) {
        // 上传失败通常属于客户端输入/文件问题（类型/大小/内容校验等），返回可读提示
        return ResponseEntity.ok().body(JsonResult.error(e.getMessage(), e.getCode() == null ? 400 : e.getCode()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e) {
        String message = resolveUploadSizeExceededMessage();
        log.warn("Upload exceeded max size: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(message, HttpStatus.CONTENT_TOO_LARGE.value()));
    }

    /**
     * multipart/内容协商请求与目标参数的消息转换器不匹配（如 multipart 提交到 JSON/字符串接口）。
     * 客户端输入问题：415 + 单行 WARN 摘要，不再落入 Exception 兜底打印全堆栈。
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<?> handleHttpMediaTypeNotSupportedException(HttpMediaTypeNotSupportedException ex) {
        warnClientInputEvent("HttpMediaTypeNotSupported", ex.getContentType(), null,
                "supported=%s", ex.getSupportedMediaTypes());
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_HTTP_MEDIA_TYPE_NOT_SUPPORTED,
                        HttpStatus.UNSUPPORTED_MEDIA_TYPE.value()));
    }

    /**
     * multipart 请求缺少声明 required 的 part（如缺少 file）。
     * MissingServletRequestPartException 直接继承 ServletException，不会被 binding/multipart 基类覆盖，必须显式注册。
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<?> handleMissingServletRequestPartException(MissingServletRequestPartException ex) {
        warnClientInputEvent("MissingServletRequestPart", null, ex.getRequestPartName(), null, (Object[]) null);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_MISSING_REQUEST_PART, HttpStatus.BAD_REQUEST.value()));
    }

    /**
     * 缺少 required 的请求参数。
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<?> handleMissingServletRequestParameterException(
            MissingServletRequestParameterException ex) {
        warnClientInputEvent("MissingServletRequestParameter", null, ex.getParameterName(), null, (Object[]) null);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_MISSING_REQUEST_PARAMETER, HttpStatus.BAD_REQUEST.value()));
    }

    /**
     * 请求参数类型不匹配（输入值无法转换到声明类型）。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<?> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException ex) {
        warnClientInputEvent("MethodArgumentTypeMismatch", null, ex.getName(), null, (Object[]) null);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_TYPE_MISMATCH, HttpStatus.BAD_REQUEST.value()));
    }

    /**
     * 入参校验失败：400 + 字段级摘要，避免落入 RuntimeException 兜底刷 error 堆栈。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<?> handleMethodArgumentNotValidException(MethodArgumentNotValidException ex) {
        String fields = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField())
                .distinct()
                .collect(java.util.stream.Collectors.joining(","));
        warnClientInputEvent("MethodArgumentNotValid", null, StringUtils.hasText(fields) ? fields : null, null,
                (Object[]) null);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_INPUT_INVALID, HttpStatus.BAD_REQUEST.value()));
    }

    /**
     * 服务器端不存在可用的属性转换器/编辑器，属于服务器配置/能力缺失，保持 500 + ERROR 可见，
     * 不能按客户端噪声降级掩盖真实故障（Spring ResponseEntityExceptionHandler 同样映射为 500）。
     */
    @ExceptionHandler(ConversionNotSupportedException.class)
    public ResponseEntity<?> handleConversionNotSupportedException(ConversionNotSupportedException ex) {
        log.error("not handled exception: conversion not supported for request binding: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_INTERNAL_SERVER_ERROR,
                        HttpStatus.INTERNAL_SERVER_ERROR.value()));
    }

    /**
     * 客户端输入类 4xx 的统一摘要：method/无 query 的 URI/ContentType/contentLength/字段名。
     * 不记录完整请求体、Authorization、token、rejectedValue 等敏感内容；消息截断并清理 CR/LF 防日志注入。
     */
    private void warnClientInputEvent(String event, MediaType contentType, String detailField, String detailFormat,
            Object... detailArgs) {
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder
                    .getRequestAttributes();
            HttpServletRequest request = attributes != null ? attributes.getRequest() : null;
            String detail = null;
            if (detailFormat != null && detailArgs != null && detailArgs.length > 0) {
                detail = sanitizeLogValue(String.format(detailFormat, detailArgs));
            }
            if (request != null) {
                log.warn("{}: method={} uri={} contentType={} contentLength={} field={} detail={}",
                        event,
                        request.getMethod(),
                        sanitizeLogValue(stripQueryString(request.getRequestURI())),
                        contentType,
                        request.getContentLengthLong(),
                        sanitizeLogValue(detailField),
                        detail);
            } else {
                log.warn("{}: contentType={} field={} detail={}",
                        event, contentType, sanitizeLogValue(detailField), detail);
            }
        } catch (Exception loggingFailure) {
            log.warn("{} (failed to log request context): {}", event, loggingFailure.getMessage());
        }
    }

    private String stripQueryString(String uri) {
        if (uri == null) {
            return null;
        }
        int queryIndex = uri.indexOf('?');
        return queryIndex >= 0 ? uri.substring(0, queryIndex) : uri;
    }

    private String sanitizeLogValue(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.replaceAll("[\r\n\t]", " ").trim();
        return normalized.length() > 200 ? normalized.substring(0, 200) + "..." : normalized;
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<?> handleMultipartException(MultipartException e) {
        Throwable rootCause = getRootCause(e);
        if (rootCause instanceof MaxUploadSizeExceededException) {
            return handleMaxUploadSizeExceededException((MaxUploadSizeExceededException) rootCause);
        }

        String message = StringUtils.hasText(e.getMessage()) ? e.getMessage() : "文件上传请求无效";
        log.warn("Multipart request failed: {}", message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(message, HttpStatus.BAD_REQUEST.value()));
    }

    @ExceptionHandler(UsernameExistsException.class)
    public ResponseEntity<?> handleUsernameExistsException(UsernameExistsException e) {
        // 用户名重复属于客户端输入冲突：返回 400 + 本地化文案，而非默认 500 英文提示
        log.debug("Username exists: {}", e.getMessage());
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, HttpStatus.BAD_REQUEST.value()));
    }

    @ExceptionHandler(EmailExistsException.class)
    public ResponseEntity<?> handleEmailExistsException(EmailExistsException e) {
        // 邮箱重复属于客户端输入冲突：返回 400 + 本地化文案，而非默认 500 英文提示
        log.debug("Email exists: {}", e.getMessage());
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, HttpStatus.BAD_REQUEST.value()));
    }

    @ExceptionHandler(MobileExistsException.class)
    public ResponseEntity<?> handleMobileExistsException(MobileExistsException e) {
        // 手机号重复属于客户端输入冲突：返回 400 + 本地化文案，而非默认 500 英文提示
        log.debug("Mobile exists: {}", e.getMessage());
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, HttpStatus.BAD_REQUEST.value()));
    }

    @ExceptionHandler(UsernameNotFoundException.class)
    public ResponseEntity<?> handleUsernameNotFoundException(UsernameNotFoundException e) {
        // 登录/鉴权失败：返回 401，前端统一弹出提示并可引导去登录
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_USER_SIGNUP_FIRST, HttpStatus.UNAUTHORIZED.value()));
    }

    @ExceptionHandler(EmailNotFoundException.class)
    public ResponseEntity<?> handleEmailNotFoundException(EmailNotFoundException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_EMAIL_SIGNUP_FIRST, HttpStatus.UNAUTHORIZED.value()));
    }

    @ExceptionHandler(MobileNotFoundException.class)
    public ResponseEntity<?> handleMobileNotFoundException(MobileNotFoundException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_MOBILE_SIGNUP_FIRST, HttpStatus.UNAUTHORIZED.value()));
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<?> handleNotFoundException(NotFoundException e) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_RESOURCE_NOT_FOUND, 404));
    }

    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<?> handleNotLoginException(NotLoginException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_LOGIN_REQUIRED, HttpStatus.UNAUTHORIZED.value()));
    }

    @ExceptionHandler(UserDisabledException.class)
    public ResponseEntity<?> handleUserDisabledException(UserDisabledException e) {
        // 账号被禁用：返回 403（与 token 过期的 401 区分开）
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_USER_DISABLED, HttpStatus.FORBIDDEN.value()));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<?> handleForbiddenException(ForbiddenException e) {
        String message = StringUtils.hasText(e.getMessage()) ? e.getMessage() : I18Consts.I18N_FORBIDDEN_ACCESS;
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
            .body(JsonResult.error(message, HttpStatus.FORBIDDEN.value()));
    }

    @ExceptionHandler(InternalAuthenticationServiceException.class)
    public ResponseEntity<?> handleInternalAuthenticationServiceException(InternalAuthenticationServiceException e) {
        return ResponseEntity.ok().body(JsonResult.error(I18Consts.I18N_USER_BLOCKED));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<?> handleNoResourceFoundException(NoResourceFoundException e) {
        if (e.getMessage().contains("/vip/")) {
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(JsonResult.error(I18Consts.I18N_VIP_REST_API, 405, false));
        }
        //
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(JsonResult.error(e.getMessage(), 404));
    }

    @ExceptionHandler(ExistsException.class)
    public ResponseEntity<?> handleExistsException(ExistsException e) {
        // 资源重复冲突：解析 i18n 文案并返回 409，而非默认 500
        log.debug("Resource exists: {}", e.getMessage());
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, HttpStatus.CONFLICT.value()));
    }

    @ExceptionHandler(OrgMaxMembersExceededException.class)
    public ResponseEntity<?> handleOrgMaxMembersExceededException(OrgMaxMembersExceededException e) {
        log.warn("Organization member limit exceeded: orgUid={}, orgName={}, current={}, max={}",
                e.getOrgUid(),
                e.getOrgName(),
                e.getCurrentDistinctUsers(),
                e.getMaxMembers());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(e.getMessage(), HttpStatus.CONFLICT.value()));
    }

    @ExceptionHandler(MemberForceLogoutException.class)
    public ResponseEntity<?> handleMemberForceLogoutException(MemberForceLogoutException e) {
        // 成员被管理员禁用后尝试登录：返回 403，message 为 i18n key（前端翻译为“账号已被管理员禁用...”）
        log.info("Member force logout login blocked: userUid={}, orgUid={}", e.getUserUid(), e.getOrgUid());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(e.getMessage(), HttpStatus.FORBIDDEN.value()));
    }

    @ExceptionHandler(AgentCapacityExceededException.class)
    public ResponseEntity<?> handleAgentCapacityExceededException(AgentCapacityExceededException e) {
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        log.warn("Agent capacity exceeded: {}", e.getMessage());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, HttpStatus.CONFLICT.value()));
    }

    @ExceptionHandler(BusinessConflictException.class)
    public ResponseEntity<?> handleBusinessConflictException(BusinessConflictException e) {
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        log.warn("Business conflict: {}", e.getMessage());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, HttpStatus.CONFLICT.value()));
    }

    /**
     * {@link ApiException} 携带真实 HTTP 状态码与字符串错误码，需原样透出：
     * HTTP 状态取 {@code status}，{@link JsonResult#code} 为同一整数码，
     * 字符串错误码（如 {@code FLIGHT_NOT_FOUND}、{@code RESET_NOT_CONFIRMED}）放入 {@code data.errorCode}。
     *
     * <p>与 {@link BusinessException} 的 HTTP 200 + 业务码约定不同：本异常表示请求本身失败
     * （4xx/5xx），前端 admin 对 {@code JsonResult.code !== 200} 的判断同样成立。
     * 字符串错误码契约（{@code {code: string}}）的模块应继承 {@link ApiExceptionAdvice} 自行声明作用域。</p>
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<?> handleApiException(ApiException e) {
        if (e.status() >= 500) {
            log.warn("ApiException: status={} code={}", e.status(), e.code());
        } else {
            log.debug("ApiException: status={} code={}", e.status(), e.code());
        }
        return ResponseEntity.status(e.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(e.getMessage(), e.status(), Map.of("errorCode", e.code())));
    }

    /**
     * 业务校验异常（专门拦截）：旧密码错误、参数不合法等可预期业务错误，
     * message 为 i18n key。仅以 WARN 记录摘要，不打印堆栈，返回本地化文案。
     * 注意：HTTP 200 + 业务码放 body，与前端 response.code !== 200 的约定保持一致。
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<?> handleBusinessException(BusinessException e) {
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        log.warn("Business error: {} -> {}", e.getMessage(), resolvedMessage);
        int code = e.getCode() > 0 ? e.getCode() : HttpStatus.BAD_REQUEST.value();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, code));
    }

    @ExceptionHandler(IpInWhitelistException.class)
    public ResponseEntity<?> handleIpInWhitelistException(IpInWhitelistException e) {
        // IP 在白名单中，不能加入黑名单：属于可预期的业务冲突，warn 级别不打印堆栈
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        log.warn("IP {} is in whitelist, cannot be added to blacklist", e.getIp());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, HttpStatus.CONFLICT.value()));
    }

    @ExceptionHandler(LicenseException.class)
    public ResponseEntity<?> handleLicenseException(LicenseException e) {
        // License 签名/密钥相关的错误属于环境配置问题，warn 级别，不打印堆栈
        log.warn("License error: {}", e.getMessage());
        return ResponseEntity.ok().body(JsonResult.error(e.getMessage()));
    }

    /**
     * 黑名单 IP 拦截：属于已知的访问控制业务异常，仅以 WARN 记录摘要，
     * 不打印完整堆栈，避免每次拦截都刷屏 error 日志。
     */
    @ExceptionHandler(BlackIpException.class)
    public ResponseEntity<?> handleBlackIpException(BlackIpException e) {
        log.warn("Black IP blocked: {}", e.getMessage());
        String resolvedMessage = resolveRuntimeMessage(e.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolvedMessage, HttpStatus.FORBIDDEN.value()));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<?> handleRuntimeException(RuntimeException e) {
        if (isClientDisconnectException(e)) {
            log.debug("Client disconnected before runtime error response could be written: {}", e.getMessage());
            return ResponseEntity.noContent().build();
        }

        String rawMessage = e.getMessage();
        String resolvedMessage = resolveRuntimeMessage(rawMessage);

        // i18n key 类业务异常（如 throw new RuntimeException(I18Consts.I18N_USER_OLD_PASSWORD_WRONG)）：
        // 属于可预期业务错误，专门拦截，仅 WARN 摘要不打印堆栈，返回翻译后的文案
        // HTTP 200 + 业务码放 body，与前端 response.code !== 200 的约定保持一致
        if (rawMessage != null && rawMessage.startsWith(I18Consts.I18N_PREFIX)) {
            log.warn("Business i18n error: {} -> {}", rawMessage, resolvedMessage);
            Integer businessStatus = resolveBusinessStatusCode(rawMessage);
            int code = businessStatus != null ? businessStatus : HttpStatus.BAD_REQUEST.value();
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JsonResult.error(resolvedMessage, code));
        }

        // 统一 not found：避免刷 error 堆栈，返回明确 404 code
        if (rawMessage != null && rawMessage.startsWith("Entity not found for UID:")) {
            log.debug("Not found: {}", rawMessage);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JsonResult.error(I18Consts.I18N_RESOURCE_NOT_FOUND, 404));
        }

        // WeChat access token 刷新失败（如 IP 不在白名单），属于已知外部服务问题
        // 类在 channels/wechat 模块，此处通过类名匹配避免跨模块依赖
        if ("com.bytedesk.wechat.app.exception.WeChatAccessTokenRefreshException"
                .equals(e.getClass().getName())) {
            log.warn("WeChat access token refresh failed: {}", rawMessage);
            return ResponseEntity.ok().body(JsonResult.error(rawMessage));
        }

        // WeChat API 调用返回的业务错误（errcode 非 0），已在源头以 WARN 记录
        // 类在 channels/wechat 模块，此处通过类名匹配避免跨模块依赖
        if ("com.bytedesk.wechat.mp.exception.WeChatApiException"
                .equals(e.getClass().getName())) {
            log.debug("WeChat API error caught by GlobalExceptionHandler fallback: {}", rawMessage);
            return ResponseEntity.ok().body(JsonResult.error(rawMessage));
        }

        // 重复创建类业务冲突，返回更明确的错误码和可读文案
        if (I18Consts.I18N_AGENT_EXISTS.equals(rawMessage)) {
            log.warn("Business conflict: {}", rawMessage);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JsonResult.error(resolvedMessage, HttpStatus.CONFLICT.value()));
        }

        // 无可用测试分机号，属于已知业务异常
        // 类在 enterprise/call 模块，此处通过类名匹配避免跨模块依赖
        if ("com.bytedesk.enterprise.call.extension.exception.NoAvailableExtensionException"
                .equals(e.getClass().getName())) {
            log.warn("No available extension: {}", rawMessage);
            return ResponseEntity.ok().body(JsonResult.error(resolvedMessage));
        }

        // 对于已知的业务异常类型，使用debug级别而不是error级别
        if (e instanceof org.springframework.security.access.AccessDeniedException) {
            log.debug("Access denied: {}", rawMessage);
        } else if (rawMessage != null && rawMessage.contains("already exists")) {
            log.debug("Duplicate entry exception: {}", rawMessage);
        } else {
            // 其他未显式处理的运行时异常
            log.error("not handled exception", e);
        }
        return ResponseEntity.ok().body(JsonResult.error(resolvedMessage));
    }

    private String resolveRuntimeMessage(String message) {
        String normalizedMessage = normalizeBusinessMessageKey(message);
        if (normalizedMessage == null || normalizedMessage.isBlank()) {
            return I18Consts.I18N_INTERNAL_SERVER_ERROR;
        }

        if (normalizedMessage.startsWith(I18Consts.I18N_PREFIX)) {
            String translated = tryTranslateI18nKey(normalizedMessage);
            if (!normalizedMessage.equals(translated)) {
                return translated;
            }
        }

        return normalizedMessage;
    }

    private String resolveUploadSizeExceededMessage() {
        try {
            UploadSecurityConfig uploadSecurityConfig = ApplicationContextHolder.getBean(UploadSecurityConfig.class);
            if (uploadSecurityConfig != null) {
                return "文件过大，最大支持" + uploadSecurityConfig.getMaxFileSizeDescription();
            }
        } catch (Exception ex) {
            log.debug("Resolve upload max size config failed: {}", ex.getMessage());
        }
        return "文件过大，请压缩后重试";
    }

    private Throwable getRootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    private String normalizeBusinessMessageKey(String message) {
        if (message == null || message.isBlank()) {
            return message;
        }
        if (message.startsWith(I18Consts.I18N_PREFIX)) {
            return message;
        }
        if (message.contains("orgUid should not be null")) {
            return I18Consts.I18N_ORG_UID_REQUIRED;
        }
        if (message.contains("No permission to access data of other organizations")) {
            return I18Consts.I18N_ORGANIZATION_ACCESS_DENIED;
        }
        return message;
    }

    private Integer resolveBusinessStatusCode(String message) {
        String normalizedMessage = normalizeBusinessMessageKey(message);
        if (I18Consts.I18N_ORGANIZATION_ACCESS_DENIED.equals(normalizedMessage)) {
            return HttpStatus.FORBIDDEN.value();
        }
        if (I18Consts.I18N_ORG_UID_REQUIRED.equals(normalizedMessage)) {
            return HttpStatus.BAD_REQUEST.value();
        }
        if (normalizedMessage != null) {
            // 剥离 i18n.withArgs 追加的参数后缀后判定 key 归属
            int separatorIndex = normalizedMessage.indexOf(I18Consts.I18N_ARG_SEPARATOR);
            String key = separatorIndex >= 0 ? normalizedMessage.substring(0, separatorIndex) : normalizedMessage;
            if (key.startsWith("i18n.disk.") && key.endsWith(".forbidden")) {
                return HttpStatus.FORBIDDEN.value();
            }
        }
        return null;
    }

    private String tryTranslateI18nKey(String key) {
        try {
            if (!ApplicationContextHolder.isInitialized()) {
                return key;
            }
            String messageKey = key;
            Object[] args = null;
            int separatorIndex = key.indexOf(I18Consts.I18N_ARG_SEPARATOR);
            if (separatorIndex >= 0) {
                messageKey = key.substring(0, separatorIndex);
                String rawArgs = key.substring(separatorIndex + I18Consts.I18N_ARG_SEPARATOR.length());
                args = rawArgs.isEmpty() ? new Object[0] : rawArgs.split("\\|", -1);
            }
            // 注意：容器中可能存在多个 MessageSource 实现（messageSource bean + ApplicationContext 自身），
            // 按类型 getBean(MessageSource.class) 会抛 NoUniqueBeanDefinitionException，
            // 必须按名获取；失败时回退到 ApplicationContext 自身（其 getMessage 委托容器内 messageSource）
            MessageSource messageSource;
            try {
                messageSource = ApplicationContextHolder.getApplicationContext()
                        .getBean("messageSource", MessageSource.class);
            } catch (Exception nameLookupEx) {
                messageSource = ApplicationContextHolder.getApplicationContext();
            }
            return messageSource.getMessage(messageKey, args, key, LocaleContextHolder.getLocale());
        } catch (Exception ex) {
            log.debug("Failed to translate i18n key: {}", key);
            return key;
        }
    }

    /**
     * 乐观锁冲突：返回 409，提示客户端重试或刷新
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<?> handleOptimisticLock(ObjectOptimisticLockingFailureException e) {
        log.warn("Optimistic locking failure: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_RESOURCE_CONCURRENTLY_MODIFIED, 409));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> handleIllegalArgumentException(IllegalArgumentException e) {
        // 特别处理敏感词异常
        if (e.getMessage() != null && e.getMessage().contains("敏感词")) {
            log.warn("敏感词异常: {}", e.getMessage());
            return ResponseEntity.ok().body(JsonResult.error(I18Consts.I18N_SENSITIVE_CONTENT));
        }
        String normalizedMessage = normalizeBusinessMessageKey(e.getMessage());
        String resolvedMessage = resolveRuntimeMessage(normalizedMessage);
        Integer statusCode = resolveBusinessStatusCode(normalizedMessage);
        if (statusCode != null) {
            log.warn("IllegalArgumentException: {}", normalizedMessage);
            return ResponseEntity.status(statusCode)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JsonResult.error(resolvedMessage, statusCode));
        }
        return ResponseEntity.ok().body(JsonResult.error(resolvedMessage));
    }

    /**
     * 数据库约束违反：字段超长、唯一键冲突等，返回可读提示而不是原始 SQL 堆栈。
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<?> handleDataIntegrityViolationException(DataIntegrityViolationException e) {
        Throwable root = e.getMostSpecificCause();
        String rootMsg = root != null ? root.getMessage() : e.getMessage();
        log.warn("DataIntegrityViolation: {}", rootMsg);
        // 注意：以下 message 均为 i18n key，若直接返回前端会显示原始 key（如 i18n.input.too.long），
        // 统一经 resolveRuntimeMessage 按请求语言（Accept-Language）解析后返回
        if (rootMsg != null) {
            // 字段超长：Data truncation: Data too long for column 'xxx'
            if (rootMsg.contains("Data too long for column")) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolveRuntimeMessage(I18Consts.I18N_INPUT_TOO_LONG), HttpStatus.BAD_REQUEST.value()));
            }
            // 唯一键冲突：Duplicate entry 'xxx' for key 'yyy'
            if (rootMsg.contains("Duplicate entry")) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolveRuntimeMessage(I18Consts.I18N_DATA_ALREADY_EXISTS), HttpStatus.CONFLICT.value()));
            }
            // 外键约束：Cannot add or update a child row / Cannot delete or update a parent row
            if (rootMsg.contains("foreign key constraint") || rootMsg.contains("a foreign key constraint")) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(resolveRuntimeMessage(I18Consts.I18N_DATA_RELATION_CONSTRAINT_VIOLATED), HttpStatus.BAD_REQUEST.value()));
            }
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
            .body(JsonResult.error(resolveRuntimeMessage(I18Consts.I18N_DATA_SAVE_FAILED), HttpStatus.BAD_REQUEST.value()));
    }

    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<?> handleInvalidDataAccessApiUsageException(InvalidDataAccessApiUsageException e) {
        Throwable cause = e.getCause();
        // 如果底层是 IllegalArgumentException，则委托给专门的 handler 处理
        // 典型场景：BaseSpecification.getBasicPredicates 中的组织访问校验抛出的 IllegalArgumentException
        // 被 Spring Data JPA 包装为 InvalidDataAccessApiUsageException
        if (cause instanceof IllegalArgumentException) {
            return handleIllegalArgumentException((IllegalArgumentException) cause);
        }
        String rawMessage = cause != null ? cause.getMessage() : e.getMessage();
        String normalizedMessage = normalizeBusinessMessageKey(rawMessage);
        String resolvedMessage = resolveRuntimeMessage(normalizedMessage);
        Integer statusCode = resolveBusinessStatusCode(normalizedMessage);

        if (statusCode != null) {
            log.warn("InvalidDataAccessApiUsageException: {}", normalizedMessage);
            return ResponseEntity.status(statusCode)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JsonResult.error(resolvedMessage, statusCode));
        }
        if (normalizedMessage != null && normalizedMessage.startsWith(I18Consts.I18N_PREFIX)) {
            log.warn("InvalidDataAccessApiUsageException: {}", normalizedMessage);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JsonResult.error(resolvedMessage, HttpStatus.BAD_REQUEST.value()));
        }
        log.error("InvalidDataAccessApiUsageException", e);
        return ResponseEntity.badRequest().body(JsonResult.error(resolvedMessage));
    }

    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<?> handleResourceAccessException(ResourceAccessException e) {
        // 典型场景：第三方 OAuth/HTTP 接口瞬时网络抖动，按 503 返回并降级日志级别
        log.warn("Upstream resource access failed: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_EXTERNAL_SERVICE_TEMPORARILY_UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE.value()));
    }

    /**
     * 不支持/未实现的操作：返回 501，避免落入 RuntimeException 兜底刷 error 堆栈。
     */
    @ExceptionHandler(UnsupportedOperationException.class)
    public ResponseEntity<?> handleUnsupportedOperationException(UnsupportedOperationException e) {
        String message = e.getMessage();
        if (message == null || message.isBlank()) {
            message = I18Consts.I18N_OPERATION_NOT_SUPPORTED;
        }
        log.warn("UnsupportedOperationException: {}", message);
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(message, HttpStatus.NOT_IMPLEMENTED.value()));
    }

    // 添加对ListenerExecutionFailedException的处理
    @ExceptionHandler(ListenerExecutionFailedException.class)
    public ResponseEntity<?> handleListenerExecutionFailedException(ListenerExecutionFailedException e) {
        log.error("JMS监听器执行失败: {}", e.getMessage());
        // 检查是否是敏感词导致的异常
        if (e.getCause() instanceof IllegalArgumentException &&
                e.getCause().getMessage() != null &&
                e.getCause().getMessage().contains("敏感词")) {
            return ResponseEntity.ok().body(JsonResult.error(I18Consts.I18N_SENSITIVE_CONTENT));
        }
        return ResponseEntity.ok().body(JsonResult.error(I18Consts.I18N_MESSAGE_PROCESSING_FAILED));
    }

    // 添加自定义TabooException处理
    // 添加自定义TabooException处理
    @ExceptionHandler(TabooException.class)
    public ResponseEntity<?> handleTabooException(TabooException e) {
        log.warn("敏感词异常: {}", e.getMessage());

        // 获取当前请求
        // HttpServletRequest request = ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes())
        //         .getRequest();
        // String acceptHeader = request.getHeader("Accept");

        // 检查是否是SSE请求，针对SSE请求返回text/event-stream类型
        // if (acceptHeader != null && acceptHeader.contains(MediaType.TEXT_EVENT_STREAM_VALUE)) {
        //     // 对于SSE请求，使用text/event-stream媒体类型
        //     String sseErrorData = "data: {\"error\":true,\"message\":\"" + I18Consts.I18N_SENSITIVE_CONTENT + "\"}\n\n";
        //     return ResponseEntity
        //             .status(HttpStatus.OK)
        //             .contentType(MediaType.TEXT_EVENT_STREAM)
        //             .body(sseErrorData);
        // }

        // 对于普通请求，使用JSON响应
        return ResponseEntity.ok().body(JsonResult.error(I18Consts.I18N_SENSITIVE_CONTENT));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<?> handleBadCredentialsException(BadCredentialsException e) {
        return ResponseEntity.ok().body(JsonResult.error(I18Consts.I18N_USERNAME_OR_PASSWORD_INCORRECT));
    }

    @ExceptionHandler(value = NullPointerException.class)
    public ResponseEntity<?> handleNullPointerException(NullPointerException ex) {
        log.error("not handled exception 2:", ex);
        return ResponseEntity.badRequest().body(JsonResult.error(I18Consts.I18N_NULL_POINTER_EXCEPTION));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> handleResponseStatusException(ResponseStatusException ex) {
        return ResponseEntity.badRequest().body(JsonResult.error(I18Consts.I18N_RESPONSE_STATUS_EXCEPTION));
    }

    @ExceptionHandler(WebSocketTimeoutException.class)
    public ResponseEntity<?> handleWebSocketTimeoutException(WebSocketTimeoutException ex) {
        return ResponseEntity.badRequest().body(JsonResult.error(I18Consts.I18N_WEBSOCKET_TIMEOUT_EXCEPTION));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<?> handleHttpRequestMethodNotSupportedException(
            HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.badRequest().body(JsonResult.error(I18Consts.I18N_HTTP_METHOD_NOT_SUPPORTED, 400));
    }

    @ExceptionHandler(value = AuthorizationDeniedException.class)
    public ResponseEntity<?> handleAuthorizationDeniedException(AuthorizationDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(JsonResult.error(I18Consts.I18N_AUTHORIZATION_DENIED, 403));
    }

    @ExceptionHandler(value = RequestRejectedException.class)
    public ResponseEntity<?> handleRequestRejectedException(RequestRejectedException ex) {
        return ResponseEntity.badRequest().body(JsonResult.error(I18Consts.I18N_REQUEST_REJECTED));
    }

    @ExceptionHandler(value = EntityNotFoundException.class)
    public ResponseEntity<?> handleMEntityNotFoundException(EntityNotFoundException ex) {
        return ResponseEntity.badRequest().body(JsonResult.error(I18Consts.I18N_ENTITY_NOT_FOUND, 400));
    }

    @ExceptionHandler(HttpMessageNotWritableException.class)
    public ResponseEntity<?> handleHttpMessageNotWritableException(HttpMessageNotWritableException ex) {
        if (isClientDisconnectException(ex)) {
            log.debug("Client disconnected while writing response: {}", ex.getMessage());
            return ResponseEntity.noContent().build();
        }

        log.error("HttpMessageNotWritableException while writing response", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonResult.error(I18Consts.I18N_INTERNAL_SERVER_ERROR, HttpStatus.INTERNAL_SERVER_ERROR.value()));
    }

    // 添加对异步请求不可用异常的处理
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public ResponseEntity<?> handleAsyncRequestNotUsableException(AsyncRequestNotUsableException ex) {
        if (isClientDisconnectException(ex)) {
            log.debug("Async request is no longer usable because the client disconnected: {}", ex.getMessage());
            return ResponseEntity.noContent().build();
        }

        log.warn("AsyncRequestNotUsableException: SSE connection is no longer usable - {}", ex.getMessage());
        
        // 获取当前请求上下文
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                String acceptHeader = request.getHeader("Accept");
                
                // 检查是否是SSE请求
                if (acceptHeader != null && acceptHeader.contains(MediaType.TEXT_EVENT_STREAM_VALUE)) {
                    // 对于SSE请求，返回空响应或者适当的错误信息
                    log.debug("SSE connection closed by client, not sending response");
                    return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
                }
            }
        } catch (Exception e) {
            log.debug("Unable to get request context: {}", e.getMessage());
        }
        
        // 对于其他情况，返回正常的错误响应
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(JsonResult.error(I18Consts.I18N_CONNECTION_NO_LONGER_AVAILABLE));
    }

    @ExceptionHandler(Exception.class)
    // @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ResponseEntity<?> handleException(Exception e) {
        if (isClientDisconnectException(e)) {
            log.debug("Client disconnected before error response could be written: {}", e.getMessage());
            return ResponseEntity.noContent().build();
        }

        // if (bytedeskProperties.getDebug()) {
        log.error("not handled exception 3:", e);
        // }
        return ResponseEntity.badRequest().body(JsonResult.error(I18Consts.I18N_INTERNAL_SERVER_ERROR));
    }

    private boolean isClientDisconnectException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof AsyncRequestNotUsableException) {
                return true;
            }

            String className = current.getClass().getName();
            if (className.contains("DisconnectedClient") || className.endsWith("EofException")) {
                return true;
            }

            if (current instanceof IOException) {
                String message = current.getMessage();
                if (message == null) {
                    return true;
                }

                String normalized = message.toLowerCase(Locale.ROOT);
                if (normalized.contains("broken pipe")
                        || normalized.contains("connection reset")
                        || normalized.contains("forcibly closed")
                        || normalized.contains("response not usable after response errors")) {
                    return true;
                }
            }

            current = current.getCause();
        }
        return false;
    }
}
