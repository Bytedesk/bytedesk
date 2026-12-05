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

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/**
 * 授权相关的控制事件最小校验（规划 D3 / §4.4）。
 *
 * <p>桥接对帧内容透明，但以下事件会在连接内<b>改变</b>模型，必须校验，否则握手时的模型授权可被绕过：</p>
 * <ul>
 * <li>{@code inference} 路径：{@code header.action=run-task} 的 {@code payload.model}；</li>
 * <li>{@code live} 路径：{@code session.update} 的 {@code session.model}。</li>
 * </ul>
 *
 * <p>其余帧不解析。无法解析的控制事件按<b>失败关闭</b>处理：JSON 非法、字段缺失或模型不在白名单时拒绝。</p>
 */
@Component
@RequiredArgsConstructor
public class AliyunRealtimeControlEventGuard {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRealtimeUrlSupport urlSupport;

    /** Result of a control-event check. */
    public enum Verdict {
        /** Frame is not an authorization-relevant control event; forward unchanged. */
        PASS_THROUGH,
        /** Control event is valid and its model is allowed; forward unchanged. */
        ALLOWED,
        /** Control event must not be forwarded. */
        REJECTED
    }

    /**
     * Check a client text frame before forwarding it upstream.
     */
    public Verdict check(String upstreamKind, String payload) {
        if (!StringUtils.hasText(payload)) {
            return Verdict.PASS_THROUGH;
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(payload);
        } catch (Exception e) {
            // Not JSON: only matters if the protocol expects JSON control frames; inference/live do.
            return "inference".equals(upstreamKind) || "live".equals(upstreamKind) ? Verdict.REJECTED : Verdict.PASS_THROUGH;
        }
        if ("inference".equals(upstreamKind)) {
            String action = root.path("header").path("action").asText("");
            if (!"run-task".equals(action)) {
                return Verdict.PASS_THROUGH;
            }
            String model = root.path("payload").path("model").asText("");
            return urlSupport.isModelAllowed(model) ? Verdict.ALLOWED : Verdict.REJECTED;
        }
        if ("live".equals(upstreamKind)) {
            String type = root.path("type").asText("");
            if (!"session.update".equals(type)) {
                return Verdict.PASS_THROUGH;
            }
            String model = root.path("session").path("model").asText("");
            // session.model is optional (defaults to the URL model); only check when present.
            return !StringUtils.hasText(model) || urlSupport.isModelAllowed(model) ? Verdict.ALLOWED : Verdict.REJECTED;
        }
        // realtime (Omni / Audio-Realtime / LiveTranslate): the model is fixed by the handshake URL
        // and no client event changes it; pass through.
        return Verdict.PASS_THROUGH;
    }
}
