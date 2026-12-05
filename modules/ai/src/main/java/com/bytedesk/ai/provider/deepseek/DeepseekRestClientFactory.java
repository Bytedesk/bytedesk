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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/**
 * DeepSeek {@link RestClient} 工厂。
 *
 * <p>
 * 按 {@code (baseUrl, apiKey)} 缓存客户端，避免每个请求重复构建；缓存 key 使用 api-key 的 SHA-256，
 * 不在内存 map 的 key 中持有明文。复用 {@link AcceptEncodingIdentityRestClientCustomizer}：
 * DeepSeek 对 gzip 响应的 SSE 处理有问题，项目已为该 host 强制 {@code Accept-Encoding: identity}。
 * </p>
 * <p>
 * 统一在此处解析上游错误体（OpenAI 兼容 {@code {error:{message,type,param,code}}}），
 * 非 2xx 一律抛 {@link DeepseekApiException}，各 Service 不再重复处理。
 * </p>
 */
@Component
@RequiredArgsConstructor
public class DeepseekRestClientFactory {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final RestClient.Builder restClientBuilder;

    private final AcceptEncodingIdentityRestClientCustomizer acceptEncodingIdentityRestClientCustomizer;

    private final Map<String, RestClient> cache = new ConcurrentHashMap<>();

    /**
     * 按 {@code (baseUrl, apiKey)} 返回（缓存的）客户端：克隆 Spring Boot 自动配置的
     * {@link RestClient.Builder}，保留其 request factory（Jetty / JDK 等）与全局拦截器，
     * 只追加 DeepSeek 的 baseUrl / 鉴权 / 错误处理。
     *
     * <p>
     * 读取超时统一取 {@code spring.ai.deepseek.read-timeout}（默认 180 s，覆盖 OCR 等最慢接口），
     * 不按请求重建 request factory —— 重建会丢弃容器注入的 factory 与拦截器，且无法在单测中 mock。
     * </p>
     */
    public RestClient create(DeepseekCredentials credentials) {
        return cache.computeIfAbsent(
                cacheKey(credentials.baseUrl(), credentials.apiKey()),
                k -> build(credentials));
    }

    /**
     * 全局配置发生变化（如运行时刷新 api-key）时清空缓存。
     */
    public void clearCache() {
        cache.clear();
    }

    private RestClient build(DeepseekCredentials credentials) {
        RestClient.Builder builder = restClientBuilder.clone();
        acceptEncodingIdentityRestClientCustomizer.customizeForBaseUrl(builder, credentials.baseUrl());
        return builder
                .baseUrl(credentials.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + credentials.apiKey())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                // 不用 HttpStatusCode::isError：@NullMarked 下方法引用会触发 Null type safety 警告
                .defaultStatusHandler(status -> status != null && status.isError(), (request, response) -> {
                    throw toApiException(response);
                })
                .build();
    }

    /**
     * 解析上游错误体为 {@link DeepseekApiException}；非 JSON 错误体时退化为原始文本。
     */
    static DeepseekApiException toApiException(org.springframework.http.client.ClientHttpResponse response) {
        int status;
        try {
            status = response.getStatusCode().value();
        } catch (Exception e) {
            status = 500;
        }
        String body;
        try {
            body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            body = "";
        }
        return toApiException(status, body);
    }

    /**
     * 将已读取的错误体解析为 {@link DeepseekApiException}（供 2xx 但返回 JSON 错误体的接口使用，如 TTS）。
     *
     * @param status 作为异常状态码
     * @param body   上游响应体文本
     */
    public static DeepseekApiException toApiException(int status, String body) {
        String message = "DeepSeek API error (HTTP " + status + ")";
        String type = null;
        String code = null;
        if (body != null && !body.isBlank()) {
            try {
                JsonNode root = MAPPER.readTree(body);
                JsonNode error = root.has("error") ? root.get("error") : root;
                if (error.hasNonNull("message")) {
                    message = error.get("message").asText();
                } else if (error.hasNonNull("msg")) {
                    message = error.get("msg").asText();
                }
                if (error.hasNonNull("type")) {
                    type = error.get("type").asText();
                }
                if (error.hasNonNull("code")) {
                    code = error.get("code").asText();
                }
            } catch (Exception e) {
                message = body.length() > 500 ? body.substring(0, 500) + "..." : body;
            }
        }
        return new DeepseekApiException(status, message, type, code);
    }

    private static String cacheKey(String baseUrl, String apiKey) {
        return baseUrl + "|" + sha256(apiKey);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(
                    Objects.requireNonNullElse(value, "").getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /**
     * 将 {@link RestClientException} 还原为 {@link DeepseekApiException}（状态处理器已抛出时直接透出）。
     */
    public static DeepseekApiException unwrap(Exception e) {
        Throwable current = e;
        while (current != null) {
            if (current instanceof DeepseekApiException apiException) {
                return apiException;
            }
            current = current.getCause();
        }
        return new DeepseekApiException(500, e.getMessage());
    }
}
