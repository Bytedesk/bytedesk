/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.websearch;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 网络搜索 REST 服务
 * https://docs.bigmodel.cn/api-reference/工具-api/网络搜索
 * https://docs.bigmodel.cn/cn/guide/tools/web-search
 *
 * <p>
 * z-ai-sdk（0.3.5）的 {@code WebSearchRequest} 缺少官方文档中必填的 {@code search_intent} 字段，
 * 因此直接通过 HTTP 调用开放平台：
 * </p>
 * <pre>
 * POST {base-url}/web_search
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * base-url 复用 {@code spring.ai.zhipuai.base-url}，经 {@link ZhipuaiUrlUtils#normalizeBaseUrl}
 * 规范化为形如 {@code https://open.bigmodel.cn/api/paas/v4/}；api-key 复用
 * {@code spring.ai.zhipuai.api-key}。
 * </p>
 */
@Slf4j
@Service
public class ZhipuaiWebSearchService {

    /** 智谱 web_search 接口路径（相对于规范化后的 base-url） */
    static final String WEB_SEARCH_PATH = "web_search";

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ZhipuaiWebSearchService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.objectMapper = new ObjectMapper();
        this.restClient = restClientBuilder
                .baseUrl(ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl))
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * 是否已配置 API Key（未配置时接口不可用，不会抛出异常）
     */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    /**
     * 调用智谱网络搜索接口，返回结构化搜索结果（标题 / 摘要 / 链接 / 网站名 / 图标等）。
     *
     * @param request 搜索请求（search_query 必填）
     * @return 搜索结果与意图识别信息
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiWebSearchResponse search(ZhipuaiWebSearchRequest request) {
        validate(request);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(WEB_SEARCH_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(String.class);

        try {
            ZhipuaiWebSearchResponse response = objectMapper.readValue(raw, ZhipuaiWebSearchResponse.class);
            log.debug("Zhipuai web search response: id={}, results={}, intents={}",
                    response.getId(),
                    response.getSearchResult() != null ? response.getSearchResult().size() : 0,
                    response.getSearchIntent() != null ? response.getSearchIntent().size() : 0);
            return response;
        } catch (Exception e) {
            log.error("Failed to parse Zhipuai web search response: {}", raw, e);
            throw new IllegalStateException("Failed to parse Zhipuai web search response", e);
        }
    }

    /**
     * 便捷重载：使用 search_std 引擎、默认条数、不做意图识别。
     */
    public ZhipuaiWebSearchResponse search(String searchQuery) {
        ZhipuaiWebSearchRequest request = new ZhipuaiWebSearchRequest();
        request.setSearchQuery(searchQuery);
        return search(request);
    }

    /**
     * 便捷重载：指定搜索引擎与条数，不做意图识别。
     */
    public ZhipuaiWebSearchResponse search(String searchQuery, String searchEngine, int count) {
        ZhipuaiWebSearchRequest request = new ZhipuaiWebSearchRequest();
        request.setSearchQuery(searchQuery);
        request.setSearchEngine(searchEngine);
        request.setCount(count);
        return search(request);
    }

    /**
     * 按官方文档约束校验请求参数。
     * https://docs.bigmodel.cn/api-reference/工具-api/网络搜索
     */
    static void validate(ZhipuaiWebSearchRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getSearchQuery(), "search_query must not be blank");
        Assert.isTrue(request.getSearchQuery().length() <= ZhipuaiWebSearchRequest.MAX_QUERY_LENGTH,
                "search_query must not exceed " + ZhipuaiWebSearchRequest.MAX_QUERY_LENGTH + " characters");

        Assert.hasText(request.getSearchEngine(), "search_engine must not be blank");
        Assert.isTrue(ZhipuaiWebSearchRequest.ENGINES.contains(request.getSearchEngine()),
                "search_engine must be one of " + ZhipuaiWebSearchRequest.ENGINES);

        Assert.notNull(request.getSearchIntent(), "search_intent must not be null");

        if (request.getCount() != null) {
            Assert.isTrue(request.getCount() >= ZhipuaiWebSearchRequest.MIN_COUNT
                    && request.getCount() <= ZhipuaiWebSearchRequest.MAX_COUNT,
                    "count must be between " + ZhipuaiWebSearchRequest.MIN_COUNT + " and "
                            + ZhipuaiWebSearchRequest.MAX_COUNT);
        }
        if (StringUtils.hasText(request.getSearchRecencyFilter())) {
            Assert.isTrue(ZhipuaiWebSearchRequest.RECENCIES.contains(request.getSearchRecencyFilter()),
                    "search_recency_filter must be one of " + ZhipuaiWebSearchRequest.RECENCIES);
        }
        if (StringUtils.hasText(request.getContentSize())) {
            Assert.isTrue(ZhipuaiWebSearchRequest.CONTENT_SIZES.contains(request.getContentSize()),
                    "content_size must be one of " + ZhipuaiWebSearchRequest.CONTENT_SIZES);
        }
        checkIdLength("request_id", request.getRequestId(),
                ZhipuaiWebSearchRequest.REQUEST_ID_MIN_LENGTH, ZhipuaiWebSearchRequest.REQUEST_ID_MAX_LENGTH);
        checkIdLength("user_id", request.getUserId(),
                ZhipuaiWebSearchRequest.USER_ID_MIN_LENGTH, ZhipuaiWebSearchRequest.USER_ID_MAX_LENGTH);
    }

    private static void checkIdLength(String field, String value, int minLength, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        int length = value.length();
        Assert.isTrue(length >= minLength && length <= maxLength,
                field + " length must be between " + minLength + " and " + maxLength + " characters");
    }
}
