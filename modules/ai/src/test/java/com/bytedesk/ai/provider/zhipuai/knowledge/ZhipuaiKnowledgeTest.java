package com.bytedesk.ai.provider.zhipuai.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiKnowledgeUrlUtils;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

class ZhipuaiKnowledgeTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private MockWebServer server;
    private ZhipuaiKnowledgeService service;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        service = new ZhipuaiKnowledgeService(RestClient.builder(), server.url("/api/paas/v4").toString(), "key");
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    @Test
    void handlesKnowledgeLifecycleAndCapacity() throws Exception {
        enqueue("{\"code\":200,\"data\":{\"id\":\"k1\"}}");
        var request = new ZhipuaiKnowledgeRequest(11, null, null, "name", null, null, null, null, null);
        assertEquals("k1", ((Map<?, ?>) service.create(request).data()).get("id"));
        var json = mapper.readTree(take("POST", "/api/llm-application/open/knowledge").getBody().utf8());
        assertEquals(11, json.get("embedding_id").asInt());
        assertFalse(json.has("embedding_model"));
        enqueue("{\"code\":200,\"data\":{\"list\":[],\"total\":0}}");
        service.list(2, 10);
        take("GET", "/api/llm-application/open/knowledge?page=2&size=10");
        enqueue("{\"code\":200,\"data\":{\"id\":\"k1\"}}");
        service.detail("k1");
        take("GET", "/api/llm-application/open/knowledge/k1");
        enqueue("{\"code\":200}");
        service.update("k1", new ZhipuaiKnowledgeRequest(null, null, null, "new", null, null, null, null, null));
        take("PUT", "/api/llm-application/open/knowledge/k1");
        enqueue("{\"code\":200}");
        service.delete("k1");
        take("DELETE", "/api/llm-application/open/knowledge/k1");
        enqueue("{\"code\":200,\"data\":{\"used\":{\"word_num\":42}}}");
        assertNotNull(service.capacity().data());
        take("GET", "/api/llm-application/open/knowledge/capacity");
    }

    @Test
    void retrievesAndValidatesRequests() throws Exception {
        enqueue("{\"code\":200,\"data\":[{\"text\":\"result\",\"score\":0.9}]}");
        var request = new ZhipuaiKnowledgeRetrieveRequest(null, "query", List.of("k1"), null,
                8, 10, "mixed", 80, 1, "rerank", 0.3);
        assertEquals(1, ((List<?>) service.retrieve(request).data()).size());
        var json = mapper.readTree(take("POST", "/api/llm-application/open/knowledge/retrieve").getBody().utf8());
        assertEquals("k1", json.get("knowledge_ids").get(0).asText());
        assertEquals(8, json.get("top_k").asInt());
        assertThrows(IllegalArgumentException.class, () -> service.retrieve(new ZhipuaiKnowledgeRetrieveRequest(
                null, "x", List.of("k1"), null, 21, null, null, null, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> service.create(
                new ZhipuaiKnowledgeRequest(4, null, null, "name", null, null, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> service.list(0, null));
    }

    @Test
    void rejectsBusinessErrorsAndMalformedResponses() {
        enqueue("{\"code\":400,\"message\":\"invalid knowledge\"}");
        assertThrows(IllegalStateException.class, () -> service.detail("k1"));
        enqueue("{\"error\":{\"message\":\"failed\"}}");
        assertThrows(IllegalStateException.class, () -> service.detail("k1"));
        enqueue("not json");
        assertThrows(IllegalStateException.class, () -> service.detail("k1"));
    }

    @Test
    void managesDocumentsAndEncodesQueryValues() throws Exception {
        enqueue("{\"code\":200,\"data\":{\"list\":[]}}");
        service.listDocuments("k&1", 1, 10, "a&b");
        take("GET", "/api/llm-application/open/document?knowledge_id=k%261&page=1&size=10&word=a%26b");
        enqueue("{\"code\":200,\"data\":{\"id\":\"d1\"}}");
        service.document("d1");
        take("GET", "/api/llm-application/open/document/d1");
        enqueue("{\"code\":200}");
        service.deleteDocument("d1");
        take("DELETE", "/api/llm-application/open/document/d1");
        enqueue("{\"code\":200,\"data\":{\"successInfos\":[],\"failedInfos\":[]}}");
        service.uploadUrls(new ZhipuaiKnowledgeUrlUploadRequest("k1", List.of(
                new ZhipuaiKnowledgeUrlUploadRequest.UrlData("https://example.com/doc", 1, null, null, null, null))));
        var json = mapper.readTree(take("POST", "/api/llm-application/open/document/upload_url").getBody().utf8());
        assertEquals("k1", json.get("knowledge_id").asText());
        assertEquals("https://example.com/doc", json.at("/upload_detail/0/url").asText());
        enqueue("{\"code\":200}");
        service.reembed("d1", new ZhipuaiKnowledgeCallbackRequest("https://example.com/cb", Map.of("x-test", "1")));
        json = mapper.readTree(take("POST", "/api/llm-application/open/document/embedding/d1").getBody().utf8());
        assertEquals("https://example.com/cb", json.get("callback_url").asText());
        enqueue("{\"code\":200,\"data\":{\"images\":[]}}");
        service.documentImages("d1");
        take("POST", "/api/llm-application/open/document/slice/image_list/d1");
        assertThrows(IllegalArgumentException.class, () -> service.uploadUrls(
                new ZhipuaiKnowledgeUrlUploadRequest("k1", List.of())));
    }

    @Test
    void uploadsFilesWithOptions() throws Exception {
        enqueue("{\"code\":200,\"data\":{\"successInfos\":[],\"failedInfos\":[]}}");
        var files = List.of(new ZhipuaiKnowledgeService.UploadFile(
                new ByteArrayResource("test".getBytes()), "a.txt"));
        var options = new ZhipuaiKnowledgeUploadOptions(5, List.of(";", "\\n"), 300, true,
                null, "{\"Authorization\":\"value\"}", "100", "req1");
        service.uploadFiles("k1", files, options);
        String body = take("POST", "/api/llm-application/open/document/upload_document/k1").getBody().utf8();
        assertTrue(body.contains("name=\"files\"; filename=\"a.txt\""));
        assertTrue(body.contains("name=\"custom_separator\""));
        assertTrue(body.contains("name=\"callback_header\""));
        assertTrue(body.contains("{\"Authorization\":\"value\"}"));
        assertThrows(IllegalArgumentException.class, () -> service.uploadFiles("k1", files,
                new ZhipuaiKnowledgeUploadOptions(null, null, null, null, null, "[]", null, null)));
    }

    @Test
    void retrievesMultimodalKnowledgeUsingZragBase() throws Exception {
        enqueue("{\"code\":200,\"data\":{\"contents\":[]}}");
        var request = new ZhipuaiKnowledgeOmniRequest(true,
                List.of(new ZhipuaiKnowledgeOmniRequest.Knowledge("k1", null)), null,
                List.of(new ZhipuaiKnowledgeOmniRequest.MultimodalPart("image_url", "https://example.com/image")),
                null, null, null, 0.8, null, null, null, null, null, null);
        service.retrieveOmni(request);
        var json = mapper.readTree(take("POST", "/api/zrag/retrieval/retrieve").getBody().utf8());
        assertEquals("k1", json.at("/knows/0/id").asText());
        assertEquals("image_url", json.at("/multimodal_parts/0/type").asText());
        assertThrows(IllegalArgumentException.class, () -> service.retrieveOmni(new ZhipuaiKnowledgeOmniRequest(
                null, List.of(new ZhipuaiKnowledgeOmniRequest.Knowledge("k1", null)), null, null, null, null,
                null, null, null, null, null, null, null, null)));
    }

    @Test
    void normalizesBaseUrlAndRejectsUnsafeAuthority() {
        assertEquals("https://open.bigmodel.cn/api/llm-application/open/",
                ZhipuaiKnowledgeUrlUtils.normalizeBaseUrl(null));
        assertEquals("https://example.com:8443/api/llm-application/open/",
                ZhipuaiKnowledgeUrlUtils.normalizeBaseUrl("https://example.com:8443/api/paas/v4/"));
        assertThrows(IllegalArgumentException.class,
                () -> ZhipuaiKnowledgeUrlUtils.normalizeBaseUrl("https://user@example.com/api/paas"));
    }

    @Test
    void controllerGatesAndMapsJson() throws Exception {
        var properties = mock(BytedeskProperties.class);
        var mockService = mock(ZhipuaiKnowledgeService.class);
        var controller = new ZhipuaiKnowledgeRestController(mockService, properties);
        assertEquals(500, controller.capacity().getBody().getCode());
        verifyNoInteractions(mockService);
        when(properties.getDebug()).thenReturn(true);
        when(mockService.isAvailable()).thenReturn(true);
        var request = new ZhipuaiKnowledgeRequest(11, null, null, "name", null, null, null, null, null);
        when(mockService.create(request)).thenReturn(new ZhipuaiKnowledgeResponse(200, "ok", 1L, Map.of("id", "k1")));
        MockMvcBuilders.standaloneSetup(controller).build()
                .perform(post("/zhipuai/knowledge").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"embedding_id\":11,\"name\":\"name\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.data.id").value("k1"));
    }

    @Test
    void controllerBindsMultipartFilesAndOptions() throws Exception {
        var properties = mock(BytedeskProperties.class);
        var mockService = mock(ZhipuaiKnowledgeService.class);
        when(properties.getDebug()).thenReturn(true);
        when(mockService.isAvailable()).thenReturn(true);
        when(mockService.uploadFiles(eq("k1"), anyList(), any()))
                .thenReturn(new ZhipuaiKnowledgeResponse(200, "ok", null, Map.of("successInfos", List.of())));
        MockMvcBuilders.standaloneSetup(new ZhipuaiKnowledgeRestController(mockService, properties)).build()
                .perform(multipart("/zhipuai/knowledge/document/k1")
                        .file(new MockMultipartFile("files", "test.txt", "text/plain", new byte[] {1}))
                        .param("knowledge_type", "5").param("sentence_size", "300")
                        .param("callback_header", "{\"x\":\"y\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.data.successInfos").isArray());
    }

    private void enqueue(String body) {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "application/json").body(body).build());
    }

    private RecordedRequest take(String method, String path) throws InterruptedException {
        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals(method, request.getMethod());
        assertEquals(path, request.getTarget());
        assertEquals("Bearer key", request.getHeaders().get("Authorization"));
        return request;
    }
}
