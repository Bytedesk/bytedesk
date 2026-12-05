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
package com.bytedesk.ai.provider.volcengine.realtime;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * 豆包端到端实时语音（Seeduplex / Seed-Realtime）WebSocket 桥接配置。
 *
 * <p>浏览器无法给 WebSocket 握手加 {@code X-Api-Key} 头，因此由后端桥接：
 * 前端连本地 {@code /ws/volcengine/realtime?kind=seeduplex|seedrealtime}，后端用 JDK {@code HttpClient}
 * 连 {@code wss://openspeech.bytedance.com/api/v3/...} 并注入 API Key。桥接默认<b>关闭</b>，需显式开启；
 * 且仍受 {@code bytedesk.debug=true} 门禁。</p>
 *
 * <p>鉴权 Key 来自<b>豆包语音</b>控制台（控制台 &gt; API Key 管理），与方舟 {@code spring.ai.volcengine.api-key}
 * 不是同一产品。优先使用 {@code spring.ai.volcengine.realtime.api-key}；为空时按 {@link #apiKeyFallback}
 * 回退到方舟 Key（默认开启，便于同时开通两个产品的账号复用同一 Key）。</p>
 *
 * https://docs.volcengine.com/docs/doubao-voice/end-to-end-real-time-voice-full-duplex-version
 * https://docs.volcengine.com/docs/doubao-voice/seedrealtime
 */
@Data
@Component
@ConfigurationProperties(prefix = "spring.ai.volcengine.realtime")
public class VolcengineRealtimeProperties {

    /** Seeduplex（全双工实时语音）模型版本，官方固定值 */
    public static final String SEEDUPLEX_MODEL = "1.2.6.1";

    /** Seed-Realtime（实时音视频通话）模型版本，官方固定值 */
    public static final String SEEDREALTIME_MODEL = "1.3.0.0";

    /** Seeduplex 上游路径 */
    public static final String SEEDUPLEX_PATH = "/api/v3/duplex/realtime/dialogue";

    /** Seed-Realtime 上游路径 */
    public static final String SEEDREALTIME_PATH = "/api/v3/realtime";

    /** 官方默认上游（指向 /api/v3 这一级） */
    public static final String DEFAULT_BASE_URL = "wss://openspeech.bytedance.com/api/v3";

    /** 是否启用桥接端点（默认关闭） */
    private boolean enabled = false;

    /** 本地桥接路径 */
    private String path = "/ws/volcengine/realtime";

    /** 豆包语音 API Key；为空时按 {@link #apiKeyFallback} 决定是否回退到方舟 Key */
    private String apiKey = "";

    /** {@link #apiKey} 为空时是否回退到方舟 {@code spring.ai.volcengine.api-key} */
    private boolean apiKeyFallback = true;

    /**
     * 上游 WebSocket 地址（已是 ws(s) 地址，指向 {@code /api/v3} 这一级）；
     * 为空时使用 {@link #DEFAULT_BASE_URL}
     */
    private String baseUrl = "";

    /** 上游连接超时（秒） */
    private int connectTimeoutSeconds = 10;

    /** 允许的 Origin；与智谱 / DeepSeek 桥接一致默认 {@code *} */
    private String allowedOrigins = "*";
}
