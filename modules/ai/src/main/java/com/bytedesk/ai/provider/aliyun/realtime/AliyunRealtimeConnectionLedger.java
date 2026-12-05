/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 22:05:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.realtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 实时连接账本（规划 §4.4 / R1）：并发上限、空闲 / 绝对时长、停机清理。
 *
 * <p>内存态、单实例语义（规划 D6）。日志只记 sid / uid / 模型，不记帧内容。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AliyunRealtimeConnectionLedger {

    private final AliyunRealtimeProperties properties;

    /** Live connection record. */
    public record Entry(String sessionId, String userUid, String orgUid, String model, long establishedAt, long lastActivityAt) {
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    private final Map<String, AtomicInteger> perUser = new ConcurrentHashMap<>();

    /**
     * Try to reserve a slot for a new connection. Returns null when a limit is reached; otherwise the entry.
     */
    public Entry tryAcquire(String sessionId, String userUid, String orgUid, String model) {
        Entry entry = new Entry(sessionId, userUid, orgUid, model, System.currentTimeMillis(), System.currentTimeMillis());
        synchronized (this) {
            if (entries.size() >= properties.getMaxConcurrentTotal()) {
                return null;
            }
            AtomicInteger count = perUser.computeIfAbsent(userUid, k -> new AtomicInteger());
            if (count.get() >= properties.getMaxConcurrentPerUser()) {
                return null;
            }
            count.incrementAndGet();
            entries.put(sessionId, entry);
        }
        return entry;
    }

    /** Release a connection slot. */
    public void release(String sessionId) {
        Entry removed = entries.remove(sessionId);
        if (removed != null) {
            AtomicInteger count = perUser.get(removed.userUid());
            if (count != null && count.decrementAndGet() <= 0) {
                perUser.remove(removed.userUid(), count);
            }
        }
    }

    /** Mark activity (resets the idle timer). */
    public void touch(String sessionId) {
        Entry entry = entries.get(sessionId);
        if (entry != null) {
            entries.replace(sessionId, entry,
                    new Entry(entry.sessionId(), entry.userUid(), entry.orgUid(), entry.model(), entry.establishedAt(),
                            System.currentTimeMillis()));
        }
    }

    /** Whether the connection has exceeded its idle or absolute lifetime. */
    public boolean isExpired(String sessionId) {
        Entry entry = entries.get(sessionId);
        if (entry == null) {
            return true;
        }
        long now = System.currentTimeMillis();
        long idleLimit = properties.getIdleTimeoutSeconds() * 1000;
        long absoluteLimit = properties.getMaxSessionDurationSeconds() * 1000;
        boolean idleExceeded = idleLimit > 0 && now - entry.lastActivityAt() > idleLimit;
        boolean absoluteExceeded = absoluteLimit > 0 && now - entry.establishedAt() > absoluteLimit;
        return idleExceeded || absoluteExceeded;
    }

    public int size() {
        return entries.size();
    }

    /** All live session ids (for shutdown cleanup). */
    public java.util.Set<String> sessionIds() {
        return java.util.Set.copyOf(entries.keySet());
    }
}
