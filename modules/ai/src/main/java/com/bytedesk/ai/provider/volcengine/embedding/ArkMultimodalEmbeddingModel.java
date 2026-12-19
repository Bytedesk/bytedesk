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
package com.bytedesk.ai.provider.volcengine.embedding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.bytedesk.ai.embedding.EmbeddingVectors;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 火山方舟多模态向量的 {@link MultimodalEmbeddingModel} 实现（规划 §4.3）。
 *
 * <p>方舟 {@code /embeddings/multimodal} 把一次请求的所有输入融合为一个向量，因此文本批量
 * 必须逐条独立请求，才能保持与输入顺序/数量一致；图片同样单对象调用（Base64 data URI）。
 * 不自动重试上游付费请求。</p>
 *
 * https://console.volcengine.com/ark/region:cn-beijing/docs/vectorization
 */
public class ArkMultimodalEmbeddingModel implements MultimodalEmbeddingModel {

    static final String MULTIMODAL_EMBEDDINGS_PATH = ArkEmbeddingService.MULTIMODAL_EMBEDDINGS_PATH;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String PROVIDER = "volcengine";

    private final RestClient restClient;

    private final String model;

    private final int dimensions;

    private final VectorSpaceId vectorSpaceId;

    public ArkMultimodalEmbeddingModel(String baseUrl, String apiKey, String model, int dimensions,
            RestClient.Builder restClientBuilder) {
        Assert.hasText(apiKey, "apiKey must not be blank");
        Assert.hasText(model, "model must not be blank");
        Assert.isTrue(dimensions > 0, "dimensions must be positive");
        this.model = model;
        this.dimensions = dimensions;
        this.vectorSpaceId = new VectorSpaceId(PROVIDER, model, dimensions, "ark-multimodal-v1");
        this.restClient = restClientBuilder.clone()
                .baseUrl(ArkEmbeddingService.normalizeBaseUrl(baseUrl))
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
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
        List<Embedding> embeddings = new java.util.ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            String text = texts.get(i);
            Assert.hasText(text, "texts[" + i + "] must not be blank");
            embeddings.add(new Embedding(embedSingle(ArkMultimodalEmbeddingRequest.InputItem.ofText(text)), i));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    @Override
    public float[] embedImage(ImageInput input) {
        Assert.notNull(input, "image input must not be null");
        ArkMultimodalEmbeddingRequest.InputItem item = ArkMultimodalEmbeddingRequest.InputItem
                .ofImageUrl(toDataUri(input));
        return embedSingle(item);
    }

    private float[] embedSingle(ArkMultimodalEmbeddingRequest.InputItem item) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("input", List.of(item));
        body.put("encoding_format", ArkMultimodalEmbeddingRequest.ENCODING_FORMAT_FLOAT);
        body.put("dimensions", dimensions);

        String raw;
        try {
            raw = restClient.post()
                    .uri(uriBuilder -> uriBuilder.path(MULTIMODAL_EMBEDDINGS_PATH).build())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new IllegalStateException("Volcengine returned HTTP " + e.getStatusCode().value()
                    + " for multimodal embedding");
        } catch (RestClientException e) {
            throw new IllegalStateException("Volcengine multimodal embedding request failed", e);
        }
        try {
            JsonNode root = MAPPER.readTree(raw);
            return EmbeddingVectors.requireValid(root.path("data").path("embedding"), dimensions, "Volcengine");
        } catch (InvalidVectorException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Volcengine multimodal response could not be parsed", e);
        }
    }

    static String toDataUri(ImageInput input) {
        return "data:" + input.mimeType().toString() + ";base64,"
                + java.util.Base64.getEncoder().encodeToString(input.data());
    }
}
