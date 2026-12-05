/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.balance;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 余额查询 REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/get-user-balance/
 *
 * <pre>
 * GET {base-url}/user/balance
 * Authorization: Bearer {api-key}
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekBalanceService {

    static final String BALANCE_PATH = "/user/balance";

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 查询账户余额。
     *
     * @param providerUid 可选
     * @throws com.bytedesk.ai.provider.deepseek.DeepseekApiException 上游非 2xx
     */
    public DeepseekBalanceResponse getBalance(String providerUid) {
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        String raw = restClientFactory.create(credentials)
                .get()
                .uri(BALANCE_PATH)
                .retrieve()
                .body(String.class);
        try {
            return objectMapper.readValue(raw, DeepseekBalanceResponse.class);
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek balance response: {}", raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek balance response", e);
        }
    }
}
