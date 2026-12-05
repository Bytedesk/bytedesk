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
package com.bytedesk.ai.provider.aliyun.dashscope;

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.adminAccess;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.bytedesk.ai.provider.aliyun.AliyunAdminAccess;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeMultimodalEmbeddingRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeMultimodalEmbeddingResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeMultimodalEmbeddingService;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTaskResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTextEmbeddingBatchRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTextEmbeddingBatchService;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTextEmbeddingRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTextEmbeddingResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTextEmbeddingService;
import com.bytedesk.ai.provider.aliyun.dashscope.rerank.DashscopeRerankRequest;
import com.bytedesk.ai.provider.aliyun.dashscope.rerank.DashscopeRerankResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.rerank.DashscopeRerankService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * E1 / E3 / E4 / E5：通过 MockWebServer 验证真实 RestClient 发出的路径 / 头 / 体，以及响应解析与错误映射。
 */
class DashscopeEmbeddingAndRerankTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private AliyunRestClientSupport support;

    private AliyunAdminAccess adminAccess;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        support = support(providers(), authServiceFor(user("org-a", false), false), baseUrl(), "");
        adminAccess = adminAccess(support);
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    private String baseUrl() {
        return server.url("/api/v1").toString();
    }

    // ────────────────────────────── E1 文本向量 ──────────────────────────────

    @Test
    void textEmbeddingSendsNestedInputTextsAndParameters() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"embeddings":[{"index":0,"embedding":[0.1,0.2]},{"index":1,"embedding":[0.3,0.4]}]},
                         "usage":{"total_tokens":12},"request_id":"req-1"}
                        """)
                .build());
        DashscopeTextEmbeddingRequest request = new DashscopeTextEmbeddingRequest();
        request.setModel("text-embedding-v4");
        request.setInput(List.of("hello", "world"));
        request.setDimension(1024);
        request.setOutputType("dense");
        request.setTextType("document");

        DashscopeTextEmbeddingResponse response = new DashscopeTextEmbeddingService(support).embed(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("POST", recorded.getMethod());
        assertEquals("/api/v1/services/embeddings/text-embedding/text-embedding", recorded.getUrl().encodedPath());
        assertEquals("Bearer sk-dashscope-global", recorded.getHeaders().get("Authorization"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("text-embedding-v4", body.get("model").asText());
        assertEquals("hello", body.path("input").path("texts").get(0).asText());
        assertEquals(1024, body.path("parameters").path("dimension").asInt());
        assertEquals("dense", body.path("parameters").path("output_type").asText());
        assertEquals("document", body.path("parameters").path("text_type").asText());

        assertEquals("req-1", response.getRequestId());
        assertEquals(2, response.getEmbeddings().size());
        assertEquals(0, response.getEmbeddings().get(0).getIndex());
        assertEquals(12, response.getUsage().get("total_tokens"));
    }

    @Test
    void textEmbeddingParsesSparseOutputAndPassesBase64Through() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"embeddings":[{"index":0,"embedding":"AAAA","sparse_embedding":[
                          {"index":0,"value":[0.5,0.25],"indices":[3,7]}]}]},"request_id":"req-s"}
                        """)
                .build());
        DashscopeTextEmbeddingRequest request = new DashscopeTextEmbeddingRequest();
        request.setModel("text-embedding-v4");
        request.setInput(List.of("sparse"));

        DashscopeTextEmbeddingResponse response = new DashscopeTextEmbeddingService(support).embed(request);

        assertEquals("AAAA", response.getEmbeddings().get(0).getEmbedding());
        assertEquals(List.of(3, 7), response.getEmbeddings().get(0).getSparseEmbedding().get(0).getIndices());
        assertEquals(0.5f, response.getEmbeddings().get(0).getSparseEmbedding().get(0).getValue().get(0));
    }

    @Test
    void textEmbeddingRejectsInvalidInputBeforeCallingUpstream() {
        DashscopeTextEmbeddingService service = new DashscopeTextEmbeddingService(support);
        DashscopeTextEmbeddingRequest request = new DashscopeTextEmbeddingRequest();
        request.setModel("text-embedding-v4");
        request.setInput(List.of());
        AliyunProviderException ex = assertThrows(AliyunProviderException.class, () -> service.embed(request));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void upstreamErrorIsMappedWithCodeAndRequestId() {
        server.enqueue(new MockResponse.Builder().code(400).addHeader("Content-Type", "application/json")
                .body("""
                        {"code":"InvalidParameter","message":"dimension not supported","request_id":"req-e"}
                        """)
                .build());
        DashscopeTextEmbeddingRequest request = new DashscopeTextEmbeddingRequest();
        request.setModel("text-embedding-v4");
        request.setInput(List.of("x"));
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new DashscopeTextEmbeddingService(support).embed(request));
        assertEquals(AliyunProviderException.Kind.UPSTREAM_CLIENT, ex.getKind());
        assertEquals(400, ex.getStatus());
        assertEquals("InvalidParameter", ex.getCode());
        assertEquals("req-e", ex.getRequestId());
        assertEquals(400, ex.httpStatus());
    }

    // ────────────────────────────── E3 批量 ──────────────────────────────

    @Test
    void batchCreateSendsAsyncHeaderAndParsesTask() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"task_id":"task-1","task_status":"PENDING"},"request_id":"req-b"}
                        """).build());
        DashscopeTextEmbeddingBatchRequest request = new DashscopeTextEmbeddingBatchRequest();
        request.setModel("text-embedding-v4");
        request.setUrl("https://example.com/texts.txt");

        DashscopeTaskResponse task = new DashscopeTextEmbeddingBatchService(support, adminAccess).create(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("enable", recorded.getHeaders().get("X-DashScope-Async"));
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("https://example.com/texts.txt", body.path("input").path("url").asText());
        assertEquals("task-1", task.getTaskId());
        assertEquals("PENDING", task.getTaskStatus());
    }

    @Test
    void batchTaskQueryRequiresAdminAndFetchesTasksEndpoint() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"task_id":"task-1","task_status":"SUCCEEDED","url":"https://r/x.gz"},"request_id":"req-q"}
                        """)
                .build());
        // non-admin is rejected before any upstream call
        AliyunProviderException forbidden = assertThrows(AliyunProviderException.class,
                () -> new DashscopeTextEmbeddingBatchService(support,
                        adminAccess(support(providers(), authServiceFor(user("org-a", false), false), baseUrl(), "")))
                        .get("task-1", null));
        assertEquals(AliyunProviderException.Kind.FORBIDDEN, forbidden.getKind());
        assertEquals(0, server.getRequestCount());

        AuthService admin = authServiceFor(user("org-a", true), true);
        DashscopeTaskResponse task = new DashscopeTextEmbeddingBatchService(
                support(providers(), admin, baseUrl(), ""), adminAccess(support(providers(), admin, baseUrl(), "")))
                .get("task-1", null);
        RecordedRequest recorded = server.takeRequest();
        assertEquals("GET", recorded.getMethod());
        assertEquals("/api/v1/tasks/task-1", recorded.getUrl().encodedPath());
        assertEquals("SUCCEEDED", task.getTaskStatus());
        assertEquals("https://r/x.gz", task.getUrl());
    }

    // ────────────────────────────── E4 多模态 ──────────────────────────────

    @Test
    void multimodalEmbeddingSendsContentsAndParameters() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"embeddings":[{"index":0,"embedding":[0.1],"type":"text"},
                                                  {"index":1,"embedding":[0.2],"type":"image"}]},
                         "usage":{"image_count":1},"request_id":"req-m"}
                        """).build());
        DashscopeMultimodalEmbeddingRequest request = new DashscopeMultimodalEmbeddingRequest();
        request.setModel("tongyi-embedding-vision-plus");
        request.setContents(List.of(Map.of("text", "a"), Map.of("image", "https://img.example.com/a.png")));
        request.setEnableFusion(false);

        DashscopeMultimodalEmbeddingResponse response = new DashscopeMultimodalEmbeddingService(support).embed(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/services/embeddings/multimodal-embedding/multimodal-embedding", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals(2, body.path("input").path("contents").size());
        assertEquals("a", body.path("input").path("contents").get(0).path("text").asText());
        assertFalse(body.path("parameters").path("enable_fusion").asBoolean());
        assertEquals(2, response.getEmbeddings().size());
        assertEquals("image", response.getEmbeddings().get(1).getType());
        assertEquals(1, response.getUsage().get("image_count"));
    }

    @Test
    void multimodalRejectsSparseOutputTypeAndBadFps() {
        DashscopeMultimodalEmbeddingService service = new DashscopeMultimodalEmbeddingService(support);
        DashscopeMultimodalEmbeddingRequest request = new DashscopeMultimodalEmbeddingRequest();
        request.setModel("m");
        request.setContents(List.of(Map.of("text", "a")));
        request.setOutputType("sparse");
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.embed(request)).getKind());
        request.setOutputType("dense");
        request.setFps(1.5);
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT,
                assertThrows(AliyunProviderException.class, () -> service.embed(request)).getKind());
        assertEquals(0, server.getRequestCount());
    }

    // ────────────────────────────── E5 重排 ──────────────────────────────

    @Test
    void rerankSendsNestedQueryDocumentsAndParsesOutputResults() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("""
                        {"output":{"results":[{"index":0,"relevance_score":0.93,"document":"d0"},
                                             {"index":2,"relevance_score":0.34}]},
                         "usage":{"prompt_tokens":79},"request_id":"req-r"}
                        """).build());
        DashscopeRerankRequest request = new DashscopeRerankRequest();
        request.setModel("qwen3-rerank");
        request.setQuery("什么是重排");
        request.setDocuments(List.of("d0", "d1", "d2"));
        request.setTopN(2);
        request.setReturnDocuments(true);

        DashscopeRerankResponse response = new DashscopeRerankService(support).rerank(request);

        RecordedRequest recorded = server.takeRequest();
        assertEquals("/api/v1/services/rerank/text-rerank/text-rerank", recorded.getUrl().encodedPath());
        JsonNode body = MAPPER.readTree(recorded.getBody().utf8());
        assertEquals("什么是重排", body.path("input").path("query").asText());
        assertEquals(3, body.path("input").path("documents").size());
        assertEquals(2, body.path("parameters").path("top_n").asInt());
        assertTrue(body.path("parameters").path("return_documents").asBoolean());
        assertEquals(2, response.getResults().size());
        assertEquals(0.93, response.getResults().get(0).getRelevanceScore());
        assertEquals("d0", response.getResults().get(0).getDocument());
        assertNull(response.getResults().get(1).getDocument());
    }

    @Test
    void rerankRejectsTopNLargerThanDocuments() {
        DashscopeRerankRequest request = new DashscopeRerankRequest();
        request.setModel("qwen3-rerank");
        request.setQuery("q");
        request.setDocuments(List.of("a"));
        request.setTopN(5);
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new DashscopeRerankService(support).rerank(request));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
    }

    @Test
    void serverErrorBecomesUpstreamServerKind() {
        server.enqueue(new MockResponse.Builder().code(503).body("busy").build());
        DashscopeRerankRequest request = new DashscopeRerankRequest();
        request.setModel("qwen3-rerank");
        request.setQuery("q");
        request.setDocuments(List.of("a"));
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> new DashscopeRerankService(support).rerank(request));
        assertEquals(AliyunProviderException.Kind.UPSTREAM_SERVER, ex.getKind());
        assertEquals(502, ex.httpStatus());
        assertNotNull(ex.getMessage());
    }
}
