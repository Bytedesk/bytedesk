package com.bytedesk.ai.provider.zhipuai.fileparser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.bytedesk.core.config.properties.BytedeskProperties;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

class ZhipuaiFileParserTest {
    private MockWebServer server;
    private ZhipuaiFileParserService service;
    private final ByteArrayResource file = new ByteArrayResource("sample".getBytes(StandardCharsets.UTF_8));

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        service = new ZhipuaiFileParserService(RestClient.builder(), server.url("/api/paas").toString(), "key");
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    @Test
    void createsTaskAndRetrievesResult() throws Exception {
        enqueue("{\"success\":true,\"message\":\"ok\",\"task_id\":\"task1\"}");
        assertEquals("task1", service.create(file, "sample.pdf", "expert", "PDF").taskId());
        RecordedRequest request = take("POST", "/api/paas/v4/files/parser/create");
        String body = request.getBody().utf8();
        assertTrue(body.contains("name=\"file\"; filename=\"sample.pdf\""));
        assertTrue(body.contains("name=\"tool_type\""));
        assertTrue(body.contains("expert"));
        assertTrue(body.contains("name=\"file_type\""));
        assertTrue(body.contains("PDF"));
        enqueue("{\"status\":\"succeeded\",\"message\":\"ok\",\"task_id\":\"task1\","
                + "\"parsing_result_url\":\"https://example.com/result\"}");
        assertEquals("https://example.com/result", service.result("task1", "download_link").parsingResultUrl());
        take("GET", "/api/paas/v4/files/parser/result/task1/download_link");
    }

    @Test
    void synchronousParsingUsesPrimeSyncAndKeepsFailedStatus() throws Exception {
        enqueue("{\"status\":\"failed\",\"message\":\"parse failed\",\"task_id\":\"task2\"}");
        assertEquals("failed", service.parseSync(file, "sample.pdf", null).status());
        String body = take("POST", "/api/paas/v4/files/parser/sync").getBody().utf8();
        assertTrue(body.contains("prime-sync"));
        assertTrue(!body.contains("name=\"file_type\""));
    }

    @Test
    void rejectsInvalidInputAndUpstreamFailures() {
        assertThrows(IllegalArgumentException.class, () -> service.create(file, "x", "prime-sync", null));
        assertThrows(IllegalArgumentException.class, () -> service.create(file, "x", "lite", "UNKNOWN"));
        assertThrows(IllegalArgumentException.class, () -> service.result("task", "zip"));
        enqueue("{\"success\":false,\"message\":\"rejected\"}");
        assertThrows(IllegalStateException.class, () -> service.create(file, "x", "lite", null));
        enqueue("{\"error\":{\"code\":\"bad\",\"message\":\"invalid\"}}");
        assertThrows(IllegalStateException.class, () -> service.result("task", "text"));
        server.enqueue(new MockResponse.Builder().code(401).body("unauthorized").build());
        assertThrows(RestClientResponseException.class, () -> service.result("task", "text"));
    }

    @Test
    void controllerRejectsDisabledAccessWithoutCallingService() {
        var properties = mock(BytedeskProperties.class);
        var mockedService = mock(ZhipuaiFileParserService.class);
        var controller = new ZhipuaiFileParserRestController(mockedService, properties);
        assertEquals(500, controller.result("task", "text").getBody().getCode());
        verifyNoInteractions(mockedService);
    }

    @Test
    void controllerHandlesMultipartAndSnakeCaseResponse() throws Exception {
        var properties = mock(BytedeskProperties.class);
        var mockedService = mock(ZhipuaiFileParserService.class);
        when(properties.getDebug()).thenReturn(true);
        when(mockedService.isAvailable()).thenReturn(true);
        var filePart = new MockMultipartFile("file", "sample.pdf", "application/pdf", new byte[] {1});
        when(mockedService.create(filePart.getResource(), "sample.pdf", "lite", "PDF"))
                .thenReturn(new ZhipuaiFileParserCreateResponse(true, "ok", "task1"));
        MockMvcBuilders.standaloneSetup(new ZhipuaiFileParserRestController(mockedService, properties))
                .build().perform(multipart("/zhipuai/file-parser/create").file(filePart)
                        .param("tool_type", "lite").param("file_type", "PDF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.task_id").value("task1"));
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
