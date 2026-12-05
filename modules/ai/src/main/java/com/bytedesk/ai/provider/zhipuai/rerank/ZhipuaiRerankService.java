/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.rerank;

import java.util.List;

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
 * 智谱 文本重排序 REST 服务
 * https://docs.bigmodel.cn/api-reference/模型-api/文本重排序
 *
 * <p>
 * z-ai-sdk（0.3.5）尚未封装 rerank 接口，因此直接通过 HTTP 调用开放平台：
 * </p>
 * <pre>
 * POST {base-url}/rerank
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
public class ZhipuaiRerankService {

    /** 智谱 rerank 接口路径（相对于规范化后的 base-url） */
    static final String RERANK_PATH = "rerank";

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ZhipuaiRerankService(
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
     * 调用智谱 rerank 接口，对候选文本按与 query 的相关性打分并降序返回。
     *
     * @param request 重排序请求（query 与 documents 必填）
     * @return 重排序结果（含 relevance_score 与 token 用量）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiRerankResponse rerank(ZhipuaiRerankRequest request) {
        validate(request);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(RERANK_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(String.class);

        try {
            ZhipuaiRerankResponse response = objectMapper.readValue(raw, ZhipuaiRerankResponse.class);
            log.debug("Zhipuai rerank response: id={}, results={}, totalTokens={}",
                    response.getId(),
                    response.getResults() != null ? response.getResults().size() : 0,
                    response.getUsage() != null ? response.getUsage().getTotalTokens() : null);
            return response;
        } catch (Exception e) {
            log.error("Failed to parse Zhipuai rerank response: {}", raw, e);
            throw new IllegalStateException("Failed to parse Zhipuai rerank response", e);
        }
    }

    /**
     * 便捷重载：使用默认模型 rerank，返回全部结果。
     */
    public ZhipuaiRerankResponse rerank(String query, List<String> documents) {
        ZhipuaiRerankRequest request = new ZhipuaiRerankRequest();
        request.setQuery(query);
        request.setDocuments(documents);
        return rerank(request);
    }

    /**
     * 便捷重载：只返回得分最高的前 topN 条。
     */
    public ZhipuaiRerankResponse rerank(String query, List<String> documents, int topN) {
        ZhipuaiRerankRequest request = new ZhipuaiRerankRequest();
        request.setQuery(query);
        request.setDocuments(documents);
        request.setTopN(topN);
        return rerank(request);
    }

    /**
     * 按官方文档约束校验请求参数。
     * https://docs.bigmodel.cn/api-reference/模型-api/文本重排序
     */
    static void validate(ZhipuaiRerankRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getQuery(), "query must not be blank");
        Assert.isTrue(request.getQuery().length() <= ZhipuaiRerankRequest.MAX_QUERY_LENGTH,
                "query must not exceed " + ZhipuaiRerankRequest.MAX_QUERY_LENGTH + " characters");

        List<String> documents = request.getDocuments();
        Assert.notEmpty(documents, "documents must not be empty");
        Assert.isTrue(documents.size() <= ZhipuaiRerankRequest.MAX_DOCUMENTS,
                "documents must not exceed " + ZhipuaiRerankRequest.MAX_DOCUMENTS + " items");
        for (int i = 0; i < documents.size(); i++) {
            String document = documents.get(i);
            Assert.hasText(document, "documents[" + i + "] must not be blank");
            Assert.isTrue(document.length() <= ZhipuaiRerankRequest.MAX_DOCUMENT_LENGTH,
                    "documents[" + i + "] must not exceed "
                            + ZhipuaiRerankRequest.MAX_DOCUMENT_LENGTH + " characters");
        }

        if (request.getTopN() != null) {
            Assert.isTrue(request.getTopN() >= 0, "top_n must be >= 0");
        }
        if (StringUtils.hasText(request.getRequestId())) {
            int length = request.getRequestId().length();
            Assert.isTrue(length >= ZhipuaiRerankRequest.REQUEST_ID_MIN_LENGTH
                    && length <= ZhipuaiRerankRequest.REQUEST_ID_MAX_LENGTH,
                    "request_id length must be between "
                            + ZhipuaiRerankRequest.REQUEST_ID_MIN_LENGTH + " and "
                            + ZhipuaiRerankRequest.REQUEST_ID_MAX_LENGTH + " characters");
        }
    }
}
