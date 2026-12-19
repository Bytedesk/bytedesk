package com.bytedesk.ai.embedding;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.embedding.MultimodalEmbeddingModel.ImageInput;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModel.InvalidVectorException;
import com.bytedesk.ai.embedding.MultimodalEmbeddingModel.VectorSpaceId;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashScopeMultimodalEmbeddingModel;
import com.bytedesk.ai.provider.volcengine.embedding.ArkMultimodalEmbeddingModel;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/** 规划 §4.3 契约：数量/顺序/格式/有限值/维度，以及图片 Base64 传输。 */
class MultimodalEmbeddingModelTest {

    private static final int DIMENSIONS = 3;

    private MockWebServer server;

    private String baseUrl;

    private final RestClient.Builder builder = RestClient.builder();

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    // ───────────────────────── DashScope ─────────────────────────

    @Test
    void dashscopeRestoresInputOrderFromIndexAndSendsFusionDisabled() throws Exception {
        baseUrl = server.url("/api/v1").toString();
        server.enqueue(json("""
                {"output":{"embeddings":[{"index":1,"embedding":[0.3,0.4,0.5],"type":"text"},
                                          {"index":0,"embedding":[0.1,0.2,0.3],"type":"text"}]},"request_id":"r"}
                """));
        DashScopeMultimodalEmbeddingModel model =
                new DashScopeMultimodalEmbeddingModel(baseUrl, "k", "vision", DIMENSIONS, builder);

        List<float[]> vectors = model.embed(List.of("a", "b"));

        assertArrayEquals(new float[] { 0.1f, 0.2f, 0.3f }, vectors.get(0));
        assertArrayEquals(new float[] { 0.3f, 0.4f, 0.5f }, vectors.get(1));
        RecordedRequest request = server.takeRequest();
        assertEquals("/api/v1/services/embeddings/multimodal-embedding/multimodal-embedding",
                request.getUrl().encodedPath());
        assertEquals("Bearer k", request.getHeaders().get("Authorization"));
        var body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(request.getBody().utf8());
        assertEquals(2, body.at("/input/contents").size());
        assertFalse(body.at("/parameters/enable_fusion").asBoolean(true));
        assertEquals(DIMENSIONS, body.at("/parameters/dimension").asInt());
    }

    @Test
    void dashscopeRejectsCountMismatchDuplicateIndexAndNonFinite() {
        baseUrl = server.url("/api/v1").toString();
        DashScopeMultimodalEmbeddingModel model =
                new DashScopeMultimodalEmbeddingModel(baseUrl, "k", "vision", DIMENSIONS, builder);

        server.enqueue(json("""
                {"output":{"embeddings":[{"index":0,"embedding":[0.1,0.2,0.3]}]}}
                """));
        assertThrows(InvalidVectorException.class, () -> model.embed(List.of("a", "b")));

        server.enqueue(json("""
                {"output":{"embeddings":[{"index":0,"embedding":[0.1,0.2,0.3]},
                                          {"index":0,"embedding":[0.1,0.2,0.3]}]}}
                """));
        assertThrows(InvalidVectorException.class, () -> model.embed(List.of("a", "b")));

        server.enqueue(json("""
                {"output":{"embeddings":[{"index":0,"embedding":[1e100,0.2,0.3]}]}}
                """));
        assertThrows(InvalidVectorException.class, () -> model.embed("a"));
    }

    @Test
    void dashscopeImageIsSentAsBase64DataUri() throws Exception {
        baseUrl = server.url("/api/v1").toString();
        server.enqueue(json("""
                {"output":{"embeddings":[{"index":0,"embedding":[0.1,0.2,0.3],"type":"image"}]}}
                """));
        DashScopeMultimodalEmbeddingModel model =
                new DashScopeMultimodalEmbeddingModel(baseUrl, "k", "vision", DIMENSIONS, builder);

        float[] vector = model.embedImage(ImageInput.of("image/png", new byte[] { 1, 2, 3 }));

        assertArrayEquals(new float[] { 0.1f, 0.2f, 0.3f }, vector);
        RecordedRequest request = server.takeRequest();
        var body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(request.getBody().utf8());
        String image = body.at("/input/contents/0/image").asText();
        assertTrue(image.startsWith("data:image/png;base64,"));
        assertEquals("AQID", image.substring("data:image/png;base64,".length()));
    }

    // ───────────────────────── Volcengine ─────────────────────────

