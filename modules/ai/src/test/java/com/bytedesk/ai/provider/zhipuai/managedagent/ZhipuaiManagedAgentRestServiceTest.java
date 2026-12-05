/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 09:39:27
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.managedagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.client.response.MockRestResponseCreators;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import org.hamcrest.Matchers;

/**
 * Managed Agents REST 服务单元测试：验证鉴权头、SSE 帧解析与事件解析工具。
 */
class ZhipuaiManagedAgentRestServiceTest {

    private static final String BASE_URL = "https://agent-api.bigmodel.cn/api/agent/managed";

    private ZhipuaiManagedAgentProperties properties;

    private MockRestServiceServer server;

    private ZhipuaiManagedAgentRestService service;

    @BeforeEach
    void setUp() {
        properties = new ZhipuaiManagedAgentProperties();
        properties.setEnabled(true);
        properties.setApiKey("test-key");

        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();

        service = new ZhipuaiManagedAgentRestService(
                properties,
                builder,
                new AcceptEncodingIdentityRestClientCustomizer(deepSeekEnvironment()),
                "chat-key");
    }

    private static MockEnvironment deepSeekEnvironment() {
        return new MockEnvironment().withProperty("spring.ai.deepseek.base-url", "https://api.deepseek.com");
    }


    @Test
    void resolveApiKeyPrefersManagedAgentKeyThenFallsBackToChatKey() {
        assertEquals("test-key", service.resolveApiKey());

        properties.setApiKey("");
        assertEquals("chat-key", service.resolveApiKey());

        properties.setApiKey("   ");
        assertEquals("chat-key", service.resolveApiKey());
    }

