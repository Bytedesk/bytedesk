/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 百炼扩展接口共用的上游错误解析与 RestClient 状态处理（规划 D8）。
 *
 * <p>上游错误体可能是 {@code {"code":"InvalidParameter","message":"...","request_id":"..."}}（DashScope 原生）
 * 或 {@code {"error":{"code":"...","message":"...","request_id":"..."}}}（OpenAI 兼容）。本类统一抽取
 * {@code code / message / request_id}，构造 {@link AliyunProviderException}，Controller 据此映射 HTTP 状态。</p>
 */
@Slf4j
public final class AliyunHttpErrors {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 错误体读取上限，防止异常上游返回超大 body。 */
    private static final int MAX_ERROR_BODY_BYTES = 64 * 1024;

    private AliyunHttpErrors() {
    }

    /**
     * 供 {@link RestClient} 使用：非 2xx 时抛出 {@link AliyunProviderException}。
     */
    public static void throwIfError(ClientHttpResponse response) {
        try {
            HttpStatusCode status = response.getStatusCode();
            if (!status.isError()) {
                return;
            }
            throw parse(status, readBody(response));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    /**
     * 解析上游错误体为 {@link AliyunProviderException}。
     */
    public static AliyunProviderException parse(HttpStatusCode status, String body) {
        String code = null;
        String message = null;
        String requestId = null;
        if (body != null && !body.isBlank()) {
            try {
                JsonNode root = MAPPER.readTree(body);
                JsonNode error = root == null ? null : root.get("error");
                JsonNode source = error != null && error.isObject() ? error : root;
                code = text(source, "code");
                message = text(source, "message");
                requestId = firstNonNull(text(source, "request_id"), text(root, "request_id"));
                if (message == null && code != null) {
                    message = code;
                }
            } catch (Exception e) {
                log.debug("Could not parse upstream error body", e);
            }
        }
        if (message == null) {
            message = "Upstream returned HTTP " + status.value();
        }
        String full = requestId == null ? message : message + " (request_id=" + requestId + ")";
        AliyunProviderException.Kind kind = status.is5xxServerError()
                ? AliyunProviderException.Kind.UPSTREAM_SERVER
                : AliyunProviderException.Kind.UPSTREAM_CLIENT;
        return new AliyunProviderException(kind, full, status.value(), code, requestId);
    }

    /**
     * 把 {@link org.springframework.web.client.RestClientResponseException}（RestClient 默认抛出）转换为本模块异常。
     */
    public static AliyunProviderException fromRestClient(Exception e) {
        if (e instanceof AliyunProviderException already) {
            return already;
        }
        // exchange() 回调里抛出的异常会被 RestClient 包装为 RestClientException(cause)；逐层解包
        Throwable cursor = e;
        for (int depth = 0; depth < 5 && cursor != null; depth++) {
            if (cursor instanceof AliyunProviderException already) {
                return already;
            }
            cursor = cursor.getCause();
        }
        if (e instanceof org.springframework.web.client.RestClientResponseException response) {
            String body = response.getResponseBodyAsString();
            return parse(HttpStatusCode.valueOf(response.getStatusCode().value()), body);
        }
        if (e instanceof org.springframework.web.client.ResourceAccessException) {
            return new AliyunProviderException(AliyunProviderException.Kind.UPSTREAM_SERVER,
                    "Upstream connection failed: " + e.getMessage(), e);
        }
        return new AliyunProviderException(AliyunProviderException.Kind.UPSTREAM_SERVER,
                "Upstream call failed: " + e.getMessage(), e);
    }

    /**
     * 把上游 embedding 节点转为可安全再序列化的 Java 值：文本 → String（裸字符串，不带引号），
     * 数组 → List&lt;Double&gt;，其他（对象 / null）原样返回 JsonNode。
     */
    public static Object embeddingValue(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isArray()) {
            java.util.List<Double> list = new java.util.ArrayList<>(node.size());
            for (JsonNode item : node) {
                list.add(item.isNull() ? null : item.asDouble());
            }
            return list;
        }
        return node;
    }

    public static String readBody(ClientHttpResponse response) {
        try {
            byte[] bytes = response.getBody().readNBytes(MAX_ERROR_BODY_BYTES);
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }
}
