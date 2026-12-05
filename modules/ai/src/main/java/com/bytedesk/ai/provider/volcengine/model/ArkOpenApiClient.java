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
package com.bytedesk.ai.provider.volcengine.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.bytedesk.ai.provider.volcengine.model.ArkModelCatalog.OpenApiResponse;

import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎 OpenAPI（管控面）客户端骨架：HMAC-SHA256 V4 签名（仅依赖 JDK，不引入 volcengine-java-sdk-ark）
 *
 * <p>方舟的模型管理 / 推理接入点 / API Key / 批量推理等管控接口属于火山引擎 OpenAPI（{@code open.volcengineapi.com}），
 * 需要 AK/SK 签名而非方舟 API Key。官方 {@code volcengine-java-sdk-ark} 与本项目依赖冲突（见 modules/ai/pom.xml 排除项），
 * 故此处以最小签名实现预留骨架：配置 {@code spring.ai.volcengine.openapi.access-key / secret-key} 后即可调用。</p>
 *
 * <p>签名算法（火山引擎 V4）：{@code Authorization: HMAC-SHA256 Credential=AK/date/service/request, SignedHeaders=..., Signature=...}</p>
 *
 * <p>常用 Action（Version 2024-01-01，Service {@code ark}）：</p>
 * <ul>
 * <li>{@code ListEndpoints} — 推理接入点列表</li>
 * <li>{@code GetEndpoint} — 推理接入点详情</li>
 * <li>{@code ListApiKey} / {@code GetApiKey} — API Key 管理</li>
 * <li>{@code ListModels} / {@code GetModel} — 模型信息（以账号开通视角）</li>
 * <li>{@code ListBatchInferenceTasks} — 批量推理任务</li>
 * </ul>
 */
@Slf4j
public class ArkOpenApiClient {

    /** OpenAPI 域名 */
    public static final String DEFAULT_HOST = "open.volcengineapi.com";

    /** 签名服务名 */
    static final String SERVICE = "ark";

    /** 默认 Version */
    public static final String DEFAULT_VERSION = "2024-01-01";

    /** 默认 Region */
    public static final String DEFAULT_REGION = "cn-beijing";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final DateTimeFormatter DATETIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    private final RestClient restClient;

    private final String accessKey;

    private final String secretKey;

    private final ObjectMapper objectMapper;

    public ArkOpenApiClient(String accessKey, String secretKey) {
        this(accessKey, secretKey, DEFAULT_HOST);
    }

    /** 实际请求 base（含 scheme） */
    private final String baseUrl;

    /** 签名用 host 头（不含 scheme） */
    private final String signingHost;

