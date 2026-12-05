/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.rerank;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DashScope 原生文本重排（E5）：{@code POST /api/v1/services/rerank/text-rerank/text-rerank}。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-rerank-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeRerankService {

    public static final String PATH = "/services/rerank/text-rerank/text-rerank";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    public DashscopeRerankResponse rerank(DashscopeRerankRequest request) {
        validate(request);
        AliyunRestClientSupport.AliyunConnection connection = support.require(
                AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(), DashScopeBaseUrlSupport::normalize);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("input", Map.of("query", request.getQuery(), "documents", request.getDocuments()));
        Map<String, Object> parameters = new LinkedHashMap<>();
        putIfNonNull(parameters, "top_n", request.getTopN());
        putIfNonNull(parameters, "return_documents", request.getReturnDocuments());
        putIfText(parameters, "instruct", request.getInstruct());
        putIfNonNull(parameters, "fps", request.getFps());
        if (!parameters.isEmpty()) {
            body.put("parameters", parameters);
        }
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toResponse(MAPPER.readTree(raw), true);
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    static void validate(DashscopeRerankRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (request.getQuery() == null || (request.getQuery() instanceof String s && !StringUtils.hasText(s))) {
            throw AliyunProviderException.invalid("query must not be blank");
        }
        if (request.getDocuments() == null || request.getDocuments().isEmpty()) {
            throw AliyunProviderException.invalid("documents must not be empty");
        }
        if (request.getDocuments().size() > 500) {
            throw AliyunProviderException.invalid("documents must contain at most 500 items");
        }
        if (request.getTopN() != null && (request.getTopN() < 1 || request.getTopN() > request.getDocuments().size())) {
            throw AliyunProviderException.invalid("topN must be within [1, documents.size]");
        }
        if (request.getFps() != null && (request.getFps() < 0 || request.getFps() > 1)) {
            throw AliyunProviderException.invalid("fps must be within [0,1]");
        }
    }

    /**
     * 解析响应。原生协议 {@code output.results[]}；OpenAI 兼容协议顶层 {@code results[]}。
     */
    public static DashscopeRerankResponse toResponse(JsonNode root, boolean nativeProtocol) {
        DashscopeRerankResponse response = new DashscopeRerankResponse();
        response.setRequestId(text(root, "request_id"));
        JsonNode results = nativeProtocol ? root.path("output").get("results") : root.get("results");
        if (results != null && results.isArray()) {
            List<DashscopeRerankResponse.Result> list = new ArrayList<>();
            for (JsonNode node : results) {
                DashscopeRerankResponse.Result item = new DashscopeRerankResponse.Result();
                item.setIndex(node.hasNonNull("index") ? node.get("index").asInt() : null);
                item.setRelevanceScore(node.hasNonNull("relevance_score") ? node.get("relevance_score").asDouble() : null);
                item.setDocument(node.hasNonNull("document") ? AliyunHttpErrors.embeddingValue(node.get("document")) : null);
                list.add(item);
            }
            response.setResults(list);
        }
        JsonNode usage = root.get("usage");
        if (usage != null && usage.isObject()) {
            response.setUsage(MAPPER.convertValue(usage, new TypeReference<Map<String, Object>>() {
            }));
        }
        return response;
    }

    static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static void putIfText(Map<String, Object> map, String key, String value) {
        if (StringUtils.hasText(value)) {
            map.put(key, value);
        }
    }

    private static void putIfNonNull(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }
}
