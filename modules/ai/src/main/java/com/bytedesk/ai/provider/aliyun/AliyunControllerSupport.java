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

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import com.bytedesk.core.utils.JsonResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 百炼扩展接口 Controller 共用的响应与错误映射（规划 §3.3 / D8）。
 *
 * <p>HTTP 状态与 {@code JsonResult.code} 保持一致：本地参数 400、未授权 403、未开启 / 未配置 503、
 * 上游 4xx 保留原状态、上游 5xx / 网络错误 502。不把失败包装为 200。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AliyunControllerSupport {

    private final AliyunRestClientSupport support;

    /** 要求功能已开启，否则返回 503 响应。 */
    public ResponseEntity<?> requireEnabled() {
        if (!support.isEnabled()) {
            return error(AliyunProviderException.notConfigured(
                    "Aliyun REST extension is disabled (set " + AliyunRestClientSupport.ENABLED_PROPERTY + "=true)"));
        }
        return null;
    }

    /** 统一异常 → HTTP 响应。 */
    public ResponseEntity<JsonResult<Object>> error(Exception e) {
        if (e instanceof AliyunProviderException ape) {
            int status = ape.httpStatus();
            if (ape.isUpstream()) {
                log.warn("Aliyun upstream error: status={} code={} requestId={} message={}",
                        ape.getStatus(), ape.getCode(), ape.getRequestId(), ape.getMessage());
            } else {
                log.warn("Aliyun request rejected [{}]: {}", ape.getKind(), ape.getMessage());
            }
            return ResponseEntity.status(status).body(JsonResult.error(sanitize(ape.getMessage()), status, null));
        }
        log.error("Unexpected Aliyun REST error", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(JsonResult.error("Internal error", 500, null));
    }

    /** 把 SSE 连接阶段的错误转为响应；无错误返回 null。 */
    public ResponseEntity<JsonResult<Object>> streamError(AliyunSseSupport.StreamHandle handle) {
        Exception upstream = handle.upstreamError();
        if (upstream == null) {
            return null;
        }
        handle.close();
        if (upstream instanceof AliyunSseSupport.UpstreamStatusException status) {
            return error(AliyunHttpErrors.parse(status.status(), status.body()));
        }
        return error(AliyunHttpErrors.fromRestClient(upstream));
    }

    /**
     * 防止上游 message 把 API Key 回显；截断过长内容。
     */
    private static String sanitize(String message) {
        if (message == null) {
            return "Upstream error";
        }
        String cleaned = message.replaceAll("(?i)sk-[A-Za-z0-9]{8,}", "sk-***");
        return cleaned.length() > 1024 ? cleaned.substring(0, 1024) + "..." : cleaned;
    }
}
