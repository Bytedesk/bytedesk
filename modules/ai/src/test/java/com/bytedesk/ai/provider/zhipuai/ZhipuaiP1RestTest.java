package com.bytedesk.ai.provider.zhipuai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.bytedesk.ai.provider.zhipuai.batch.ZhipuaiBatchCreateRequest;
import com.bytedesk.ai.provider.zhipuai.batch.ZhipuaiBatchRestController;
import com.bytedesk.ai.provider.zhipuai.batch.ZhipuaiBatchService;
import com.bytedesk.ai.provider.zhipuai.file.ZhipuaiFileRestController;
import com.bytedesk.ai.provider.zhipuai.file.ZhipuaiFileService;
import com.bytedesk.ai.provider.zhipuai.moderation.ZhipuaiModerationRequest;
import com.bytedesk.ai.provider.zhipuai.moderation.ZhipuaiModerationRestController;
import com.bytedesk.ai.provider.zhipuai.moderation.ZhipuaiModerationService;
import com.bytedesk.ai.provider.zhipuai.reader.ZhipuaiWebReaderRequest;
import com.bytedesk.ai.provider.zhipuai.reader.ZhipuaiWebReaderResponse;
import com.bytedesk.ai.provider.zhipuai.reader.ZhipuaiWebReaderRestController;
import com.bytedesk.ai.provider.zhipuai.reader.ZhipuaiWebReaderService;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

