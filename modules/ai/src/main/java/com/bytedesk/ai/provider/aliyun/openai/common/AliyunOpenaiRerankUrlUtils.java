/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.common;

import java.net.URI;

import org.springframework.util.StringUtils;

/**
 * OpenAI 兼容重排端点 baseUrl 规范化（E6）。
 *
 * <p>重排走 {@code /compatible-api/v1/reranks}，与其他兼容端点的 {@code /compatible-mode/v1} 前缀不同。
 * 输入可能是 compatible-mode（改写为 compatible-api）、bare host（补齐）或已经是 compatible-api（保留）。
 * 自定义网关域名若已含其他路径，按规划 §3.2 不盲目改写，仅在 bare host 时补默认前缀。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-rerank-api
 */
public final class AliyunOpenaiRerankUrlUtils {

    public static final String COMPATIBLE_API_PREFIX = "/compatible-api/v1";

    private static final String COMPATIBLE_MODE_PREFIX = "/compatible-mode/v1";

    private AliyunOpenaiRerankUrlUtils() {
    }

    public static String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return "https://dashscope.aliyuncs.com" + COMPATIBLE_API_PREFIX;
        }
        String url = baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        try {
            URI uri = URI.create(url);
            String root = uri.getScheme() != null ? uri.getScheme() + "://" + uri.getAuthority() : url;
            String path = uri.getPath() == null ? "" : uri.getPath();
            // 用户可能直接复制了完整端点
            if (path.endsWith("/reranks")) {
                path = path.substring(0, path.length() - "/reranks".length());
            }
            if (path.equals(COMPATIBLE_API_PREFIX) || path.startsWith(COMPATIBLE_API_PREFIX + "/")) {
                return root + path;
            }
            if (path.equals(COMPATIBLE_MODE_PREFIX)) {
                return root + COMPATIBLE_API_PREFIX;
            }
            if (!StringUtils.hasText(path) || "/".equals(path)) {
                return root + COMPATIBLE_API_PREFIX;
            }
            return root + path;
        } catch (IllegalArgumentException ex) {
            return url;
        }
    }
}