    @Test
    void createAgentSendsVersionAndBetaHeadersAndDefaultToolset() {
        server.expect(requestTo(BASE_URL + "/v1/agents"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(header("zai-version", "2026-05-26"))
                .andExpect(header("zai-beta", "managed-agents-2026-09-22"))
                .andExpect(header("Content-Type", "application/json"))
                .andExpect(MockRestRequestMatchers.content().json(
                        "{\"name\":\"bytedesk-agent\",\"model\":\"glm-5.3\",\"tools\":[{\"type\":\"agent_toolset_20260601\"}]}",
                        JsonCompareMode.STRICT))
                .andRespond(withSuccess("{\"id\":\"agent_1\"}", MediaType.APPLICATION_JSON));

        String agent = service.createAgent(null, null, null, null);

        assertEquals("agent_1", ZhipuaiManagedAgentRestService.extractAgentId(agent));
        server.verify();
    }

    @Test
    void sendUserMessageWrapsTextInUserMessageEvent() {
        server.expect(requestTo(BASE_URL + "/v1/sessions/sess_1/events"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(MockRestRequestMatchers.content().json(
                        "{\"events\":[{\"type\":\"user.message\",\"content\":[{\"type\":\"text\",\"text\":\"hello\"}]}]}",
                        JsonCompareMode.STRICT))
                .andRespond(withSuccess("{\"data\":[{\"id\":\"sevt_1\"}]}", MediaType.APPLICATION_JSON));

        service.sendUserMessage("sess_1", "hello");

        server.verify();
    }

    @Test
    void listEventsBuildsQueryParams() {
        server.expect(requestTo(BASE_URL + "/v1/sessions/sess_1/events?order=asc&limit=50&types=agent.message&page=p2"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"data\":[]}", MediaType.APPLICATION_JSON));

        service.listEvents("sess_1", "asc", 50, "agent.message", "p2");

        server.verify();
    }

    @Test
    void listEventsDefaultsToAscOrder() {
        server.expect(requestTo(BASE_URL + "/v1/sessions/sess_1/events?order=asc"))
                .andRespond(withSuccess("{\"data\":[]}", MediaType.APPLICATION_JSON));

        service.listEvents("sess_1", null, null, null, null);

        server.verify();
    }

    @Test
    void streamEventsParsesSseFramesAndSkipsPingComments() throws Exception {
        String sse = ""
                + ": ping\n"
                + "\n"
                + "event: agent.message\n"
                + "data: {\"type\":\"agent.message\",\"content\":[{\"type\":\"text\",\"text\":\"Hel\"}]}\n"
                + "\n"
                + "event: agent.message\n"
                + "data: {\"type\":\"agent.message\",\"content\":[{\"type\":\"text\",\"text\":\"lo\"}]}\n"
                + "\n"
                + ": ping\n"
                + "\n"
                + "data: {\"type\":\"session.status_idle\"}\n"
                + "\n";

        server.expect(requestTo(BASE_URL
                + "/v1/sessions/sess_1/events/stream?event_deltas%5B%5D=agent.message"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Accept", MediaType.TEXT_EVENT_STREAM_VALUE))
                .andRespond(withSuccess(sse, MediaType.TEXT_EVENT_STREAM));

        List<String> received = new ArrayList<>();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();

        ZhipuaiManagedAgentRestService.EventStream stream = service.streamEvents("sess_1", List.of("agent.message"), data -> {
            received.add(data);
            if ("session.status_idle".equals(ZhipuaiManagedAgentRestService.extractEventType(data))) {
                latch.countDown();
            }
        }, error::set);

        assertTrue(latch.await(5, TimeUnit.SECONDS), "stream should reach session.status_idle");
        stream.await();
        assertNull(error.get());
        assertEquals(3, received.size(), "ping comment frames must be skipped");
        assertEquals("session.status_idle", ZhipuaiManagedAgentRestService.extractEventType(received.get(2)));
        assertEquals("Hello", ZhipuaiManagedAgentRestService.extractMessageText(received.get(0))
                + ZhipuaiManagedAgentRestService.extractMessageText(received.get(1)));
        server.verify();
    }

    @Test
    void streamEventsReportsHttpErrorToOnErrorCallback() throws Exception {
        server.expect(requestTo(BASE_URL + "/v1/sessions/bad/events/stream"))
                .andRespond(MockRestResponseCreators.withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.TEXT_PLAIN)
                        .body("not found"));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();

        ZhipuaiManagedAgentRestService.EventStream stream = service.streamEvents("bad", null,
                data -> assertFalse(true, "no data expected"), err -> {
                    error.set(err);
                    latch.countDown();
                });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        stream.await();
        assertTrue(error.get() instanceof IllegalStateException);
        assertTrue(error.get().getMessage().contains("404"));
        server.verify();
    }

    @Test
    void requestsFailFastWhenNoApiKeyConfigured() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer localServer = MockRestServiceServer.bindTo(builder).build();
        ZhipuaiManagedAgentRestService noKeyService = new ZhipuaiManagedAgentRestService(
                properties, builder, new AcceptEncodingIdentityRestClientCustomizer(deepSeekEnvironment()), "");

        properties.setApiKey("");

        assertFalse(noKeyService.isAvailable());
        IllegalStateException ex = assertThrows(IllegalStateException.class, noKeyService::listAgents);
        assertTrue(ex.getMessage().contains("api key"));
        // 快速失败：不应向远端发出任何请求
        localServer.verify();
    }

    @Test
    void extractFileIdsSupportsDataArrayAndEmptyResponse() throws Exception {
        assertEquals(List.of("file_a", "file_b"),
                ZhipuaiManagedAgentRestService.extractFileIds(
                        "{\"data\":[{\"id\":\"file_a\"},{\"id\":\"file_b\"}],\"next_page\":null}"));
        assertEquals(List.of(),
                ZhipuaiManagedAgentRestService.extractFileIds("{\"data\":[]}"));
        assertEquals(List.of(),
                ZhipuaiManagedAgentRestService.extractFileIds(null));
    }

    @Test
    void createSessionPutsAgentAndEnvironmentIdInBody() {
        server.expect(requestTo(BASE_URL + "/v1/sessions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(MockRestRequestMatchers.content().json(
                        "{\"agent\":\"agent_1\",\"environment_id\":\"env_1\",\"title\":\"t\",\"metadata\":{\"k\":\"v\"}}",
                        JsonCompareMode.STRICT))
                .andRespond(withSuccess("{\"id\":\"sess_1\",\"status\":\"idle\"}", MediaType.APPLICATION_JSON));

        String session = service.createSession("agent_1", "env_1", "t", Map.of("metadata", Map.of("k", "v")));

        assertEquals("sess_1", ZhipuaiManagedAgentRestService.extractSessionId(session));
        server.verify();
    }

    @Test
    void createSessionRejectsBlankIdentifiers() {
        assertThrows(IllegalArgumentException.class, () -> service.createSession(" ", "env_1", null, null));
        assertThrows(IllegalArgumentException.class, () -> service.createSession("agent_1", null, null, null));
    }

    @Test
    void sseTimeoutMillisFollowsProperties() {
        properties.setSseReadTimeoutSeconds(600);
        assertEquals(600_000L, service.sseTimeoutMillis());

        properties.setSseReadTimeoutSeconds(0);
        assertEquals(0L, service.sseTimeoutMillis());
    }

    @Test
    void baseUrlTrailingSlashesAreNormalized() {
        properties.setBaseUrl(BASE_URL + "/");

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer localServer = MockRestServiceServer.bindTo(builder).build();
        ZhipuaiManagedAgentRestService localService = new ZhipuaiManagedAgentRestService(
                properties, builder,
                new AcceptEncodingIdentityRestClientCustomizer(deepSeekEnvironment()), "");

        localServer.expect(requestTo(BASE_URL + "/v1/environments"))
                .andRespond(withSuccess("{\"id\":\"env_1\"}", MediaType.APPLICATION_JSON));

        assertEquals("env_1", ZhipuaiManagedAgentRestService.extractEnvironmentId(
                localService.createEnvironment(null, null)));
        localServer.verify();
    }

    @Test
    void extractMessageTextReturnsNullForNonMessageOrInvalidJson() {
        assertNull(ZhipuaiManagedAgentRestService.extractMessageText("not json"));
        assertNull(ZhipuaiManagedAgentRestService.extractMessageText(
                "{\"type\":\"agent.tool_use\",\"name\":\"bash\"}"));
        assertEquals("", ZhipuaiManagedAgentRestService.extractMessageText(
                "{\"type\":\"agent.message\",\"content\":[{\"type\":\"image\"}]}"));
        assertNull(ZhipuaiManagedAgentRestService.extractEventType("not json"));
    }

    @Test
    void uploadFileSendsMultipartPart() {
        server.expect(requestTo(BASE_URL + "/v1/files"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(MockRestRequestMatchers.header(
                        "Content-Type", Matchers.startsWith("multipart/form-data")))
                .andRespond(withSuccess("{\"id\":\"file_1\"}", MediaType.APPLICATION_JSON));

        String file = service.uploadFile(
                new org.springframework.core.io.ByteArrayResource("a,b\n1,2".getBytes(StandardCharsets.UTF_8)) {
                    @Override
                    public String getFilename() {
                        return "data.csv";
                    }
                }, "data.csv");

        assertEquals("file_1", ZhipuaiManagedAgentRestService.extractSessionId(file));
        server.verify();
    }

    @Test
    void streamEventsDoesNotBlockCallerAndCloseReleasesConnection() throws Exception {
        String sse = "data: {\"type\":\"session.status_running\"}\n\n"
                + "data: {\"type\":\"agent.message\",\"content\":[{\"type\":\"text\",\"text\":\"hi\"}]}\n\n";
        // 响应体一直不结束：模拟长连接
        server.expect(requestTo(BASE_URL + "/v1/sessions/sess_1/events/stream"))
                .andRespond(withSuccess(sse, MediaType.TEXT_EVENT_STREAM));

        CountDownLatch gotMessage = new CountDownLatch(2);
        AtomicReference<Throwable> error = new AtomicReference<>();
        long start = System.nanoTime();
        ZhipuaiManagedAgentRestService.EventStream stream = service.streamEvents("sess_1", null,
                data -> gotMessage.countDown(), error::set);
        long returnedAfterMs = (System.nanoTime() - start) / 1_000_000;

        // streamEvents 立即返回，不会因为读取 SSE 而阻塞调用线程
        assertTrue(returnedAfterMs < 1_000, "streamEvents must return without blocking, took " + returnedAfterMs + "ms");
        assertTrue(stream.awaitConnected(5, TimeUnit.SECONDS));
        assertTrue(gotMessage.await(5, TimeUnit.SECONDS));
        assertNull(error.get());

        // 主动关闭后流线程应结束，且不触发 onError
        stream.close();
        stream.await();
        assertTrue(stream.isClosed());
        assertNull(error.get(), "close() must not trigger onError");
        server.verify();
    }
}
