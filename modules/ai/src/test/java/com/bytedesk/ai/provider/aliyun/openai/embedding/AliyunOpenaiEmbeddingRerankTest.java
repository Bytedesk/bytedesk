/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 18:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.embedding;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.rerank.DashscopeRerankResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiRerankUrlUtils;
import com.bytedesk.ai.provider.aliyun.openai.rerank.AliyunOpenaiRerankRequest;
import com.bytedesk.ai.provider.aliyun.openai.rerank.AliyunOpenaiRerankService;

/**
 * E2 / E6：OpenAI 兼容向量与重排（compatible-api 路径）、URL 规范化、错误映射。
 */
class AliyunOpenaiEmbeddingRerankTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private AliyunRestClientSupport support;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        support = support(providers(), authServiceFor(user("org-a", false), false), "",
                server.url("/compatible-mode/v1").toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    @Test
    void embeddingPostsToCompatibleModeWithSnakeCaseParameters() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"object":"list","data":[{"object":"embedding","index":0,"embedding":[0.1,0.2]}],
                         "usage":{"total_tokens":5}}
                        """).build());
        AliyunOpenaiEmbeddingRequest request = new AliyunOpenaiEmbeddingRequest();
        request.setModel("text-embedding-v4");
        request.setInput(List.of("hello"));
        request.setDimensions(1024);
        request.setEncodingFormat("base64");

        JsonNode response = new AliyunOpenaiEmbeddingService(support).embed(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/compatible-mode/v1/embeddings", recorded.getUrl().encodedPath());
        assertEquals("Bearer sk-openai-global", recorded.getHeaders().get("Authorization"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals(1024, body.get("dimensions").asInt());
        assertEquals("base64", body.get("encoding_format").asText());
        assertEquals("list", response.get("object").asText());
    }

    @Test
    void embeddingRejectsInvalidEncodingFormatBeforeUpstream() {
        AliyunOpenaiEmbeddingRequest request = new AliyunOpenaiEmbeddingRequest();
        request.setModel("text-embedding-v4");
        request.setInput(List.of("hello"));
        request.setEncodingFormat("hex");
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new AliyunOpenaiEmbeddingService(support).embed(request));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void rerankUsesCompatibleApiPrefixAndParsesTopLevelResults() throws Exception {
        // rerank normalizes compatible-mode -> compatible-api; point it at the mock server root
        String root = server.url("/").toString().replaceAll("/$", "");
        AliyunRestClientSupport local = support(providers(), authServiceFor(user("org-a", false), false), "", root);
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"id":"rerank-1","model":"qwen3-rerank","object":"list",
                         "results":[{"index":0,"relevance_score":0.93,"document":"d0"},
                                    {"index":2,"relevance_score":0.34,"document":"d2"}],
                         "usage":{"total_tokens":79},"request_id":"req-r"}
                        """).build());
        AliyunOpenaiRerankRequest request = new AliyunOpenaiRerankRequest();
        request.setModel("qwen3-rerank");
        request.setQuery("什么是重排");
        request.setDocuments(List.of("d0", "d1", "d2"));
        request.setTopN(2);
        request.setReturnDocuments(true);

        DashscopeRerankResponse response = new AliyunOpenaiRerankService(local).rerank(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/compatible-api/v1/reranks", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("qwen3-rerank", body.get("model").asText());
        assertEquals(2, body.get("top_n").asInt());
        assertTrue(body.get("return_documents").asBoolean());
        assertEquals(2, response.getResults().size());
        assertEquals(0.93, response.getResults().get(0).getRelevanceScore());
        assertEquals("req-r", response.getRequestId());
    }

    @Test
    void upstreamOpenAiStyleErrorIsParsedFromNestedErrorObject() {
        String root = server.url("/").toString().replaceAll("/$", "");
        AliyunRestClientSupport local = support(providers(), authServiceFor(user("org-a", false), false), "", root);
        server.enqueue(new MockResponse.Builder().code(404).addHeader("Content-Type", "application/json")
                .body("""
                        {"error":{"code":"model_not_found","message":"model not supported","request_id":"req-e"}}
                        """)
                .build());
        AliyunOpenaiRerankRequest request = new AliyunOpenaiRerankRequest();
        request.setModel("gte-rerank-v2");
        request.setQuery("q");
        request.setDocuments(List.of("a"));
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new AliyunOpenaiRerankService(local).rerank(request));
        assertEquals(AliyunProviderException.Kind.UPSTREAM_CLIENT, ex.getKind());
        assertEquals(404, ex.getStatus());
        assertEquals("model_not_found", ex.getCode());
        assertEquals("req-e", ex.getRequestId());
    }

    // ────────────────────────────── URL 规范化 ──────────────────────────────

    @Test
    void rerankUrlUtilsRewritesCompatibleModeToCompatibleApi() {
        assertEquals("https://dashscope.aliyuncs.com/compatible-api/v1",
                AliyunOpenaiRerankUrlUtils.normalizeBaseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1"));
        assertEquals("https://ws.cn-beijing.maas.aliyuncs.com/compatible-api/v1",
                AliyunOpenaiRerankUrlUtils.normalizeBaseUrl("https://ws.cn-beijing.maas.aliyuncs.com"));
        assertEquals("https://dashscope.aliyuncs.com/compatible-api/v1",
                AliyunOpenaiRerankUrlUtils.normalizeBaseUrl("https://dashscope.aliyuncs.com/compatible-api/v1/reranks"));
        assertEquals("https://proxy.example.com/compatible-api/v1",
                AliyunOpenaiRerankUrlUtils.normalizeBaseUrl("https://proxy.example.com/compatible-api/v1/"));
        assertEquals("https://dashscope.aliyuncs.com/compatible-api/v1",
                AliyunOpenaiRerankUrlUtils.normalizeBaseUrl(null));
        assertNull(null);
    }

    @Test
    void rerankUrlUtilsKeepsCustomGatewayPath() {
        assertEquals("https://gw.example.com/openai-alias",
                AliyunOpenaiRerankUrlUtils.normalizeBaseUrl("https://gw.example.com/openai-alias"));
    }
}
