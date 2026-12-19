/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the License.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.embedding;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.embedding.EmbeddingVectors;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModel;
import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * DashScope 多模态向量的 {@link MultimodalEmbeddingModel} 实现（规划 §4.3）。
 *
 * <p>文本：{@code contents=[{text}...]}，{@code enable_fusion=false}，响应 {@code embeddings[].index}
 * 用于还原输入顺序；数量不符即拒绝。图片：以 Base64 data URI 单对象调用，不传任意 URL。
 * 不自动重试上游付费请求。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/multimodal-embedding-api-reference
 */
public class DashScopeMultimodalEmbeddingModel implements MultimodalEmbeddingModel {

    public static final String PATH = DashscopeMultimodalEmbeddingService.PATH;

    /** 官方单请求 contents 上限。 */
    public static final int MAX_CONTENTS_PER_REQUEST = 20;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String PROVIDER = "dashscope";

    private final RestClient restClient;

    private final String model;

    private final int dimensions;

    private final VectorSpaceId vectorSpaceId;

    public DashScopeMultimodalEmbeddingModel(String baseUrl, String apiKey, String model, int dimensions,
            RestClient.Builder restClientBuilder) {
        Assert.hasText(apiKey, "apiKey must not be blank");
        Assert.hasText(model, "model must not be blank");
        Assert.isTrue(dimensions > 0, "dimensions must be positive");
        this.model = model;
        this.dimensions = dimensions;
        this.vectorSpaceId = new VectorSpaceId(PROVIDER, model, dimensions, "dashscope-multimodal-v1");
        this.restClient = restClientBuilder.clone()
                .baseUrl(DashScopeBaseUrlSupport.normalize(baseUrl))
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public VectorSpaceId vectorSpaceId() {
        return vectorSpaceId;
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        Assert.notNull(request, "request must not be null");
        List<String> texts = request.getInstructions();
        Assert.notEmpty(texts, "texts must not be empty");
        Assert.isTrue(texts.size() <= MAX_CONTENTS_PER_REQUEST, "at most " + MAX_CONTENTS_PER_REQUEST
                + " texts per request; split with a BatchingStrategy");

        List<Map<String, Object>> contents = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            String text = texts.get(i);
            Assert.notNull(text, "texts[" + i + "] must not be null");
            contents.add(Map.of("text", text));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("input", Map.of("contents", contents));
        body.put("parameters", Map.of("dimension", dimensions, "enable_fusion", false));

        JsonNode root = post(body);
        JsonNode embeddings = root.path("output").path("embeddings");
        if (!embeddings.isArray() || embeddings.size() != texts.size()) {
            throw new InvalidVectorException("DashScope returned " + (embeddings.isArray() ? embeddings.size() : 0)
                    + " embeddings for " + texts.size() + " inputs");
        }
        // 按上游 index 还原输入顺序，缺失/重复 index 视为异常响应
        Embedding[] ordered = new Embedding[texts.size()];
        boolean[] seen = new boolean[texts.size()];
        for (JsonNode node : embeddings) {
            int index = node.path("index").asInt(-1);
            if (index < 0 || index >= texts.size() || seen[index]) {
                throw new InvalidVectorException("DashScope returned an invalid embedding index " + index);
            }
            seen[index] = true;
            ordered[index] = new Embedding(
                    EmbeddingVectors.requireValid(node.path("embedding"), dimensions, "DashScope"), index);
        }
        return new EmbeddingResponse(List.of(ordered));
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    @Override
    public float[] embedImage(ImageInput input) {
        Assert.notNull(input, "image input must not be null");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("input", Map.of("contents", List.of(Map.of("image", toDataUri(input)))));
        body.put("parameters", Map.of("dimension", dimensions, "enable_fusion", false));
        JsonNode root = post(body);
        JsonNode embeddings = root.path("output").path("embeddings");
        if (!embeddings.isArray() || embeddings.size() != 1) {
            throw new InvalidVectorException("DashScope must return exactly one image embedding");
        }
        return EmbeddingVectors.requireValid(embeddings.get(0).path("embedding"), dimensions, "DashScope");
    }

    private JsonNode post(Map<String, Object> body) {
        String raw = restClient.post()
                .uri(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange((httpRequest, httpResponse) -> {
                    AliyunHttpErrors.throwIfError(httpResponse);
                    return new String(httpResponse.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                });
        try {
            return MAPPER.readTree(raw);
        } catch (Exception e) {
            throw new IllegalStateException("DashScope multimodal response could not be parsed", e);
        }
    }

    /** 仅 Base64 data URI；私有媒体以授权读取后的字节传入，不暴露可被上游拉取的 URL。 */
    static String toDataUri(ImageInput input) {
        return "data:" + input.mimeType().toString() + ";base64,"
                + java.util.Base64.getEncoder().encodeToString(input.data());
    }
}
