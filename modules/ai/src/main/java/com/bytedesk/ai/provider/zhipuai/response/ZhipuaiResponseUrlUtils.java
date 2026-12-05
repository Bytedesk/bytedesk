/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.response;

import org.springframework.util.StringUtils;

/**
 * 智谱 Response API baseUrl 规范化工具。
 *
 * <p>
 * Response API 的基址为 {@code https://open.bigmodel.cn/api/v1}，与对话补全 / 工具 API 的
 * {@code https://open.bigmodel.cn/api/paas/v4} 不同，因此不能复用根包的
 * {@code ZhipuaiUrlUtils#normalizeBaseUrl}（后者会强制补齐 {@code /v4/}）。
 * </p>
 * <p>
 * 规范化规则：
 * </p>
 * <ol>
 * <li>空值返回官方默认地址；</li>
 * <li>去除首尾空白与结尾多余的 "/"；</li>
 * <li>若用户误填了对话补全 / Spring AI 文档中的 {@code https://open.bigmodel.cn/api/paas}、
 * {@code /api/paas/v4} 等地址，自动改写为 {@code /api/v1}；</li>
 * <li>若缺少 {@code /v1} 版本段则补齐；</li>
 * <li>保证最终以 "/" 结尾，便于后续按相对路径拼接。
 * </li>
 * </ol>
 */
public final class ZhipuaiResponseUrlUtils {

    /** 智谱 Response API 官方基址（含结尾斜杠） */
    public static final String DEFAULT_RESPONSE_BASE_URL = "https://open.bigmodel.cn/api/v1/";

    private static final String VERSION_SEGMENT = "/v1";

    /** 对话补全 / 工具 API 的基址前缀，误填时需改写为 Response API 的 /api/v1 */
    private static final String PAAS_PREFIX = "/api/paas";

    private static final String API_V1_SUFFIX = "/api/v1";

    private ZhipuaiResponseUrlUtils() {
    }

    /**
     * 规范化 Response API baseUrl。
     *
     * @param baseUrl 原始 baseUrl，可为 null/空白（返回官方默认地址）
     * @return 形如 "https://open.bigmodel.cn/api/v1/" 的规范地址
     */
    public static String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_RESPONSE_BASE_URL;
        }
        String url = baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.isEmpty()) {
            return DEFAULT_RESPONSE_BASE_URL;
        }
        // 用户常从 Spring AI / 对话补全文档复制 https://open.bigmodel.cn/api/paas[/v4]，自动改写为 Response API 基址
        int paasIndex = url.indexOf(PAAS_PREFIX);
        if (paasIndex >= 0) {
            url = url.substring(0, paasIndex) + API_V1_SUFFIX;
        }
        if (!url.endsWith(VERSION_SEGMENT)) {
            url = url + VERSION_SEGMENT;
        }
        return url + "/";
    }
}
