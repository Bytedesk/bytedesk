/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.realtime;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;

import lombok.RequiredArgsConstructor;

/**
 * WS 握手一次性票据（规划 D10 / §4.4）。
 *
 * <p>票据由已认证的 HTTPS 接口签发，绑定用户 / 组织 / provider / 模型，{@link #consume(String)} 原子消费
 * （一次性、防重放），超过 TTL 拒绝。浏览器原生 WebSocket 不能设置 Authorization 头，票据通过
 * {@code Sec-WebSocket-Protocol} 子协议携带；禁止放进 URL 查询参数（会进访问日志）。</p>
 *
 * <p>内存态实现为单实例语义；多实例部署需改为共享存储（规划 D6）。</p>
 */
@Component
@RequiredArgsConstructor
public class AliyunRealtimeTicketStore {

    private static final int MAX_TICKETS = 10_000;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();

    private final Map<String, RateWindow> ticketRate = new ConcurrentHashMap<>();

    private final Map<String, RateWindow> aoqRate = new ConcurrentHashMap<>();

    private final AliyunRealtimeProperties properties;

    /** 票据所承载的授权上下文。 */
    public record Ticket(String userUid, String orgUid, String providerUid, String model, Instant expiresAt) {
    }

    private record RateWindow(long windowMinute, AtomicInteger count) {
    }

    /** Issue a one-time ticket bound to the caller, provider and model. */
    public String issue(String userUid, String orgUid, String providerUid, String model) {
        if (userUid == null || userUid.isBlank()) {
            throw AliyunProviderException.forbidden("Authentication is required");
        }
        checkRate(ticketRate, userUid, properties.getTicketMaxPerMinutePerUser(), "ticket");
        if (tickets.size() >= MAX_TICKETS) {
            tickets.clear();
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = Instant.now().plus(Duration.ofSeconds(properties.getTicketTtlSeconds()));
        tickets.put(token, new Ticket(userUid, orgUid, providerUid, model, expiresAt));
        return token;
    }

    /**
     * Atomically consume a ticket. Returns null when missing, expired or already used.
     */
    public Ticket consume(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        Ticket ticket = tickets.remove(token);
        if (ticket == null || Instant.now().isAfter(ticket.expiresAt())) {
            return null;
        }
        return ticket;
    }

    /** Rate-limit AOQ credential requests per user. */
    public void checkAoqRate(String userUid) {
        if (userUid == null || userUid.isBlank()) {
            throw AliyunProviderException.forbidden("Authentication is required");
        }
        checkRate(aoqRate, userUid, properties.getAoqMaxPerMinutePerUser(), "aoq");
    }

    private static void checkRate(Map<String, RateWindow> map, String key, int limit, String what) {
        long minute = System.currentTimeMillis() / 60_000;
        RateWindow window = map.compute(key, (k, existing) -> {
            if (existing == null || existing.windowMinute() != minute) {
                return new RateWindow(minute, new AtomicInteger(0));
            }
            return existing;
        });
        if (window.count().incrementAndGet() > limit) {
            throw AliyunProviderException.invalid("Too many " + what + " requests; please retry later");
        }
    }

    /** For diagnostics only; never expose token values. */
    public int size() {
        return tickets.size();
    }
}