class ZhipuaiP1RestTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private MockWebServer server;
    private String baseUrl;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        baseUrl = server.url("/api/paas").toString();
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    @Test
    void readerSendsOptionalFlagsAndReadsNestedResponse() throws Exception {
        enqueue("{\"id\":\"r1\",\"request_id\":\"q1\",\"reader_result\":{\"title\":\"Title\","
                + "\"content\":\"Text\",\"metadata\":{\"keywords\":\"x\"}}}");
        var service = new ZhipuaiWebReaderService(RestClient.builder(), baseUrl, "key");
        var result = service.read(new ZhipuaiWebReaderRequest("https://example.com", null, true,
                "text", false, null, null, null, null));
        assertEquals("Title", result.readerResult().title());
        assertEquals("q1", result.requestId());
        var request = take("/api/paas/v4/reader", "POST");
        var json = mapper.readTree(request.getBody().utf8());
        assertTrue(json.get("no_cache").asBoolean());
        assertFalse(json.get("retain_images").asBoolean());
        assertFalse(json.has("timeout"));
        assertThrows(IllegalArgumentException.class, () -> service.read(" "));
    }

    @Test
    void moderationSupportsMultimodalAndRejectsInvalidInput() throws Exception {
        enqueue("{\"result_list\":[{\"content_type\":\"image\",\"risk_level\":\"REVIEW\","
                + "\"risk_type\":[\"risk\"]}],\"usage\":{\"moderation_text\":{\"call_count\":1}}}");
        var service = new ZhipuaiModerationService(RestClient.builder(), baseUrl, "key");
        var response = service.moderate(new ZhipuaiModerationRequest(null, List.of(
                Map.of("type", "image_url", "image_url", Map.of("url", "https://example.com/x.png")))));
        assertEquals("REVIEW", response.resultList().get(0).riskLevel());
        assertEquals(1d, response.usage().moderationText().callCount());
        var json = mapper.readTree(take("/api/paas/v4/moderations", "POST").getBody().utf8());
        assertEquals("moderation", json.get("model").asText());
        assertEquals("https://example.com/x.png", json.at("/input/0/image_url/url").asText());
        assertThrows(IllegalArgumentException.class, () -> service.moderateText("x".repeat(2001)));
        assertThrows(IllegalArgumentException.class, () -> service.moderate(new ZhipuaiModerationRequest(
                "moderation", Map.of("type", "image_url", "image_url", Map.of()))));
    }

    @Test
    void fileOperationsPreserveMultipartQueryAndBinaryContent() throws Exception {
        var service = new ZhipuaiFileService(RestClient.builder(), baseUrl, "key");
        enqueue("{\"id\":\"file1\",\"created_at\":42,\"filename\":\"a.jsonl\"}");
        assertEquals(42L, service.upload(new ByteArrayResource("sample".getBytes()), "a.jsonl", "batch").createdAt());
        String upload = take("/api/paas/v4/files", "POST").getBody().utf8();
        assertTrue(upload.contains("name=\"file\"; filename=\"a.jsonl\""));
        assertTrue(upload.contains("name=\"purpose\""));
        assertTrue(upload.contains("sample"));
        enqueue("{\"object\":\"list\",\"has_more\":true,\"data\":[]}");
        assertTrue(service.list("batch", 20, "created_at", "id").hasMore());
        var list = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(list);
        assertTrue(list.getTarget().contains("purpose=batch"));
        assertTrue(list.getTarget().contains("order=created_at"));
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "application/octet-stream")
                .body("binary").build());
        var content = service.download("file1");
        assertArrayEquals("binary".getBytes(), content.getBody());
        assertEquals(MediaType.APPLICATION_OCTET_STREAM, content.getHeaders().getContentType());
        take("/api/paas/v4/files/file1/content", "GET");
        enqueue("{\"id\":\"file1\",\"object\":\"file\",\"deleted\":true}");
        assertTrue(service.delete("file1").deleted());
        take("/api/paas/v4/files/file1", "DELETE");
        assertThrows(IllegalArgumentException.class, () -> service.list("batch", 101, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.list(null, null, null, null));
    }

    @Test
    void batchCreateListRetrieveCancelAndUpstreamErrors() throws Exception {
        var service = new ZhipuaiBatchService(RestClient.builder(), baseUrl, "key");
        enqueue("{\"id\":\"batch1\",\"input_file_id\":\"file1\",\"request_counts\":{\"total\":2}}");
        assertEquals("file1", service.create(new ZhipuaiBatchCreateRequest("file1", null, false, null)).inputFileId());
        var json = mapper.readTree(take("/api/paas/v4/batches", "POST").getBody().utf8());
        assertEquals("/v4/chat/completions", json.get("endpoint").asText());
        assertFalse(json.get("auto_delete_input_file").asBoolean());
        enqueue("{\"object\":\"list\",\"has_more\":false,\"data\":[]}");
        assertFalse(service.list("cursor", 10).hasMore());
        assertTrue(server.takeRequest(2, TimeUnit.SECONDS).getTarget().contains("after=cursor"));
        enqueue("{\"id\":\"batch1\",\"status\":\"in_progress\"}");
        assertEquals("in_progress", service.retrieve("batch1").status());
        take("/api/paas/v4/batches/batch1", "GET");
        enqueue("{\"id\":\"batch1\",\"status\":\"cancelling\"}");
        assertEquals("cancelling", service.cancel("batch1").status());
        take("/api/paas/v4/batches/batch1/cancel", "POST");
        server.enqueue(new MockResponse.Builder().code(401).body("unauthorized").build());
        assertThrows(RestClientResponseException.class, () -> service.retrieve("bad"));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(new ZhipuaiBatchCreateRequest("file1", "/invalid", null, null)));
    }

    @Test
    void fileControllerRejectsRequestsWhenDebugDisabled() {
        var service = mock(ZhipuaiFileService.class);
        var properties = mock(BytedeskProperties.class);
        var controller = new ZhipuaiFileRestController(service, properties);
        assertEquals(500, controller.list("batch", null, null, null).getBody().getCode());
        assertEquals(403, controller.download("id").getStatusCode().value());
        verifyNoInteractions(service);
    }

    @Test
    void otherControllersRejectRequestsWhenDebugDisabled() {
        var properties = mock(BytedeskProperties.class);
        var reader = mock(ZhipuaiWebReaderService.class);
        var moderation = mock(ZhipuaiModerationService.class);
        var batch = mock(ZhipuaiBatchService.class);
        assertEquals(500, new ZhipuaiWebReaderRestController(reader, properties)
                .read(new ZhipuaiWebReaderRequest("https://example.com", null, null, null,
                        null, null, null, null, null)).getBody().getCode());
        assertEquals(500, new ZhipuaiModerationRestController(moderation, properties)
                .moderate(new ZhipuaiModerationRequest(null, "text")).getBody().getCode());
        assertEquals(500, new ZhipuaiBatchRestController(batch, properties)
                .list(null, null).getBody().getCode());
        verifyNoInteractions(reader, moderation, batch);
    }

    @Test
    void readerControllerAcceptsAndReturnsSnakeCaseJson() throws Exception {
        var service = mock(ZhipuaiWebReaderService.class);
        var properties = mock(BytedeskProperties.class);
        when(properties.getDebug()).thenReturn(true);
        when(service.isAvailable()).thenReturn(true);
        var request = new ZhipuaiWebReaderRequest("https://example.com", null, true,
                null, null, null, null, null, null);
        when(service.read(request)).thenReturn(new ZhipuaiWebReaderResponse(
                "id", 1L, "request1", "reader",
                new ZhipuaiWebReaderResponse.ReaderResult("text", null, "title", null, null, null)));
        MockMvcBuilders.standaloneSetup(new ZhipuaiWebReaderRestController(service, properties))
                .build().perform(post("/zhipuai/web-reader").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\",\"no_cache\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.request_id").value("request1"))
                .andExpect(jsonPath("$.data.reader_result.title").value("title"));
    }

    private void enqueue(String body) {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "application/json").body(body).build());
    }

    private RecordedRequest take(String target, String method) throws InterruptedException {
        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals(target, request.getTarget());
        assertEquals(method, request.getMethod());
        assertEquals("Bearer key", request.getHeaders().get("Authorization"));
        return request;
    }
}
