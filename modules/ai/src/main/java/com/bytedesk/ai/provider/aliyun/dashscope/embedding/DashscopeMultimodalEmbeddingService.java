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
 * DashScope 多模态向量（E4）：{@code POST /api/v1/services/embeddings/multimodal-embedding/multimodal-embedding}。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/multimodal-embedding-api-reference
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeMultimodalEmbeddingService {

    public static final String PATH = "/services/embeddings/multimodal-embedding/multimodal-embedding";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    public DashscopeMultimodalEmbeddingResponse embed(DashscopeMultimodalEmbeddingRequest request) {
        validate(request);
        AliyunRestClientSupport.AliyunConnection connection = support.require(
                AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(), DashScopeBaseUrlSupport::normalize);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("input", Map.of("contents", request.getContents()));
        Map<String, Object> parameters = new LinkedHashMap<>();
        putIfText(parameters, "output_type", request.getOutputType());
        putIfNonNull(parameters, "dimension", request.getDimension());
        putIfNonNull(parameters, "fps", request.getFps());
        putIfText(parameters, "instruct", request.getInstruct());
        putIfNonNull(parameters, "enable_fusion", request.getEnableFusion());
        putIfNonNull(parameters, "res_level", request.getResLevel());
        putIfNonNull(parameters, "max_video_frames", request.getMaxVideoFrames());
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
            return toResponse(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    static void validate(DashscopeMultimodalEmbeddingRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (request.getContents() == null || request.getContents().isEmpty()) {
            throw AliyunProviderException.invalid("contents must not be empty");
        }
        if (request.getContents().size() > 20) {
            throw AliyunProviderException.invalid("contents must contain at most 20 items");
        }
        for (Map<String, Object> content : request.getContents()) {
            if (content == null || content.isEmpty()) {
                throw AliyunProviderException.invalid("contents items must not be empty");
            }
        }
        if (StringUtils.hasText(request.getOutputType()) && !"dense".equals(request.getOutputType())) {
            throw AliyunProviderException.invalid("multimodal embedding only supports outputType=dense");
        }
        if (request.getDimension() != null && request.getDimension() <= 0) {
            throw AliyunProviderException.invalid("dimension must be positive");
        }
        if (request.getFps() != null && (request.getFps() < 0 || request.getFps() > 1)) {
            throw AliyunProviderException.invalid("fps must be within [0,1]");
        }
        if (request.getResLevel() != null && (request.getResLevel() < 0 || request.getResLevel() > 3)) {
            throw AliyunProviderException.invalid("resLevel must be within [0,3]");
        }
        if (request.getMaxVideoFrames() != null && (request.getMaxVideoFrames() < 1 || request.getMaxVideoFrames() > 64)) {
            throw AliyunProviderException.invalid("maxVideoFrames must be within [1,64]");
        }
    }

    static DashscopeMultimodalEmbeddingResponse toResponse(JsonNode root) {
        DashscopeMultimodalEmbeddingResponse response = new DashscopeMultimodalEmbeddingResponse();
        response.setRequestId(text(root, "request_id"));
        JsonNode output = root.get("output");
        JsonNode embeddings = output == null ? null : output.get("embeddings");
        if (embeddings != null && embeddings.isArray()) {
            List<DashscopeMultimodalEmbeddingResponse.Item> list = new ArrayList<>();
            for (JsonNode node : embeddings) {
                DashscopeMultimodalEmbeddingResponse.Item item = new DashscopeMultimodalEmbeddingResponse.Item();
                item.setIndex(node.hasNonNull("index") ? node.get("index").asInt() : null);
                item.setEmbedding(node.hasNonNull("embedding") ? AliyunHttpErrors.embeddingValue(node.get("embedding")) : null);
                item.setType(text(node, "type"));
                list.add(item);
            }
            response.setEmbeddings(list);
        }
        JsonNode usage = root.get("usage");
        if (usage != null && usage.isObject()) {
            response.setUsage(MAPPER.convertValue(usage, new TypeReference<Map<String, Object>>() {
            }));
        }
        return response;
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
