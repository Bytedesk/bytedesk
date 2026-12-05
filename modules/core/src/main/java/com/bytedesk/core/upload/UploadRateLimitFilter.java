/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-04
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.upload;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import com.bytedesk.core.ip.IpUtils;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/**
 * 匿名上传限流：仅作用于访客上传路径，按 IP 与全局滑动窗口计数。
 * 使用 Caffeine 做 LRU 淘汰，限制跟踪的 IP 数量。
 */
@Slf4j
public class UploadRateLimitFilter extends OncePerRequestFilter {

    /** 仅拦截写操作（POST），其余方法直接放行 */
    private static final String VISITOR_UPLOAD_PREFIX = "/visitor/api/v1/upload/";

    private final UploadRateLimitConfig config;

    private final ObjectMapper objectMapper;

    private final Cache<String, AtomicLong> perIpWindow;

    public UploadRateLimitFilter(UploadRateLimitConfig config, ObjectMapper objectMapper) {
        this.config = config;
        this.objectMapper = objectMapper;
        this.perIpWindow = Caffeine.newBuilder()
            .maximumSize(Math.max(1, config.getMaxTrackedIps()))
            .expireAfterWrite(java.time.Duration.ofMinutes(1))
            .build();
    }

    private final AtomicLong globalWindow = new AtomicLong(0);
    private volatile long globalWindowStart = System.currentTimeMillis();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!config.isEnabled()) {
            return true;
        }
        String path = request.getRequestURI();
        return path == null || !path.startsWith(VISITOR_UPLOAD_PREFIX) || !"POST".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String ip = IpUtils.getClientIp(request);
        if (isLimited(ip)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(JsonResult.error("上传过于频繁，请稍后再试")));
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isLimited(String ip) {
        if (config.getGlobalPerMinute() > 0) {
            long now = System.currentTimeMillis();
            if (now - globalWindowStart >= 60_000) {
                synchronized (globalWindow) {
                    if (now - globalWindowStart >= 60_000) {
                        globalWindow.set(0);
                        globalWindowStart = now;
                    }
                }
            }
            if (globalWindow.incrementAndGet() > config.getGlobalPerMinute()) {
                return true;
            }
        }
        AtomicLong counter = perIpWindow.get(ip, k -> new AtomicLong(0));
        return counter != null && counter.incrementAndGet() > config.getPerIpPerMinute();
    }
}
