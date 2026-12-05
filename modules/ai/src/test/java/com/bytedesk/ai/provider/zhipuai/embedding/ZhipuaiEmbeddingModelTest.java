package com.bytedesk.ai.provider.zhipuai.embedding;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ZhipuaiEmbeddingModelTest {

    @Test
    void embedsBatchInIndexOrderAndUsesConfiguredDimensions() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://example.com/api/paas/v4/embeddings"))
                .andExpect(content().json("{\"model\":\"embedding-3\",\"input\":[\"a\",\"b\"],\"dimensions\":2}"))
                .andRespond(withSuccess("""
                        {"data":[{"index":1,"embedding":[3.0,4.0]},
                                 {"index":0,"embedding":[1.0,2.0]}]}
                        """, MediaType.APPLICATION_JSON));
        ZhipuaiEmbeddingModel model = model(builder);
        List<float[]> result = model.embed(List.of("a", "b"));
        assertArrayEquals(new float[] {1, 2}, result.get(0));
        assertArrayEquals(new float[] {3, 4}, result.get(1));
        server.verify();
    }

    @Test
    void rejectsSuccessfulStatusWithErrorBody() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://example.com/api/paas/v4/embeddings"))
                .andRespond(withSuccess("{\"error\":{\"message\":\"failed\"}}", MediaType.APPLICATION_JSON));
        assertThrows(IllegalStateException.class, () -> model(builder).embed(List.of("a")));
        server.verify();
    }

    private ZhipuaiEmbeddingModel model(RestClient.Builder builder) {
        return new ZhipuaiEmbeddingModel(ZhipuaiEmbeddingApi.builder()
                .baseUrl("https://example.com/api/paas").apiKey("test").restClientBuilder(builder).build(),
                "embedding-3", 2);
    }
}
