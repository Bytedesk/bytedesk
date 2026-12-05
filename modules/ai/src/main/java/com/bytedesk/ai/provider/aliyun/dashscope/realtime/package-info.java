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
 * DashScope Realtime（规划 P3）：WebSocket 桥接、WebRTC SDP 转发、AOQ 连接凭证。
 *
 * <ul>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeWebSocketHandler} —— 透明桥接；仅校验授权相关控制事件；双向文本 / 二进制透传；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeWebSocketConfig} —— {@code spring.ai.aliyun.realtime.enabled=true} 时注册 {@code /ws/aliyun/realtime}；</li>
 * <li>{@link com.bytedesk.ai.provider.aliyun.dashscope.realtime.DashscopeRealtimeHttpService} —— 票据签发、SDP 转发、AOQ 凭证（不转发 {@code clientIp}，{@code no-store}）。</li>
 * </ul>
 *
 * <p>入口 {@code POST /api/v1/aliyun/dashscope/realtime/{ws-ticket,sdp,aoq-token}}；WS {@code /ws/aliyun/realtime?kind=&model=}，
 * 握手须携带一次性票据。共享基础类在 {@code provider/aliyun/realtime}。</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.aliyun.dashscope.realtime;

import org.jspecify.annotations.NullMarked;
