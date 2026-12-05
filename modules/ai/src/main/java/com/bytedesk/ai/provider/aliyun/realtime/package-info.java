/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 09:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * 阿里云百炼 Realtime 的<b>共享基础设施</b>（被 {@code dashscope/realtime} 使用）：
 *
 * <ul>
 * <li>{@link com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeProperties} —— {@code spring.ai.aliyun.realtime.*} 配置，默认全关；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeUrlSupport} —— workspace / 共享域名 → 可信上游 URL；自定义 host 拒绝；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeTicketStore} —— WS 握手一次性票据：签发 / 原子消费 / TTL / 速率；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeHandshakeInterceptor} —— 票据认证 + Origin 精确白名单 + 模型白名单；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeControlEventGuard} —— 校验会改变模型的控制事件（{@code run-task} / {@code session.update}）；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.realtime.AliyunRealtimeConnectionLedger} —— 每用户 / 实例并发账本、空闲与绝对时长。</li>
 * </ul>
 *
 * <p>票据与账本均为内存态（单实例语义）。规划文档：
 * {@code docs/plans/2026-12-02-aliyun-bailian-intent-audio-video-plan.md}</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.realtime;

import org.jspecify.annotations.NullMarked;
