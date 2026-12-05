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

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;

import lombok.RequiredArgsConstructor;

/**
 * 实时上游 URL 解析（规划 §4.3）：显式配置优先；否则按 provider baseUrl 推导。
 *
 * <p>规则：</p>
 * <ul>
 * <li>显式 {@code wsUrl} / {@code webrtcUrl}：填充 {@code {workspaceId}} 占位符后使用；必须为 ws(s)/https；</li>
 * <li>baseUrl 为业务空间专属域名（{@code {ws}.cn-beijing.maas.aliyuncs.com} / {@code {ws}.ap-southeast-1.maas.aliyuncs.com}）：
 *     {@code https→wss}，路径 {@code /api-ws/v1/...}；</li>
 * <li>baseUrl 为共享域名（{@code dashscope.aliyuncs.com} / {@code dashscope-intl.aliyuncs.com}）：直接映射
 *     （模型是否允许共享域名由上游判断）；</li>
 * <li>其他自定义 host：拒绝，要求显式配置（不猜测）。</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class AliyunRealtimeUrlSupport {

    private static final String WORKSPACE_PLACEHOLDER = "{workspaceId}";

    private final AliyunRealtimeProperties properties;

    /** Realtime upstream kind. */
    public enum Kind {
        /** OpenAI Realtime style: Omni / Audio-Realtime / LiveTranslate. */
        REALTIME,
        /** Task style: TTS / CosyVoice / ASR streaming / Fun-ASR. */
        INFERENCE,
        /** Qwen-Audio-Live (Beijing workspace domain only). */
        LIVE
    }

    /** Resolve the upstream WS URL for a kind / model / provider baseUrl. */
    public URI websocket(Kind kind, String model, String providerBaseUrl) {
        if (StringUtils.hasText(properties.getWsUrl())) {
            String template = properties.getWsUrl().trim();
            if (template.contains(WORKSPACE_PLACEHOLDER)) {
                template = template.replace(WORKSPACE_PLACEHOLDER, requireWorkspaceId());
            }
            URI uri = URI.create(template);
            if (!"wss".equalsIgnoreCase(uri.getScheme()) && !"ws".equalsIgnoreCase(uri.getScheme())) {
                throw AliyunProviderException.notConfigured("realtime ws-url must use ws:// or wss://");
            }
            return uri;
        }
        String host = hostOf(providerBaseUrl);
        String scheme = isSecure(providerBaseUrl) ? "wss" : "ws";
        return URI.create(scheme + "://" + host + wsPath(kind, model, providerBaseUrl));
    }

    /** Resolve the upstream WebRTC / AOQ URL ({@code POST /api/v1/webrtc/realtime?model=}). */
    public URI webrtc(String model, String providerBaseUrl) {
        String host = hostOf(providerBaseUrl);
        URI base;
        if (StringUtils.hasText(properties.getWebrtcUrl())) {
            String template = properties.getWebrtcUrl().trim();
            if (template.contains(WORKSPACE_PLACEHOLDER)) {
                template = template.replace(WORKSPACE_PLACEHOLDER, requireWorkspaceId());
            }
            base = URI.create(template);
            if (!"https".equalsIgnoreCase(base.getScheme()) && !isLoopback(base)) {
                // Non-loopback targets must use TLS; plain http is only tolerated for local dev / tests.
                throw AliyunProviderException.notConfigured("realtime webrtc-url must use https://");
            }
        } else if (host != null && (isWorkspaceDomain(providerBaseUrl) || isSharedDomain(providerBaseUrl))) {
            // Only known DashScope hosts are derived implicitly; custom hosts require an explicit webrtc-url.
            base = URI.create((isSecure(providerBaseUrl) ? "https" : "http") + "://" + host + "/api/v1/webrtc/realtime");
        } else {
            throw AliyunProviderException.notConfigured(
                    "Cannot derive realtime webrtc URL for host '" + host + "'; configure spring.ai.aliyun.realtime.webrtc-url");
        }
        String separator = base.getQuery() == null || base.getQuery().isEmpty() ? "?" : "&";
        return URI.create(base.toString() + separator + "model=" + encode(model));
    }

    /** Whether the provider baseUrl uses a workspace-dedicated domain ({@code {ws}.{region}.maas.aliyuncs.com}). */
    public static boolean isWorkspaceDomain(String baseUrl) {
        String host = hostOf(baseUrl);
        return host != null && host.matches("^[a-z0-9-]+\\.(cn-beijing|ap-southeast-1)\\.maas\\.aliyuncs\\.com$");
    }

    /** Whether the provider baseUrl is a shared DashScope domain. */
    public static boolean isSharedDomain(String baseUrl) {
        String host = hostOf(baseUrl);
        return host != null && (host.equals("dashscope.aliyuncs.com") || host.equals("dashscope-intl.aliyuncs.com"));
    }

    /** Whether the model is allowed for bridging (explicit allow-list; empty = deny all). */
    public boolean isModelAllowed(String model) {
        return StringUtils.hasText(model) && properties.getAllowedModels().contains(model);
    }

    private String wsPath(Kind kind, String model, String providerBaseUrl) {
        boolean workspace = isWorkspaceDomain(providerBaseUrl);
        boolean shared = isSharedDomain(providerBaseUrl);
        if (!workspace && !shared) {
            throw AliyunProviderException.notConfigured(
                    "Unsupported realtime host '" + hostOf(providerBaseUrl) + "'; configure ws-url explicitly");
        }
        return switch (kind) {
            case REALTIME -> "/api-ws/v1/realtime?model=" + encode(model);
            case INFERENCE -> "/api-ws/v1/inference";
            case LIVE -> {
                if (!workspace) {
                    throw AliyunProviderException.notConfigured(
                            "Qwen-Audio-Live requires a workspace-dedicated domain (Beijing)");
                }
                yield "/api-ws/v1/live?model=" + encode(model);
            }
        };
    }

    private static String encode(String model) {
        return URLEncoder.encode(model, StandardCharsets.UTF_8);
    }

    private String requireWorkspaceId() {
        if (!StringUtils.hasText(properties.getWorkspaceId())) {
            throw AliyunProviderException.notConfigured(
                    "ws-url / webrtc-url contains {workspaceId} but spring.ai.aliyun.realtime.workspace-id is empty");
        }
        return properties.getWorkspaceId().trim();
    }

    private static String hostOf(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return null;
        }
        try {
            String host = URI.create(baseUrl.trim()).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isSecure(String baseUrl) {
        return baseUrl != null && baseUrl.trim().toLowerCase(Locale.ROOT).startsWith("https://");
    }

    /** Whether the URI targets loopback (local dev / tests only). */
    private static boolean isLoopback(URI uri) {
        String host = uri.getHost();
        return host != null && (host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("::1")
                || host.equals("[::1]"));
    }
}
