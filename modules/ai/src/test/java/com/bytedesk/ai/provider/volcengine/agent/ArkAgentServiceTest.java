package com.bytedesk.ai.provider.volcengine.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import com.volcengine.ark.runtime.models.agent.Agent;
import com.volcengine.ark.runtime.models.agent.CreateAgentRequest;
import com.volcengine.ark.runtime.models.session.Session;
import com.volcengine.ark.runtime.models.skill.Skill;

/**
 * Managed Agents 回归测试（真实本地 HTTP：Agent 创建 / Session 查询 / 事件流 SSE / Skill multipart）。
 */
class ArkAgentServiceTest {

    private HttpServer server;

    private volatile String capturedMethod;

    private volatile String capturedPath;

    private volatile String capturedContentType;

    private volatile byte[] capturedBody;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void shouldCreateAgentAndGetMappingResponse() {
        serveJson(Map.of("/api/v3/agents", "{\"id\":\"agent-1\",\"type\":\"agent\",\"name\":\"support\",\"version\":1,"
                + "\"model\":{\"model_id\":\"doubao-seed-2-1-pro-260915\"}}"));

        CreateAgentRequest request = new CreateAgentRequest();
        request.setName("support");
        Agent agent = service().createAgent(request);

        assertEquals("POST", capturedMethod);
        assertEquals("/api/v3/agents", capturedPath);
        assertTrue(new String(capturedBody, StandardCharsets.UTF_8).contains("\"name\":\"support\""));
        assertEquals("agent-1", agent.getId());
        assertEquals("support", agent.getName());
        assertEquals(1, agent.getVersion());
        assertNotNull(agent.getModel());
    }

    @Test
    void shouldGetSessionAndListEvents() {
        java.util.Map<String, String> routes = new java.util.HashMap<>();
        routes.put("/api/v3/sessions/s-1", "{\"id\":\"s-1\",\"type\":\"session\",\"status\":\"idle\","
                + "\"agent\":{\"id\":\"agent-1\"},\"title\":\"t\"}");
        routes.put("/api/v3/sessions/s-1/events", "{\"data\":[{\"type\":\"agent.message\",\"id\":\"e-1\"}],"
                + "\"next_page\":\"np\"}");
        serveJson(routes);

        Session session = service().getSession("s-1");
        assertEquals("GET", capturedMethod);
        assertEquals("/api/v3/sessions/s-1", capturedPath);
        assertEquals("s-1", session.getId());
        assertEquals("t", session.getTitle());

        var events = service().listEvents("s-1", null, null, null, null, 10, "asc", null, List.of("agent.message"));
        assertEquals("/api/v3/sessions/s-1/events", capturedPath);
        assertEquals(1, events.getData().size());
    }

    @Test
    void shouldStreamSessionEventsUntilDone() {
        String sse = "event: agent.message\n"
                + "data: {\"type\":\"agent.message\",\"id\":\"e-1\",\"content\":\"你好\"}\n\n"
                + "event: agent.tool_call\n"
                + "data: {\"type\":\"agent.tool_call\",\"id\":\"e-2\",\"tool\":\"get_weather\"}\n\n";
        server.createContext("/api/v3/sessions/s-1/events/stream", exchange -> {
            capturedMethod = exchange.getRequestMethod();
            capturedPath = exchange.getRequestURI().getPath();
            byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        List<Map<String, Object>> events = new ArrayList<>();
        List<Throwable> errors = new ArrayList<>();
        service().streamEvents("s-1", events::add, errors::add);

        assertEquals("GET", capturedMethod);
        assertEquals("/api/v3/sessions/s-1/events/stream", capturedPath);
        assertTrue(errors.isEmpty());
        assertEquals(2, events.size());
        assertEquals("agent.message", events.get(0).get("type"));
        assertEquals("你好", events.get(0).get("content"));
        assertEquals("get_weather", events.get(1).get("tool"));
    }

    @Test
    void shouldUploadSkillAsMultipart() {
        serveJson(Map.of("/api/v3/skills", "{\"id\":\"skill-1\",\"object\":\"skill\",\"display_title\":\"demo\"}"));

        Skill skill = service().createSkill("zip".getBytes(StandardCharsets.UTF_8), "demo.zip", "demo");

        assertEquals("POST", capturedMethod);
        assertTrue(capturedContentType.startsWith("multipart/form-data"));
        String body = new String(capturedBody, StandardCharsets.ISO_8859_1);
        assertTrue(body.contains("name=\"files\"; filename=\"demo.zip\""));
        assertTrue(body.contains("name=\"display_title\""));
        assertEquals("skill-1", skill.getId());
    }

    @Test
    void shouldRejectInvalidArgsBeforeCallingUpstream() {
        ArkAgentService service = service();
        assertInvalid(() -> service.getAgent(""), "agentId");
        assertInvalid(() -> service.createAgent(null), "request");
        assertInvalid(() -> service.getSession(" "), "sessionId");
        assertInvalid(() -> service.streamEvents("s", null, null), "onEvent");
        assertInvalid(() -> service.createSkill(new byte[0], "a.zip", null), "empty");
        assertInvalid(() -> service.openSkillContent("", "1"), "skillId");
    }

    private ArkAgentService service() {
        return new ArkAgentService(baseUrl(), "test-api-key");
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static void assertInvalid(Runnable runnable, String fragment) {
        try {
            runnable.run();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains(fragment), e.getMessage());
            return;
        }
        throw new AssertionError("expected IllegalArgumentException containing " + fragment);
    }

    private void serveJson(java.util.Map<String, String> routes) {
        server.createContext("/", exchange -> {
            capturedMethod = exchange.getRequestMethod();
            capturedPath = exchange.getRequestURI().getPath();
            capturedContentType = exchange.getRequestHeaders().getFirst("Content-Type");
            capturedBody = exchange.getRequestBody().readAllBytes();
            String body = routes.getOrDefault(exchange.getRequestURI().getPath(), "{}");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }
}
