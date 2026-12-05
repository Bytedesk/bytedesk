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
package com.bytedesk.ai.provider.aliyun.dashscope.embedding;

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
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DashScope 原生文本向量（E1）：{@code POST /api/v1/services/embeddings/text-embedding/text-embedding}。
 *
 * <p>上游请求体为 {@code {"model","input":{"texts":[...]}, "parameters":{...}}}，响应为
 * {@code {"output":{"embeddings":[...]},"usage":{...},"request_id":"..."}}。本类负责 DTO 与上游结构的
 * 双向映射；embedding 字段可能是 float 数组或 base64 字符串，原样透传不解码。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-embedding-synchronous-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeTextEmbeddingService {

    public static final String PATH = "/services/embeddings/text-embedding/text-embedding";

    private static final List<String> OUTPUT_TYPES = List.of("dense", "sparse", "dense&sparse");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    public DashscopeTextEmbeddingResponse embed(DashscopeTextEmbeddingRequest request) {
        validate(request);
        AliyunRestClientSupport.AliyunConnection connection = support.require(
                AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(), DashScopeBaseUrlSupport::normalize);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("input", Map.of("texts", request.getInput()));
        Map<String, Object> parameters = new LinkedHashMap<>();
        putIfText(parameters, "text_type", request.getTextType());
        putIfNonNull(parameters, "dimension", request.getDimension());
        putIfText(parameters, "output_type", request.getOutputType());
        putIfText(parameters, "instruct", request.getInstruct());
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
                        return new String(httpResponse.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    });
            return toResponse(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    static void validate(DashscopeTextEmbeddingRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (request.getInput() == null || request.getInput().isEmpty()) {
            throw AliyunProviderException.invalid("input must not be empty");
        }
        if (request.getInput().size() > 25) {
            throw AliyunProviderException.invalid("input must contain at most 25 texts");
        }
        for (String text : request.getInput()) {
            if (!StringUtils.hasText(text)) {
                throw AliyunProviderException.invalid("input texts must not be blank");
            }
        }
        if (StringUtils.hasText(request.getOutputType()) && !OUTPUT_TYPES.contains(request.getOutputType())) {
            throw AliyunProviderException.invalid("outputType must be one of " + OUTPUT_TYPES);
        }
        if (request.getDimension() != null && request.getDimension() <= 0) {
            throw AliyunProviderException.invalid("dimension must be positive");
        }
    }

    static DashscopeTextEmbeddingResponse toResponse(JsonNode root) {
        DashscopeTextEmbeddingResponse response = new DashscopeTextEmbeddingResponse();
        response.setRequestId(text(root, "request_id"));
        JsonNode output = root.get("output");
        JsonNode embeddings = output == null ? null : output.get("embeddings");
        if (embeddings != null && embeddings.isArray()) {
            List<DashscopeTextEmbeddingResponse.Embedding> list = new ArrayList<>();
            for (JsonNode node : embeddings) {
                DashscopeTextEmbeddingResponse.Embedding item = new DashscopeTextEmbeddingResponse.Embedding();
                item.setIndex(node.hasNonNull("index") ? node.get("index").asInt() : null);
                item.setEmbedding(node.hasNonNull("embedding") ? AliyunHttpErrors.embeddingValue(node.get("embedding")) : null);
                JsonNode sparse = node.get("sparse_embedding");
                if (sparse != null && sparse.isArray() && sparse.size() > 0) {
                    List<DashscopeTextEmbeddingResponse.Embedding.SparseEmbedding> sparseList = new ArrayList<>();
                    for (JsonNode s : sparse) {
                        DashscopeTextEmbeddingResponse.Embedding.SparseEmbedding se = new DashscopeTextEmbeddingResponse.Embedding.SparseEmbedding();
                        se.setIndex(s.hasNonNull("index") ? s.get("index").asInt() : null);
                        se.setValue(toFloatList(s.get("value")));
                        se.setIndices(toIntList(s.get("indices")));
                        sparseList.add(se);
                    }
                    item.setSparseEmbedding(sparseList);
                }
                list.add(item);
            }
            response.setEmbeddings(list);
        }
        JsonNode usage = root.get("usage");
        if (usage != null && usage.isObject()) {
            response.setUsage(MAPPER.convertValue(usage, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
            }));
        }
        return response;
    }

    private static List<Float> toFloatList(JsonNode node) {
        if (node == null || !node.isArray()) {
            return null;
        }
        List<Float> list = new ArrayList<>();
        for (JsonNode n : node) {
            list.add(n.floatValue());
        }
        return list;
    }

    private static List<Integer> toIntList(JsonNode node) {
        if (node == null || !node.isArray()) {
            return null;
        }
        List<Integer> list = new ArrayList<>();
        for (JsonNode n : node) {
            list.add(n.asInt());
        }
        return list;
    }

    private static String text(JsonNode node, String field) {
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
