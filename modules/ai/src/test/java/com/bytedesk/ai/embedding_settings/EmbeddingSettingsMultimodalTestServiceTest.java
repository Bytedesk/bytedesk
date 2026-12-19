package com.bytedesk.ai.embedding_settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.embedding.MultimodalEmbeddingModelFactory;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/** 配置测试：使用所选行的凭据/端点/模型，经统一工厂调用；失败关闭，不回显错误体。 */
class EmbeddingSettingsMultimodalTestServiceTest {

    private MockWebServer server;

    private EmbeddingSettingsMultimodalTestService service;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        service = new EmbeddingSettingsMultimodalTestService(
                new MultimodalEmbeddingModelFactory(RestClient.builder(), new MockEnvironment()));
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    @Test
    void testUsesSelectedSettingsAndReturnsActualDimensions() throws Exception {
        server.enqueue(json("""
                {"output":{"embeddings":[{"index":0,"embedding":[0.1,0.2,0.3],"type":"text"}]}}
                """));
        EmbeddingSettingsEntity settings = settings("dashscope", server.url("/api/v1").toString());

        assertEquals(3, service.test(settings));

        RecordedRequest request = server.takeRequest();
        assertEquals("/api/v1/services/embeddings/multimodal-embedding/multimodal-embedding",
                request.getUrl().encodedPath());
        assertEquals("Bearer test-key", request.getHeaders().get("Authorization"));
        var body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(request.getBody().utf8());
        assertEquals("vision-model", body.path("model").asText());
        assertEquals("embedding connectivity test", body.at("/input/contents/0/text").asText());
    }

    @Test
    void testRejectsMismatchedDimensions() {
        server.enqueue(json("{\"data\":{\"embedding\":[0.1,0.2]}}"));
        EmbeddingSettingsEntity settings = settings("volcengine", server.url("/api/v3").toString());

        assertThrows(IllegalStateException.class, () -> service.test(settings));
    }

    @Test
    void providerErrorsDoNotExposeResponseBody() {
        server.enqueue(new MockResponse.Builder().code(401).body("test-key rejected").build());
        EmbeddingSettingsEntity settings = settings("volcengine", server.url("/api/v3").toString());

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.test(settings));

        assertEquals("Volcengine returned HTTP 401 for multimodal embedding", error.getMessage());
    }

    @Test
    void disabledSettingsFailClosed() {
        EmbeddingSettingsEntity settings = settings("volcengine", server.url("/api/v3").toString());
        settings.setEnabled(false);

        assertThrows(IllegalStateException.class, () -> service.test(settings));
        assertEquals(0, server.getRequestCount());
    }

    private EmbeddingSettingsEntity settings(String provider, String baseUrl) {
        return EmbeddingSettingsEntity.builder()
                .type(EmbeddingSettingsTypeEnum.KBASE.name())
                .embeddingMode(EmbeddingModeEnum.MULTIMODAL.name())
                .provider(provider)
                .model("vision-model")
                .baseUrl(baseUrl)
                .apiKey("test-key")
                .dimensions(3)
                .build();
    }

    private MockResponse json(String body) {
        return new MockResponse.Builder().setHeader("Content-Type", "application/json").body(body).build();
    }
}