    public ArkOpenApiClient(String accessKey, String secretKey, String host) {
        this.accessKey = StringUtils.hasText(accessKey) ? accessKey.trim() : null;
        this.secretKey = StringUtils.hasText(secretKey) ? secretKey.trim() : null;
        this.objectMapper = new ObjectMapper();
        String h = StringUtils.hasText(host) ? host.trim() : DEFAULT_HOST;
        // 本地 / 测试环境（127.0.0.1、localhost）走 http，其余走 https；已带 scheme 的原样使用
        String scheme = h.startsWith("127.0.0.1") || h.startsWith("localhost") ? "http://" : "https://";
        this.signingHost = h.startsWith("http://") ? h.substring("http://".length())
                : h.startsWith("https://") ? h.substring("https://".length()) : h;
        this.baseUrl = h.startsWith("http://") || h.startsWith("https://") ? h : scheme + h;
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /** 是否已配置 AK/SK */
    public boolean isAvailable() {
        return StringUtils.hasText(accessKey) && StringUtils.hasText(secretKey);
    }

    /**
     * 调用 OpenAPI（GET，Action 走 query）。
     *
     * @param action   Action 名，如 ListEndpoints
     * @param version  API 版本，为空取 {@link #DEFAULT_VERSION}
     * @param query    业务查询参数（可为空）
     * @return 解包后的 ResponseMetadata + Result
     */
    public OpenApiResponse get(String action, String version, Map<String, String> query) {
        requireAvailable();
        Assert.hasText(action, "action must not be blank");
        String v = StringUtils.hasText(version) ? version : DEFAULT_VERSION;
        TreeMap<String, String> params = new TreeMap<>();
        params.put("Action", action);
        params.put("Version", v);
        if (query != null) {
            query.forEach((k, val) -> {
                if (StringUtils.hasText(k) && val != null) {
                    params.put(k, val);
                }
            });
        }
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        String date = now.format(DATE_FORMAT);
        String datetime = now.format(DATETIME_FORMAT);
        String signedHeaders = "content-type;host;x-date";
        String canonicalQuery = canonicalQuery(params);
        String canonicalHeaders = "content-type:application/json\nhost:" + signingHost + "\nx-date:" + datetime + "\n";
        String canonicalRequest = "GET\n/\n" + canonicalQuery + "\n" + canonicalHeaders + "\n" + signedHeaders + "\n"
                + sha256Hex("");
        String credentialScope = date + "/" + DEFAULT_REGION + "/" + SERVICE + "/request";
        String stringToSign = "HMAC-SHA256\n" + datetime + "\n" + credentialScope + "\n" + sha256Hex(canonicalRequest);
        byte[] kDate = hmacSha256(secretKey, date);
        byte[] kRegion = hmacSha256(kDate, DEFAULT_REGION);
        byte[] kService = hmacSha256(kRegion, SERVICE);
        byte[] kSigning = hmacSha256(kService, "request");
        String signature = hex(hmacSha256(kSigning, stringToSign));
        String authorization = "HMAC-SHA256 Credential=" + accessKey + "/" + credentialScope + ", SignedHeaders="
                + signedHeaders + ", Signature=" + signature;

        String raw = restClient.get()
                .uri(uriBuilder -> {
                    params.forEach(uriBuilder::queryParam);
                    return uriBuilder.path("/").build();
                })
                .header("X-Date", datetime)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .retrieve()
                .body(String.class);
        return parse(raw);
    }

    /**
     * 调用 OpenAPI（POST，业务参数走 JSON body）。
     *
     * @param action Action 名
     * @param body  业务参数（可为空）
     */
    public OpenApiResponse post(String action, Map<String, Object> body) {
        requireAvailable();
        Assert.hasText(action, "action must not be blank");
        TreeMap<String, String> params = new TreeMap<>();
        params.put("Action", action);
        params.put("Version", DEFAULT_VERSION);
        String json = body == null || body.isEmpty() ? "{}" : toJson(body);
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        String date = now.format(DATE_FORMAT);
        String datetime = now.format(DATETIME_FORMAT);
        String signedHeaders = "content-type;host;x-date";
        String canonicalHeaders = "content-type:application/json\nhost:" + signingHost + "\nx-date:" + datetime + "\n";
        String canonicalRequest = "POST\n/\n" + canonicalQuery(params) + "\n" + canonicalHeaders + "\n" + signedHeaders
                + "\n" + sha256Hex(json);
        String credentialScope = date + "/" + DEFAULT_REGION + "/" + SERVICE + "/request";
        String stringToSign = "HMAC-SHA256\n" + datetime + "\n" + credentialScope + "\n" + sha256Hex(canonicalRequest);
        byte[] kDate = hmacSha256(secretKey, date);
        byte[] kRegion = hmacSha256(kDate, DEFAULT_REGION);
        byte[] kService = hmacSha256(kRegion, SERVICE);
        byte[] kSigning = hmacSha256(kService, "request");
        String signature = hex(hmacSha256(kSigning, stringToSign));
        String authorization = "HMAC-SHA256 Credential=" + accessKey + "/" + credentialScope + ", SignedHeaders="
                + signedHeaders + ", Signature=" + signature;

        String raw = restClient.post()
                .uri(uriBuilder -> {
                    params.forEach(uriBuilder::queryParam);
                    return uriBuilder.path("/").build();
                })
                .header("X-Date", datetime)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .body(json)
                .retrieve()
                .body(String.class);
        return parse(raw);
    }

    // =====================================================================================
    // 签名辅助
    // =====================================================================================

    private void requireAvailable() {
        Assert.state(isAvailable(),
                "Volcengine OpenAPI access-key / secret-key are not configured (spring.ai.volcengine.openapi.*)");
    }

    private OpenApiResponse parse(String raw) {
        Assert.hasText(raw, "empty OpenAPI response");
        try {
            return objectMapper.readValue(raw, new TypeReference<OpenApiResponse>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse volcengine OpenAPI response", e);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to serialize OpenAPI body", e);
        }
    }

    /** 规范化 query string：按 key 排序、RFC 3986 编码、{k=v} 以 & 连接 */
    static String canonicalQuery(TreeMap<String, String> params) {
        StringBuilder sb = new StringBuilder();
        params.forEach((k, v) -> {
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(encode(k)).append('=').append(encode(v));
        });
        return sb.toString();
    }

    static String encode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] hmacSha256(String key, String data) {
        return hmacSha256(key.getBytes(StandardCharsets.UTF_8), data);
    }

    static byte[] hmacSha256(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
