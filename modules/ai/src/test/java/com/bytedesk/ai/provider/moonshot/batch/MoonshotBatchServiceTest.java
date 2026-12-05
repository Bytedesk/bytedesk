package com.bytedesk.ai.provider.moonshot.batch;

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

import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

class MoonshotBatchServiceTest {

    private final ObjectMapper mapper = new ObjectMapper();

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
    void createShouldPostRequiredFieldsAndParseBatch() throws Exception {
        enqueue("""
                {"id":"batch1","object":"batch","endpoint":"/v1/chat/completions","input_file_id":"file1",
                 "completion_window":"24h","status":"validating","output_file_id":null,"error_file_id":null,
                 "created_at":1711475054,"request_counts":{"completed":0,"failed":0,"total":100},"metadata":null}
                """);
        MoonshotBatchService service = newService("key");
        MoonshotBatch batch = service.create(new MoonshotBatchCreateRequest("file1", null, "24h", null));

        assertEquals("batch1", batch.getId());
        assertFalse(batch.isTerminal());
        assertEquals(100, batch.getRequestCounts().getTotal());
        JsonNode body = mapper.readTree(take("/v1/batches", "POST").getBody().utf8());
        assertEquals("/v1/chat/completions", body.get("endpoint").asText());
        assertEquals("24h", body.get("completion_window").asText());
        assertFalse(body.has("metadata"));
    }

    @Test
    void createShouldValidateEndpointWindowAndMetadata() {
        MoonshotBatchService service = newService("key");
        assertThrows(IllegalArgumentException.class,
                () -> service.create(new MoonshotBatchCreateRequest(" ", "/v1/chat/completions", "24h", null)));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(new MoonshotBatchCreateRequest("file1", "/v1/responses", "24h", null)));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(new MoonshotBatchCreateRequest("file1", null, " ", null)));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(new MoonshotBatchCreateRequest("file1", null, "24 hours", null)));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(new MoonshotBatchCreateRequest("file1", null, "6h", null)));
        assertThrows(IllegalArgumentException.class,
                () -> service.create(new MoonshotBatchCreateRequest("file1", null, "8d", null)));
        assertThrows(IllegalArgumentException.class, () -> service.create(new MoonshotBatchCreateRequest(
                "file1", null, "3d", Map.of("k", "v".repeat(513)))));
        assertThrows(IllegalArgumentException.class, () -> service.create(
                new MoonshotBatchCreateRequest("file1", null, "1d", Map.of(" ", "v"))));

        // 边界值合法：12h 与 7d
        MoonshotBatchService.validate(new MoonshotBatchCreateRequest("file1", null, "12h", null));
        MoonshotBatchService.validate(new MoonshotBatchCreateRequest("file1", null, "7d", null));
    }

    @Test
    void listShouldForwardCursorAndLimit() throws Exception {
        enqueue("{\"object\":\"list\",\"data\":[],\"has_more\":true}");
        MoonshotBatchService service = newService("key");
        MoonshotBatchListResponse page = service.list("batch_prev", 10);
        assertTrue(page.hasMore());
        RecordedRequest request = take("/v1/batches?after=batch_prev&limit=10", "GET");
        assertNotNull(request);

        assertThrows(IllegalArgumentException.class, () -> service.list(null, 0));
    }

    @Test
    void retrieveAndCancelShouldHitExpectedPaths() throws Exception {
        MoonshotBatchService service = newService("key");
        enqueue("{\"id\":\"batch1\",\"status\":\"completed\",\"completed_at\":1}");
        MoonshotBatch batch = service.retrieve("batch1");
        assertTrue(batch.isCompleted());
        assertTrue(batch.isTerminal());
        take("/v1/batches/batch1", "GET");

        enqueue("{\"id\":\"batch1\",\"status\":\"cancelling\"}");
        assertEquals("cancelling", service.cancel("batch1").getStatus());
        take("/v1/batches/batch1/cancel", "POST");

        assertThrows(IllegalArgumentException.class, () -> service.retrieve(""));
        assertThrows(IllegalArgumentException.class, () -> service.cancel(null));
    }

    @Test
    void servicesShouldRequireApiKeyAndSurfaceUpstreamErrors() {
        MoonshotBatchService noKey = newService("  ");
        assertFalse(noKey.isAvailable());
        assertThrows(IllegalStateException.class, () -> noKey.create("file1"));

        MoonshotBatchService service = newService("key");
        server.enqueue(new MockResponse.Builder().code(401).body("unauthorized").build());
        assertThrows(RestClientResponseException.class, () -> service.retrieve("bad"));
    }

    @Test
    void controllerShouldGateOnDebugAndKey() {
        MoonshotBatchService service = mock(MoonshotBatchService.class);
        BytedeskProperties properties = mock(BytedeskProperties.class);
        MoonshotBatchRestController controller = new MoonshotBatchRestController(service, properties);

        ResponseEntity<JsonResult<MoonshotBatchListResponse>> disabled = controller.list(null, null);
        assertEquals(500, disabled.getBody().getCode());
        verifyNoInteractions(service);

        when(properties.getDebug()).thenReturn(true);
        ResponseEntity<JsonResult<MoonshotBatchListResponse>> noKey = controller.list(null, null);
        assertEquals(500, noKey.getBody().getCode());
        verify(service).isAvailable();
        verifyNoMoreInteractions(service);
    }

    private MoonshotBatchService newService(String apiKey) {
        return new MoonshotBatchService(RestClient.builder(), baseUrl, apiKey);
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
