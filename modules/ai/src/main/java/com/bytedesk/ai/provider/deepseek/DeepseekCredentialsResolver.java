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

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.core.llm.LlmProviderConstants;

import lombok.RequiredArgsConstructor;

/**
 * 解析 DeepSeek 调用凭据：优先使用请求携带的 {@code providerUid} 对应的后台配置，缺省回落到全局配置。
 *
 * <p>
 * 多账号 / 多 Key 场景下，调用方可通过 {@code providerUid} 指定 {@code bytedesk_ai_provider} 表中
 * {@code type=deepseek} 的记录；未指定时使用 {@code spring.ai.deepseek.base-url} / {@code api-key}。
 * </p>
 *
 * @param baseUrl 服务地址（已规范化）
 * @param apiKey  API Key
 */
@Component
@RequiredArgsConstructor
public class DeepseekCredentialsResolver {

    public record DeepseekCredentials(String baseUrl, String apiKey) {
    }

    private final DeepseekProperties properties;

    private final LlmProviderRestService llmProviderRestService;

    /**
     * 全局默认凭据（不查库）。
     */
    public DeepseekCredentials defaults() {
        return new DeepseekCredentials(
                DeepseekUrlUtils.normalizeBaseUrl(properties.getBaseUrl()), properties.getApiKey());
    }

    /**
     * 按请求参数解析凭据。
     *
     * @param providerUid 可选，后台 provider 记录 uid
     * @return 凭据；未配置 api-key 时 {@code apiKey} 为空字符串，由调用方判断可用性
     * @throws IllegalArgumentException providerUid 不存在、类型不是 deepseek 或未配置 apiKey
     */
    public DeepseekCredentials resolve(String providerUid) {
        if (!StringUtils.hasText(providerUid)) {
            return defaults();
        }
        LlmProviderEntity provider = llmProviderRestService.findByUid(providerUid)
                .orElseThrow(() -> new IllegalArgumentException("Deepseek provider not found: " + providerUid));
        if (!LlmProviderConstants.DEEPSEEK.equals(provider.getType())) {
            throw new IllegalArgumentException(
                    "Provider " + providerUid + " is not a deepseek provider: " + provider.getType());
        }
        if (!StringUtils.hasText(provider.getApiKey())) {
            throw new IllegalArgumentException("Deepseek provider api key is not configured: " + providerUid);
        }
        return new DeepseekCredentials(
                StringUtils.hasText(provider.getBaseUrl())
                        ? DeepseekUrlUtils.normalizeBaseUrl(provider.getBaseUrl())
                        : DeepseekUrlUtils.normalizeBaseUrl(properties.getBaseUrl()),
                provider.getApiKey());
    }
}