    @Test
    void volcengineEmbedsTextsIndividuallyInInputOrder() throws Exception {
        baseUrl = server.url("/api/v3").toString();
        server.enqueue(json("{\"data\":{\"embedding\":[0.1,0.2,0.3]}}"));
        server.enqueue(json("{\"data\":{\"embedding\":[0.4,0.5,0.6]}}"));
        ArkMultimodalEmbeddingModel model =
                new ArkMultimodalEmbeddingModel(baseUrl, "k", "vision", DIMENSIONS, builder);

        List<float[]> vectors = model.embed(List.of("a", "b"));

        assertEquals(2, vectors.size());
        assertArrayEquals(new float[] { 0.4f, 0.5f, 0.6f }, vectors.get(1));
        assertEquals(2, server.getRequestCount());
        RecordedRequest first = server.takeRequest();
        assertEquals("/api/v3/embeddings/multimodal", first.getUrl().encodedPath());
        assertEquals("Bearer k", first.getHeaders().get("Authorization"));
        var body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(first.getBody().utf8());
        assertEquals("a", body.at("/input/0/text").asText());
        assertEquals("text", body.at("/input/0/type").asText());
        assertEquals(DIMENSIONS, body.at("/dimensions").asInt());
    }

    @Test
    void volcengineRejectsDimensionMismatchAndHidesErrorBody() {
        baseUrl = server.url("/api/v3").toString();
        ArkMultimodalEmbeddingModel model =
                new ArkMultimodalEmbeddingModel(baseUrl, "k", "vision", DIMENSIONS, builder);

        server.enqueue(json("{\"data\":{\"embedding\":[0.1,0.2]}}"));
        assertThrows(InvalidVectorException.class, () -> model.embed("a"));

        server.enqueue(new MockResponse.Builder().code(401).body("k rejected").build());
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> model.embed("a"));
        assertEquals("Volcengine returned HTTP 401 for multimodal embedding", error.getMessage());
    }

    @Test
    void volcengineImageIsSentAsBase64DataUri() throws Exception {
        baseUrl = server.url("/api/v3").toString();
        server.enqueue(json("{\"data\":{\"embedding\":[0.1,0.2,0.3]}}"));
        ArkMultimodalEmbeddingModel model =
                new ArkMultimodalEmbeddingModel(baseUrl, "k", "vision", DIMENSIONS, builder);

        model.embedImage(ImageInput.of("image/jpeg", new byte[] { 9 }));

        RecordedRequest request = server.takeRequest();
        var body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(request.getBody().utf8());
        assertEquals("image_url", body.at("/input/0/type").asText());
        assertEquals("data:image/jpeg;base64,CQ==", body.at("/input/0/image_url/url").asText());
    }

    // ───────────────────────── shared contract ─────────────────────────

    @Test
    void imageTextQueryIsExplicitlyUnsupportedUntilVerified() {
        baseUrl = server.url("/api/v3").toString();
        ArkMultimodalEmbeddingModel model =
                new ArkMultimodalEmbeddingModel(baseUrl, "k", "vision", DIMENSIONS, builder);
        assertFalse(model.supportsImageTextQuery());
        assertThrows(UnsupportedOperationException.class,
                () -> model.embedImageQuery(ImageInput.of("image/png", new byte[] { 1 }), "q"));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void vectorSpaceIdDistinguishesProvidersAndRequiresPositiveDimensions() {
        baseUrl = server.url("/api/v3").toString();
        ArkMultimodalEmbeddingModel ark = new ArkMultimodalEmbeddingModel(baseUrl, "k", "vision", DIMENSIONS, builder);
        DashScopeMultimodalEmbeddingModel dashscope =
                new DashScopeMultimodalEmbeddingModel(server.url("/api/v1").toString(), "k", "vision", DIMENSIONS, builder);

        assertEquals(new VectorSpaceId("volcengine", "vision", DIMENSIONS, "ark-multimodal-v1"), ark.vectorSpaceId());
        assertEquals(new VectorSpaceId("dashscope", "vision", DIMENSIONS, "dashscope-multimodal-v1"),
                dashscope.vectorSpaceId());
        assertTrue(!ark.vectorSpaceId().equals(dashscope.vectorSpaceId()));
        assertThrows(IllegalArgumentException.class,
                () -> new ArkMultimodalEmbeddingModel(baseUrl, "k", "vision", 0, builder));
    }

    private static MockResponse json(String body) {
        return new MockResponse.Builder().setHeader("Content-Type", "application/json").body(body).build();
    }
}
