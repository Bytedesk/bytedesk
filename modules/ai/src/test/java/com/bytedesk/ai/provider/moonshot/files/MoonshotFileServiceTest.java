package com.bytedesk.ai.provider.moonshot.files;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

class MoonshotFileServiceTest {

    private MockWebServer server;

    private String baseUrl;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        baseUrl = server.url("/").toString();
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    @Test
    void uploadShouldSendMultipartWithPurposeAndFilename() throws Exception {
        enqueue("{\"id\":\"file1\",\"object\":\"file\",\"bytes\":6,\"created_at\":42,\"filename\":\"a.pdf\","
                + "\"purpose\":\"file-extract\",\"status\":\"ready\",\"status_details\":\"\"}");
        MoonshotFileService service = newService("key");
        MoonshotFileObject file = service.upload(new ByteArrayResource("sample".getBytes()), "a.pdf", "file-extract");

        assertEquals("file1", file.getId());
        assertEquals(42L, file.getCreatedAt());
        assertEquals("file-extract", file.getPurpose());
        RecordedRequest request = take("/v1/files", "POST");
        String body = request.getBody().utf8();
        assertTrue(body.contains("name=\"file\"; filename=\"a.pdf\""));
        assertTrue(body.contains("name=\"purpose\""));
        assertTrue(body.contains("sample"));
    }

    @Test
    void uploadShouldValidatePurposeSizeAndBatchExtension() {
        MoonshotFileService service = newService("key");
        assertThrows(IllegalArgumentException.class, () -> service.upload(
                new ByteArrayResource("x".getBytes()), "a.txt", "unknown"));
        assertThrows(IllegalArgumentException.class, () -> service.upload(
                new ByteArrayResource("{}".getBytes()), "requests.json", "batch"));
        assertThrows(IllegalArgumentException.class, () -> service.upload(
                new ByteArrayResource(new byte[0]), "a.pdf", "file-extract"));
        assertThrows(IllegalArgumentException.class, () -> service.upload(null, "a.pdf", "file-extract"));
        assertThrows(IllegalArgumentException.class, () -> service.upload(
                new ByteArrayResource("x".getBytes()), " ", "file-extract"));
    }

    @Test
    void listRetrieveDeleteShouldHitExpectedPaths() throws Exception {
        MoonshotFileService service = newService("key");

        enqueue("{\"object\":\"list\",\"data\":[{\"id\":\"file1\",\"purpose\":\"batch\"}]}");
        MoonshotFileListResponse list = service.list();
        assertFalse(list.isEmpty());
        assertEquals("batch", list.getData().get(0).getPurpose());
        take("/v1/files", "GET");

        enqueue("{\"id\":\"file1\",\"status\":\"ready\"}");
        assertEquals("ready", service.retrieve("file1").getStatus());
        take("/v1/files/file1", "GET");

        enqueue("{\"id\":\"file1\",\"object\":\"file\",\"deleted\":true}");
        assertTrue(service.delete("file1").isDeleted());
        take("/v1/files/file1", "DELETE");

        assertThrows(IllegalArgumentException.class, () -> service.retrieve(" "));
        assertThrows(IllegalArgumentException.class, () -> service.delete(null));
    }

    @Test
    void contentShouldPassThroughBinaryBodyAndContentType() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/plain; charset=utf-8")
                .body("# 标题\n正文").build());
        MoonshotFileService service = newService("key");
        ResponseEntity<byte[]> response = service.content("file1");
        assertArrayEquals("# 标题\n正文".getBytes(StandardCharsets.UTF_8), response.getBody());
        assertTrue(MediaType.TEXT_PLAIN.isCompatibleWith(response.getHeaders().getContentType()));
        take("/v1/files/file1/content", "GET");
        enqueue("plain");
        assertEquals("plain", service.contentAsString("file1"));
    }

    @Test
    void servicesShouldRequireApiKeyAndSurfaceUpstreamErrors() {
        MoonshotFileService noKey = newService("  ");
        assertFalse(noKey.isAvailable());
        assertThrows(IllegalStateException.class, noKey::list);

        MoonshotFileService service = newService("key");
        server.enqueue(new MockResponse.Builder().code(404).body("not found").build());
        assertThrows(RestClientResponseException.class, () -> service.retrieve("missing"));
    }

    @Test
    void controllerShouldGateOnDebugAndKey() {
        MoonshotFileService service = mock(MoonshotFileService.class);
        BytedeskProperties properties = mock(BytedeskProperties.class);
        MoonshotFileRestController controller = new MoonshotFileRestController(service, properties);

        ResponseEntity<JsonResult<MoonshotFileListResponse>> disabled = controller.list();
        assertEquals(500, disabled.getBody().getCode());
        assertEquals(403, controller.content("file1").getStatusCode().value());
        verifyNoInteractions(service);

        when(properties.getDebug()).thenReturn(true);
        ResponseEntity<JsonResult<MoonshotFileListResponse>> noKey = controller.list();
        assertEquals(500, noKey.getBody().getCode());
        verify(service).isAvailable();
        verifyNoMoreInteractions(service);
    }

    private MoonshotFileService newService(String apiKey) {
        return new MoonshotFileService(RestClient.builder(), baseUrl, apiKey);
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
