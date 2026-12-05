/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine;

import java.util.Map;

import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import com.volcengine.ark.runtime.service.ArkApi;

/**
 * 方舟 SDK（ark-runtime）子包 Service 的公共基类：统一构建 {@link ArkApi}、API Key 可用性判断与请求头工具。
 *
 * <p>api-key 复用 {@code spring.ai.volcengine.api-key}；base-url 复用 {@code spring.ai.volcengine.base-url}
 * （经 {@link SpringAIVolcengineChatConfig#normalizeBaseUrl} 去掉 /api/v3 后交给 SDK）。
 * 每个 Service 持有独立 {@code ArkApi} 实例（Retrofit 轻量对象），以便不同子包按需使用不同 ObjectMapper。</p>
 */
public abstract class AbstractArkApiService {

    protected final ArkApi arkApi;

    protected final String apiKey;

    protected final String baseUrl;

    protected AbstractArkApiService(String baseUrl, String apiKey) {
        this(baseUrl, apiKey, ArkServiceFactory.platformObjectMapper());
    }

    protected AbstractArkApiService(String baseUrl, String apiKey,
            com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.apiKey = StringUtils.hasText(apiKey) ? apiKey.trim() : null;
        this.baseUrl = StringUtils.hasText(baseUrl)
                ? SpringAIVolcengineChatConfig.normalizeBaseUrl(baseUrl)
                : "https://ark.cn-beijing.volces.com";
        this.arkApi = ArkServiceFactory.createApi(this.apiKey != null ? this.apiKey : "", this.baseUrl, objectMapper);
    }

    /** 是否已配置 API Key（未配置时接口不可用，不会抛出异常） */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    /** 规范化后的 base-url（不含 /api/v3，供需要拼接路径的场景使用） */
    public String getBaseUrl() {
        return baseUrl;
    }

    /** 未配置 API Key 时抛出 {@link IllegalStateException} */
    protected void requireAvailable() {
        Assert.state(isAvailable(), "Volcengine api key is not configured");
    }

    /** 构造追加到方舟请求的自定义头（{@code null} 视为空 Map） */
    protected static Map<String, String> headers(Map<String, String> headers) {
        return headers == null ? Map.of() : headers;
    }
}
