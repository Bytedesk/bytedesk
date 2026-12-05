/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.common;

import java.net.URI;

import org.springframework.util.StringUtils;

/**
 * 阿里云百炼 OpenAI 兼容 Responses API baseUrl 规范化工具。
 *
 * <p>Responses API 与 Chat Completions 共用 compatible-mode 基址
 * {@code https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode/v1}，因此可直接复用
 * provider 的 {@code baseUrl} / 全局 {@code spring.ai.aliyun_openai.base-url}。但用户可能从
 * DashScope 原生 SDK 文档复制 {@code https://dashscope.aliyuncs.com/api/v1}，或沿用已停止维护的旧版
 * {@code /api/v2/apps/protocols/compatible-mode/v1/responses}，需自动改写为新版路径。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-api-via-openai-responses
 */
public final class AliyunOpenaiResponseUrlUtils {

    /** 百炼 OpenAI 兼容模式路径前缀 */
    public static final String COMPATIBLE_MODE_PREFIX = "/compatible-mode/v1";

    /** 已停止维护的旧版 Responses 路径前缀，需迁移至 /compatible-mode/v1 */
    // private static final String LEGACY_PROTOCOLS_PREFIX = "/api/v2/apps/protocols/compatible-mode/v1";

    /** DashScope 原生 SDK 的默认根路径 */
    private static final String NATIVE_API_PREFIX = "/api/v1";

    private AliyunOpenaiResponseUrlUtils() {
    }

    /**
     * 规范化 Responses API baseUrl。
     *
     * <ol>
     * <li>去除首尾空白与结尾多余的 "/"；</li>
     * <li>旧版 {@code /api/v2/apps/protocols/compatible-mode/v1[/responses]} 改写为
     * {@code /compatible-mode/v1}；</li>
     * <li>已经是 compatible-mode 路径（或网关直接以 /v1 暴露）时原样保留；</li>
     * <li>仅含域名（或带 /api/v1 等原生路径）时补齐 {@code /compatible-mode/v1}；</li>
     * <li>若用户误填了完整的 {@code /responses} 端点，去掉该段，由 service 统一拼接。</li>
     * </ol>
     *
     * @param baseUrl 原始 baseUrl，可为 null/空白
     * @return 形如 "https://dashscope.aliyuncs.com/compatible-mode/v1" 的规范地址；空值返回 null
     */
    public static String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return null;
        }
        String url = baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.isEmpty()) {
            return null;
        }
        try {
            URI uri = URI.create(url);
            String root = uri.getScheme() != null ? uri.getScheme() + "://" + uri.getAuthority() : url;
            String path = uri.getPath() == null ? "" : uri.getPath();
            // 用户可能直接复制了完整端点：去掉末尾 /responses，由 service 拼接
            if (path.endsWith("/responses")) {
                path = path.substring(0, path.length() - "/responses".length());
            }
            if (path.equals(COMPATIBLE_MODE_PREFIX) || path.startsWith(COMPATIBLE_MODE_PREFIX + "/")) {
                return stripQuery(root + path);
            }
            if (path.equals("/v1") || path.startsWith("/v1/")) {
                return stripQuery(url);
            }
            if (uri.getScheme() == null) {
                return stripQuery(url);
            }
            if (!StringUtils.hasText(path) || "/".equals(path) || path.equals(NATIVE_API_PREFIX)
                    || path.startsWith(NATIVE_API_PREFIX + "/")) {
                return root + COMPATIBLE_MODE_PREFIX;
            }
            // 其他未知路径（含旧版 /api/v2/apps/protocols/...）：按官方要求迁移到 /compatible-mode/v1
            return root + COMPATIBLE_MODE_PREFIX;
        } catch (IllegalArgumentException ex) {
            return stripQuery(url);
        }
    }

    private static String stripQuery(String url) {
        int index = url.indexOf('?');
        return index >= 0 ? url.substring(0, index) : url;
    }
}
