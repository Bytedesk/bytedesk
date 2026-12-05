/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 13:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.embedding;

import java.nio.charset.StandardCharsets;

import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.util.Assert;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;
import com.bytedesk.ai.provider.zhipuai.embedding.ZhipuaiEmbeddingModels.ZhipuaiEmbeddingRequest;
import com.bytedesk.ai.provider.zhipuai.embedding.ZhipuaiEmbeddingModels.ZhipuaiEmbeddingResponse;

import lombok.Getter;

/**
 * 智谱 文本嵌入 HTTP 客户端（替代 z-ai-sdk {@code ZhipuAiClient.embeddings()}）。
 *
 * <pre>
 * POST {base-url}/embeddings
 * Authorization: Bearer {api-key}
 * </pre>
 * base-url 经 {@link ZhipuaiUrlUtils#normalizeBaseUrl} 规范化。不是 Spring Bean，
 * 由 {@code ZhipuaiConfig} / {@code EmbeddingSettings*} 按 provider 动态构建。
 */
public class ZhipuaiEmbeddingApi {

    public static final String DEFAULT_BASE_URL = "https://open.bigmodel.cn/api/paas/v4";

    static final String EMBEDDINGS_PATH = "/embeddings";

    private final RestClient restClient;

    @Getter
    private final String baseUrl;

    private ZhipuaiEmbeddingApi(String baseUrl, String apiKey, RestClient.Builder restClientBuilder) {
        this.baseUrl = ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl);
        this.restClient = restClientBuilder.clone()
                .baseUrl(this.baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultStatusHandler(status -> status != null && status.isError(), (request, response) -> {
                    HttpStatusCode statusCode = response.getStatusCode();
                    if (!statusCode.isError()) {
                        return;
                    }
                    String body = StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8);
                    String message = "%s - %s".formatted(statusCode.value(), body);
                    if (statusCode.is4xxClientError()) {
                        throw new NonTransientAiException(message);
                    }
                    throw new TransientAiException(message);
                })
                .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public ZhipuaiEmbeddingResponse createEmbeddings(ZhipuaiEmbeddingRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.notNull(request.input(), "input must not be null");
        return restClient.post()
                .uri(EMBEDDINGS_PATH)
                .body(request)
                .retrieve()
                .body(ZhipuaiEmbeddingResponse.class);
    }

    public static class Builder {

        private String baseUrl = DEFAULT_BASE_URL;

        private String apiKey;

        private RestClient.Builder restClientBuilder = RestClient.builder();

        public Builder baseUrl(String baseUrl) {
            Assert.hasText(baseUrl, "baseUrl cannot be null or empty");
            this.baseUrl = baseUrl;
            return this;
        }

        public Builder apiKey(String apiKey) {
            Assert.notNull(apiKey, "apiKey cannot be null");
            this.apiKey = apiKey;
            return this;
        }

        public Builder restClientBuilder(RestClient.Builder restClientBuilder) {
            Assert.notNull(restClientBuilder, "restClientBuilder cannot be null");
            this.restClientBuilder = restClientBuilder;
            return this;
        }

        public ZhipuaiEmbeddingApi build() {
            Assert.hasText(apiKey, "apiKey cannot be empty");
            return new ZhipuaiEmbeddingApi(baseUrl, apiKey, restClientBuilder);
        }
    }
}
