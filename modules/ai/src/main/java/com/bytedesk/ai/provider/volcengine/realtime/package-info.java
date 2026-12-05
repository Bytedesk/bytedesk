/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * 豆包端到端实时语音（Seeduplex 全双工 / Seed-Realtime 音视频通话）Realtime 集成：WebSocket 桥接 + REST 辅助接口。
 *
 * <ul>
 * <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeWebSocketHandler} —— 透明桥接；注入 {@code X-Api-Key}，校验上行事件，推导播放状态；</li>
 * <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeWebSocketConfig} —— {@code spring.ai.volcengine.realtime.enabled=true} 时注册 {@code /ws/volcengine/realtime?kind=}；</li>
 * <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeService} —— 会话配置构造、事件校验、下行解析与状态机、错误码映射（纯逻辑）；</li>
 * <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeController} —— REST：{@code /api/v1/volcengine/realtime/{session,events,validate,status}}；</li>
 * <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeModels} —— 上行 / 下行事件 DTO；</li>
 * <li>{@link com.bytedesk.ai.provider.volcengine.realtime.VolcengineRealtimeProperties} —— 桥接配置（默认关闭，独立语音 Key，可回退方舟 Key）。</li>
 * </ul>
 *
 * <p>鉴权 Key 来自豆包语音控制台（控制台 &gt; API Key 管理），与方舟 {@code spring.ai.volcengine.api-key} 不是同一产品。
 * 桥接默认关闭，需 {@code spring.ai.volcengine.realtime.enabled=true} 且 {@code bytedesk.debug=true}。</p>
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.volcengine.realtime;

import org.jspecify.annotations.NullMarked;
