package com.bytedesk.ai.provider.moonshot.hostedagent;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

class MoonshotHostedAgentRestServiceTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private MockWebServer server;

    private String baseUrl;

    private MoonshotHostedAgentProperties properties;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        baseUrl = server.url("/").toString();
        properties = new MoonshotHostedAgentProperties();
        properties.setBaseUrl(baseUrl);
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    // ────────────────────────────── auth / version header ──────────────────────────────

    @Test
    void shouldPreferHostedAgentKeyAndFallBackToChatKey() {
        MoonshotHostedAgentRestService fallback = newService("", "chat-key");
        assertEquals("chat-key", fallback.resolveApiKey());
        assertTrue(fallback.isAvailable());

        MoonshotHostedAgentRestService dedicated = newService("agent-key", "chat-key");
        assertEquals("agent-key", dedicated.resolveApiKey());

        MoonshotHostedAgentRestService none = newService("", " ");
        assertFalse(none.isAvailable());
        assertThrows(IllegalStateException.class, () -> none.listAgents(false));
    }

    @Test
    void requestsShouldCarryBearerAndVersionHeaders() throws Exception {
        enqueue("{\"items\":[{\"id\":\"agent_1\",\"name\":\"调研助手\"}],\"next_page_token\":\"tok\"}");
        MoonshotHostedAgentRestService service = newService("agent-key", null);
        String agents = service.listAgents(true);

        assertEquals("agent_1", MoonshotHostedAgentRestService.extractItemIds(agents).get(0));
        assertEquals("tok", MoonshotHostedAgentRestService.extractNextPageToken(agents));
        RecordedRequest request = take("/v1/agents?exclude_multiagent=true", "GET");
        assertEquals("Bearer agent-key", request.getHeaders().get("Authorization"));
        assertEquals("2026-09-01-beta", request.getHeaders().get("kimi-api-version"));
    }

    // ────────────────────────────── agents / environments / sessions ──────────────────────────────

    @Test
    void createAgentShouldApplyDefaultsAndForwardExtraFields() throws Exception {
        enqueue("{\"id\":\"agent_1\",\"version\":\"1\"}");
        MoonshotHostedAgentRestService service = newService("agent-key", null);
        String agent = service.createAgent("调研助手", null, "严谨", null,
                Map.of("description", "d", "name", "ignored", "tools", "ignored"));
        assertEquals("agent_1", MoonshotHostedAgentRestService.extractAgentId(agent));

        JsonNode body = mapper.readTree(take("/v1/agents", "POST").getBody().utf8());
        assertEquals("调研助手", body.get("name").asText());
        assertEquals("kimi-k3.1-pro", body.get("model").asText());
        assertEquals("严谨", body.get("system").asText());
        assertEquals("d", body.get("description").asText());
        assertFalse(body.has("tools"));

        assertThrows(IllegalArgumentException.class, () -> service.createAgent(" ", null, null, null, null));
    }

    @Test
    void environmentLifecycleShouldHitExpectedPaths() throws Exception {
        MoonshotHostedAgentRestService service = newService("agent-key", null);

        enqueue("{\"id\":\"env_1\",\"build_status\":\"building\"}");
        String environment = service.createEnvironment(null, null, Map.of("description", "d"));
        assertEquals("env_1", MoonshotHostedAgentRestService.extractEnvironmentId(environment));
        JsonNode created = mapper.readTree(take("/v1/environments", "POST").getBody().utf8());
        assertEquals("bytedesk-hosted-agent-env", created.get("name").asText());
        assertEquals("cloud", created.at("/config/type").asText());

        enqueue("{\"id\":\"env_1\",\"build_status\":\"ready\"}");
        service.getEnvironment("env_1");
        take("/v1/environments/env_1", "GET");

        enqueue("{\"id\":\"env_1\",\"items\":[]}");
        service.listEnvironments(20, "tok", true);
        RecordedRequest list = take("/v1/environments?page_size=20&page_token=tok&include_archived=true", "GET");
        assertNotNull(list);

        enqueue("{\"id\":\"env_1\"}");
        service.updateEnvironment("env_1", Map.of("description", "new"));
        take("/v1/environments/env_1", "PATCH");

        server.enqueue(new MockResponse.Builder().code(204).build());
        assertTrue(service.archiveEnvironment("env_1").contains("\"archived\":true"));
        take("/v1/environments/env_1/archive", "POST");

        server.enqueue(new MockResponse.Builder().code(204).build());
        assertTrue(service.deleteEnvironment("env_1").contains("\"deleted\":true"));
        take("/v1/environments/env_1", "DELETE");
    }

    @Test
    void sessionLifecycleShouldHitExpectedPaths() throws Exception {
        MoonshotHostedAgentRestService service = newService("agent-key", null);

        enqueue("{\"id\":\"sesn_1\",\"status\":\"idle\"}");
        String session = service.createSession("agent_1", "env_1", Map.of("title", "t", "agent_id", "ignored"));
        assertEquals("sesn_1", MoonshotHostedAgentRestService.extractSessionId(session));
        JsonNode created = mapper.readTree(take("/v1/sessions", "POST").getBody().utf8());
        assertEquals("agent_1", created.get("agent_id").asText());
        assertEquals("env_1", created.get("environment_id").asText());
        assertEquals("t", created.get("title").asText());

        assertThrows(IllegalArgumentException.class, () -> service.createSession(" ", "env_1", null));
        assertThrows(IllegalArgumentException.class, () -> service.createSession("agent_1", null, null));

        enqueue("{\"id\":\"sesn_1\",\"status\":\"running\"}");
        service.getSession("sesn_1");
        take("/v1/sessions/sesn_1", "GET");

        enqueue("{\"items\":[]}");
        service.listSessions(10, null, "updated_at_desc", "agent_1", false);
        RecordedRequest list = take("/v1/sessions?page_size=10&order=updated_at_desc&agent_id=agent_1", "GET");
        assertNotNull(list);

        enqueue("{\"id\":\"sesn_1\"}");
        service.updateSession("sesn_1", Map.of("title", "new"));
        take("/v1/sessions/sesn_1", "PATCH");

        server.enqueue(new MockResponse.Builder().code(204).build());
        service.archiveSession("sesn_1");
        take("/v1/sessions/sesn_1/archive", "POST");

        server.enqueue(new MockResponse.Builder().code(204).build());
        service.deleteSession("sesn_1");
        take("/v1/sessions/sesn_1", "DELETE");
    }

    // ────────────────────────────── events ──────────────────────────────

    @Test
    void sendUserMessageAndInterruptShouldWrapInEventsEnvelope() throws Exception {
        MoonshotHostedAgentRestService service = newService("agent-key", null);

        server.enqueue(new MockResponse.Builder().code(202).body("{\"event_id\":\"evt_1\"}").build());
        service.sendUserMessage("sesn_1", "生成 PPT");
        JsonNode sent = mapper.readTree(take("/v1/sessions/sesn_1/events", "POST").getBody().utf8());
        assertEquals("user.message", sent.at("/events/0/type").asText());
        assertEquals("生成 PPT", sent.at("/events/0/data/content/0/text").asText());

        server.enqueue(new MockResponse.Builder().code(202).build());
        service.interrupt("sesn_1");
        JsonNode interrupted = mapper.readTree(take("/v1/sessions/sesn_1/events", "POST").getBody().utf8());
        assertEquals("user.interrupt", interrupted.at("/events/0/type").asText());

        assertThrows(IllegalArgumentException.class, () -> service.sendUserMessage("sesn_1", " "));
        assertThrows(IllegalArgumentException.class, () -> service.sendEvents("sesn_1", List.of()));
    }

    @Test
    void listEventsShouldPageAndExposeStreamCursor() throws Exception {
        enqueue("{\"items\":[{\"id\":\"sevt_1\"}],\"next_page_token\":\"npt\",\"stream_cursor\":\"4096\"}");
        MoonshotHostedAgentRestService service = newService("agent-key", null);
        String history = service.listEvents("sesn_1", 20, null, "asc");

        assertEquals("sevt_1", MoonshotHostedAgentRestService.extractItemIds(history).get(0));
        assertEquals("npt", MoonshotHostedAgentRestService.extractNextPageToken(history));
        assertEquals("4096", MoonshotHostedAgentRestService.extractStreamCursor(history));
        take("/v1/sessions/sesn_1/events?page_size=20&order=asc", "GET");
    }

    @Test
    void streamEventsShouldSkipControlAndKeepAliveFramesAndForwardCursor() throws Exception {
        enqueueSse("""
                event: control
                id: 4096
                data: {"cursor":"4096","reason":"tail"}

                : hb

                event: session.status
                data: {"id":"sevt_a","type":"session.status","data":{"status":"running"}}

                event: agent.message
                data: {"id":"sevt_b","type":"agent.message","data":{"content":[{"type":"text","text":"PPT 已生成"}]}}

                event: session.status
                data: {"id":"sevt_c","type":"session.status","data":{"status":"idle"}}
                """);
        MoonshotHostedAgentRestService service = newService("agent-key", null);
        List<String> frames = new ArrayList<>();
        MoonshotHostedAgentRestService.EventStream stream = service.streamEvents("sesn_1", "4095", null, true, frames::add, null);
        assertTrue(stream.awaitConnected(5, TimeUnit.SECONDS));
        stream.await();

        assertEquals(3, frames.size());
        assertEquals("running", MoonshotHostedAgentRestService.extractSessionStatus(frames.get(0)));
        assertEquals("agent.message", MoonshotHostedAgentRestService.extractEventType(frames.get(1)));
        assertEquals("PPT 已生成", MoonshotHostedAgentRestService.extractMessageText(frames.get(1)));
        assertEquals("idle", MoonshotHostedAgentRestService.extractSessionStatus(frames.get(2)));

        RecordedRequest request = take("/v1/sessions/sesn_1/events/stream?cursor=4095&include_deltas=true", "GET");
        assertEquals(MediaType.TEXT_EVENT_STREAM_VALUE, request.getHeaders().get("Accept"));
        assertEquals("2026-09-01-beta", request.getHeaders().get("kimi-api-version"));
        assertNull(request.getHeaders().get("Last-Event-ID"));

        assertThrows(IllegalArgumentException.class,
                () -> service.streamEvents(" ", null, null, null, data -> { }, null));
    }

    @Test
    void streamEventsShouldSendLastEventIdHeaderWhenCursorAbsent() throws Exception {
        enqueueSse("data: {\"type\":\"session.status\",\"data\":{\"status\":\"idle\"}}\n\n");
        MoonshotHostedAgentRestService service = newService("agent-key", null);
        MoonshotHostedAgentRestService.EventStream stream = service.streamEvents("sesn_1", null, "4096", false, data -> { }, null);
        stream.await();

        RecordedRequest request = take("/v1/sessions/sesn_1/events/stream", "GET");
        assertEquals("4096", request.getHeaders().get("Last-Event-ID"));
    }

    // ────────────────────────────── artifacts / files / resources ──────────────────────────────

    @Test
    void artifactsAndSessionFilesShouldHitExpectedPaths() throws Exception {
        MoonshotHostedAgentRestService service = newService("agent-key", null);

        enqueue("{\"items\":[{\"id\":\"arti_1\"}]}");
        assertEquals("arti_1", MoonshotHostedAgentRestService.extractItemIds(
                service.listArtifacts("sesn_1", 20, null)).get(0));
        take("/v1/artifacts?page_size=20&session_id=sesn_1", "GET");

        server.enqueue(new MockResponse.Builder().body("pptx-bytes").build());
        assertArrayEquals("pptx-bytes".getBytes(StandardCharsets.UTF_8), service.downloadArtifactContent("arti_1"));
        take("/v1/artifacts/arti_1/content", "GET");

        enqueue("{\"items\":[{\"name\":\"report.pptx\",\"path\":\"output/report.pptx\"}]}");
        service.listSessionFilesystem("sesn_1", "output");
        take("/v1/sessions/sesn_1/filesystem?prefix=output", "GET");

        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/vnd.openxmlformats-officedocument.presentationml.presentation")
                .body("ppt").build());
        ResponseEntity<byte[]> file = service.downloadSessionFile("sesn_1", "output/report.pptx");
        assertArrayEquals("ppt".getBytes(StandardCharsets.UTF_8), file.getBody());
        assertTrue(file.getHeaders().getContentType().toString().contains("presentationml"));
        take("/v1/sessions/sesn_1/filesystem/raw?path=output/report.pptx", "GET");

        assertThrows(IllegalArgumentException.class, () -> service.listSessionFilesystem(" ", null));
        assertThrows(IllegalArgumentException.class, () -> service.downloadSessionFile("sesn_1", " "));
        assertThrows(IllegalArgumentException.class, () -> service.downloadArtifactContent(null));
    }

    @Test
    void sessionResourcesShouldBindAndUnbind() throws Exception {
        MoonshotHostedAgentRestService service = newService("agent-key", null);

        enqueue("{\"id\":\"sres_1\",\"type\":\"file\"}");
        service.addSessionFileResource("sesn_1", "file_1");
        JsonNode body = mapper.readTree(take("/v1/sessions/sesn_1/resources", "POST").getBody().utf8());
        assertEquals("file", body.get("type").asText());
        assertEquals("file_1", body.get("file_id").asText());

        server.enqueue(new MockResponse.Builder().code(204).build());
        service.removeSessionResource("sesn_1", "sres_1");
        take("/v1/sessions/sesn_1/resources/sres_1", "DELETE");

        assertThrows(IllegalArgumentException.class, () -> service.addSessionFileResource("sesn_1", " "));
    }

    @Test
    void upstreamErrorsShouldPropagate() {
        MoonshotHostedAgentRestService service = newService("agent-key", null);
        server.enqueue(new MockResponse.Builder().code(409).body("{\"error\":{\"type\":\"conflict_error\"}}").build());
        assertThrows(RestClientResponseException.class, () -> service.updateAgent("agent_1", Map.of("system", "x")));
    }

    @Test
    void controllerShouldGateOnDebug() {
        MoonshotHostedAgentRestService service = mock(MoonshotHostedAgentRestService.class);
        BytedeskProperties properties = mock(BytedeskProperties.class);
        MoonshotHostedAgentController controller = new MoonshotHostedAgentController(service, properties);

        ResponseEntity<String> agents = controller.listAgents(false);
        assertEquals(200, agents.getStatusCode().value());
        assertTrue(agents.getBody().contains("service_unavailable"));
        assertEquals(403, controller.downloadArtifact("arti_1").getStatusCode().value());
        assertNull(controller.streamEvents("sesn_1", null, false, null));
        verifyNoInteractions(service);

        when(properties.getDebug()).thenReturn(true);
        ResponseEntity<String> badSession = controller.createSession(Map.of("agent_id", "a"));
        assertTrue(badSession.getBody().contains("agent_id and environment_id are required"));
        verifyNoInteractions(service);
    }

    private MoonshotHostedAgentRestService newService(String hostedAgentKey, String chatKey) {
        properties.setApiKey(hostedAgentKey);
        return new MoonshotHostedAgentRestService(properties, RestClient.builder(), chatKey);
    }

    private void enqueue(String body) {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "application/json").body(body).build());
    }

    private void enqueueSse(String body) {
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", MediaType.TEXT_EVENT_STREAM_VALUE)
                .body(body).build());
    }

    private RecordedRequest take(String target, String method) throws InterruptedException {
        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(request, "expected a request to " + target);
        assertEquals(target, request.getTarget());
        assertEquals(method, request.getMethod());
        return request;
    }
}
