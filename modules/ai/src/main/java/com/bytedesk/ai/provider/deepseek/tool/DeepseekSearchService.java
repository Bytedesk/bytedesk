/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.tool;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 网页搜索 REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/search/
 * https://api-docs.deepseek.com/zh-cn/guides/search
 *
 * <pre>
 * POST {base-url}/v1/tools/search
 * Authorization: Bearer {api-key}
 * Content-Type: application/json
 * </pre>
 * <p>
 * 独立接口按成功请求次数计费（{@code results} 非空才计费），与对话补全内声明的
 * {@code deepseek_web_search} 托管工具是两条不同链路。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekSearchService {

    static final String SEARCH_PATH = "/v1/tools/search";

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 执行网页搜索。
     *
     * @param request 搜索请求，{@code query} 必填
     * @param providerUid 可选，后台 provider 记录 uid
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws com.bytedesk.ai.provider.deepseek.DeepseekApiException 上游返回非 2xx（如 402 余额不足、429 限速）
     */
    public DeepseekSearchResponse search(DeepseekSearchRequest request, String providerUid) {
        validate(request);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);

        String body = write(request);
        log.debug("DeepSeek search request: query={}, count={}, needContent={}",
                request.getQuery(), request.getCount(), request.getNeedContent());
        String raw = restClient.post()
                .uri(SEARCH_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        return parse(raw, "search");
    }

    /**
     * 便捷重载：按默认 count=10、不返回正文进行搜索。
     */
    public DeepseekSearchResponse search(String query, String providerUid) {
        DeepseekSearchRequest request = new DeepseekSearchRequest();
        request.setQuery(query);
        return search(request, providerUid);
    }

    /**
     * 按官方文档约束校验。
     * https://api-docs.deepseek.com/zh-cn/guides/search
     */
    static void validate(DeepseekSearchRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.isTrue(StringUtils.hasText(request.getQuery()),
                "query must not be blank");
        // 官方按 Unicode 码点计数：1～128 个字符，且不能全为空白
        Assert.isTrue(request.getQuery().codePointCount(0, request.getQuery().length())
                <= DeepseekSearchRequest.MAX_QUERY_LENGTH,
                "query must not exceed 128 characters");
        if (request.getCount() != null) {
            Assert.isTrue(request.getCount() >= DeepseekSearchRequest.MIN_COUNT
                    && request.getCount() <= DeepseekSearchRequest.MAX_COUNT,
                    "count must be between 1 and 50");
        }
        if (StringUtils.hasText(request.getOriQuestion())) {
            Assert.isTrue(request.getOriQuestion().codePointCount(0, request.getOriQuestion().length())
                    <= DeepseekSearchRequest.MAX_QUERY_LENGTH,
                    "ori_question must not exceed 128 characters");
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize DeepSeek search request", e);
        }
    }

    private DeepseekSearchResponse parse(String raw, String action) {
        try {
            return objectMapper.readValue(raw, DeepseekSearchResponse.class);
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek {} response: {}", action, raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek " + action + " response", e);
        }
    }
}
