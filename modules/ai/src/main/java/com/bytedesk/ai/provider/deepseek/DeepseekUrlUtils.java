/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:15:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek;

import org.springframework.util.StringUtils;

/**
 * DeepSeek baseUrl 规范化工具。
 *
 * <p>
 * DeepSeek 官方各接口的路径前缀并不统一：{@code /files}、{@code /models}、{@code /responses} 在根路径，
 * {@code /v1/tools/*} 在 v1 下，FIM 补全在 {@code /beta/completions}，Messages 在 {@code /anthropic/v1/messages}。
 * 因此这里<b>不</b>像 {@code ZhipuaiUrlUtils} 那样强制补版本段，只做两件事：
 * </p>
 * <ol>
 * <li>空值返回官方默认地址；去除首尾空白与结尾多余的 "/"；</li>
 * <li>剥离用户从 Spring AI / 文档中误填的 {@code /v1}、{@code /beta}、{@code /anthropic} 尾段，
 * 由各 Service 自行拼接完整路径。</li>
 * </ol>
 */
public final class DeepseekUrlUtils {

    /** 官方服务地址（不含结尾斜杠） */
    public static final String DEFAULT_BASE_URL = DeepseekProperties.DEFAULT_BASE_URL;

    /** 各接口自行拼接的路径段，误填在 baseUrl 末尾时需剥离 */
    private static final String[] STRIPPED_SUFFIXES = {"/v1", "/beta", "/anthropic"};

    private DeepseekUrlUtils() {
    }

    /**
     * 规范化 baseUrl。
     *
     * @param baseUrl 原始 baseUrl，可为 null/空白（返回官方默认地址）
     * @return 形如 "https://api.deepseek.com" 的规范地址（无结尾斜杠）
     */
    public static String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_BASE_URL;
        }
        String url = baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.isEmpty()) {
            return DEFAULT_BASE_URL;
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String suffix : STRIPPED_SUFFIXES) {
                // 只剥离作为独立路径段的尾段，避免误伤 https://api.deepseek.com/v1x 这类自定义代理路径
                if (url.endsWith(suffix) && !url.endsWith("://" + suffix)) {
                    url = url.substring(0, url.length() - suffix.length());
                    changed = true;
                }
            }
            while (url.endsWith("/")) {
                url = url.substring(0, url.length() - 1);
            }
        }
        return url;
    }

    /**
     * 拼接完整请求地址。
     *
     * @param baseUrl 已规范化的 baseUrl
     * @param path    以 "/" 开头的路径，如 "/v1/tools/search"
     */
    public static String join(String baseUrl, String path) {
        String base = normalizeBaseUrl(baseUrl);
        if (path == null || path.isEmpty()) {
            return base;
        }
        return path.startsWith("/") ? base + path : base + "/" + path;
    }
}
