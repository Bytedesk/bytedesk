/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot;

import org.springframework.util.StringUtils;

/**
 * Kimi API（Moonshot 开放平台）baseUrl 规范化工具
 * https://platform.kimi.com/docs/api/overview
 *
 * <p>
 * Kimi 兼容三种协议，base_url 不同：
 * </p>
 * <ul>
 * <li>OpenAI Chat Completions / Responses / Files / Batch / Tools：{@code https://api.moonshot.cn/v1}</li>
 * <li>Anthropic Messages：{@code https://api.moonshot.cn/anthropic}</li>
 * <li>Kimi 托管智能体（Hosted Agents）：{@code https://api.moonshot.cn/v1}，需额外携带 {@code kimi-api-version} 版本头</li>
 * </ul>
 *
 * <p>
 * Spring AI 的 {@code spring.ai.moonshot.base-url} 默认值为 {@code https://api.moonshot.cn}（不含版本段），
 * 而对话补全以外的 REST 接口均按 {@code /v1/...} 相对路径拼接，因此本工具统一补齐 {@code /v1} 与结尾 "/"。
 * </p>
 */
public final class MoonshotUrlUtils {

    /** Kimi API 官方地址（含版本段与结尾斜杠） */
    public static final String DEFAULT_MOONSHOT_BASE_URL = "https://api.moonshot.cn/v1/";

    private static final String VERSION_SEGMENT = "/v1";

    private MoonshotUrlUtils() {
    }

    /**
     * 规范化 Kimi API baseUrl：
     * <ol>
     * <li>去除首尾空白与多余的结尾 "/"；</li>
     * <li>缺少 "/v1" 版本段时自动补齐（如 "https://api.moonshot.cn"）；</li>
     * <li>保证最终以 "/v1/" 结尾，满足 {@code RestClient.Builder#baseUrl} 的相对路径拼接要求。</li>
     * </ol>
     *
     * @param baseUrl 原始 baseUrl，可为 null/空白（返回官方默认地址）
     * @return 形如 "https://api.moonshot.cn/v1/" 的规范地址
     */
    public static String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_MOONSHOT_BASE_URL;
        }
        String url = baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.isEmpty()) {
            return DEFAULT_MOONSHOT_BASE_URL;
        }
        if (!url.endsWith(VERSION_SEGMENT)) {
            url = url + VERSION_SEGMENT;
        }
        return url + "/";
    }
}
