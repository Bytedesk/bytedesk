/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.model;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 模型列表 REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/list-models/
 *
 * <pre>
 * GET {base-url}/models
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * 返回当前可用模型及其元数据：展示名称、上下文窗口、输出上限、输入 / 输出模态、
 * 支持的推理强度档位，以及按协议声明的能力。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekModelService {

    static final String MODELS_PATH = "/models";

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 列出当前可用模型。
     *
     * @param providerUid 可选
     * @throws com.bytedesk.ai.provider.deepseek.DeepseekApiException 上游非 2xx
     */
    public DeepseekModelListResponse list(String providerUid) {
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        String raw = restClientFactory.create(credentials)
                .get()
                .uri(MODELS_PATH)
                .retrieve()
                .body(String.class);
        try {
            return objectMapper.readValue(raw, DeepseekModelListResponse.class);
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek models response: {}", raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek models response", e);
        }
    }
}
