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

import java.net.URI;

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
 * DeepSeek 网页抓取 REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/fetch/
 * https://api-docs.deepseek.com/zh-cn/guides/search
 *
 * <pre>
 * POST {base-url}/v1/tools/fetch
 * Authorization: Bearer {api-key}
 * Content-Type: application/json
 * </pre>
 * <p>
 * 返回页面标题与 Markdown 正文；抓不到可用正文时上游返回 404（例如被站点策略拦截、
 * Content-Type 不受支持），该状态码会原样透传到 {@code JsonResult.code}。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekFetchService {

    static final String FETCH_PATH = "/v1/tools/fetch";

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 抓取网页。
     *
     * @param request 抓取请求，{@code url} 必填
     * @param providerUid 可选
     * @throws IllegalArgumentException URL 不满足官方约束
     * @throws com.bytedesk.ai.provider.deepseek.DeepseekApiException 上游返回非 2xx（404 抓不到正文、413 体过大、429 限速）
     */
    public DeepseekFetchResponse fetch(DeepseekFetchRequest request, String providerUid) {
        validate(request);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);

        String raw = restClient.post()
                .uri(FETCH_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .body(write(request))
                .retrieve()
                .body(String.class);
        return parse(raw);
    }

    /**
     * 便捷重载。
     */
    public DeepseekFetchResponse fetch(String url, String providerUid) {
        DeepseekFetchRequest request = new DeepseekFetchRequest();
        request.setUrl(url);
        return fetch(request, providerUid);
    }

    /**
     * 按官方文档约束校验：含 host 的 HTTP/HTTPS URL，不能携带用户名或密码，长度 ≤8192。
     * https://api-docs.deepseek.com/zh-cn/api/fetch/
     */
    static void validate(DeepseekFetchRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getUrl(), "url must not be blank");
        Assert.isTrue(request.getUrl().length() <= DeepseekFetchRequest.MAX_URL_LENGTH,
                "url must not exceed 8192 characters");
        URI uri;
        try {
            uri = URI.create(request.getUrl().trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("url is not a valid URI", e);
        }
        String scheme = uri.getScheme();
        Assert.isTrue("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme),
                "url must be an http or https URL");
        Assert.hasText(uri.getHost(), "url must include a host");
        Assert.isTrue(uri.getUserInfo() == null, "url must not contain username or password");
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize DeepSeek fetch request", e);
        }
    }

    private DeepseekFetchResponse parse(String raw) {
        try {
            return objectMapper.readValue(raw, DeepseekFetchResponse.class);
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek fetch response: {}", raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek fetch response", e);
        }
    }
}
