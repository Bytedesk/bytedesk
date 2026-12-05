package com.bytedesk.ai.provider.volcengine.tokenization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/**
 * 分词 API 回归测试（真实本地 HTTP：请求体形状 + 响应映射 + 校验）。
 */
class ArkTokenizationServiceTest {

    private HttpServer server;

    private volatile String capturedBody;

    private volatile String capturedModelHeader;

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
    void shouldTokenizeTextsAndMapResponse() {
        serve("{\"id\":\"0217441868631536\",\"object\":\"list\",\"created\":1730000000,"
                + "\"model\":\"doubao-seed-2-1-pro-260915\",\"data\":[{\"index\":0,\"object\":\"tokenization\","
                + "\"total_tokens\":4,\"token_ids\":[1,2,3,4],\"offset_mapping\":[[0,1],[1,2],[2,3],[3,4]]},"
                + "{\"index\":1,\"object\":\"tokenization\",\"total_tokens\":2,\"token_ids\":[5,6],"
                + "\"offset_mapping\":[[0,1],[1,2]]}]}");

        ArkTokenizationResult result = service().tokenize("doubao-seed-2-1-pro-260915",
                List.of("天空为什么这么蓝", "花儿为什么这么香"), "u-1");

        assertEquals("doubao-seed-2-1-pro-260915", capturedModelHeader);
        String body = capturedBody;
        assertTrue(body.contains("\"model\":\"doubao-seed-2-1-pro-260915\""));
        assertTrue(body.contains("\"text\":[\"天空为什么这么蓝\",\"花儿为什么这么香\"]"));
        assertTrue(body.contains("\"user\":\"u-1\""));

        assertEquals("0217441868631536", result.getId());
        assertEquals("list", result.getObject());
        assertEquals(1730000000L, result.getCreated());
        assertEquals(2, result.getData().size());
        assertEquals(0, result.getData().get(0).getIndex());
        assertEquals(4L, result.getData().get(0).getTotalTokens());
        assertEquals(List.of(1L, 2L, 3L, 4L), result.getData().get(0).getTokenIds());
        assertEquals(List.of(List.of(0L, 1L), List.of(1L, 2L)), result.getData().get(1).getOffsetMapping());
    }

    @Test
    void shouldTokenizeSingleTextAsStringInput() {
        serve("{\"id\":\"1\",\"object\":\"list\",\"created\":1,\"model\":\"m\",\"data\":[]}");
        service().tokenize("m", "hello");
        assertTrue(capturedBody.contains("\"text\":[\"hello\"]"), capturedBody);
    }

    @Test
    void shouldRejectInvalidInputBeforeCallingUpstream() {
        ArkTokenizationService service = service();
        assertInvalid(() -> service.tokenize("", "x"), "model");
        assertInvalid(() -> service.tokenize("m", (String) ""), "text");
        assertInvalid(() -> service.tokenize("m", List.<String>of(), null), "empty");
        assertInvalid(() -> service.tokenize("m", List.of("a", " "), null), "texts[1]");
        assertInvalid(() -> service.tokenize("m", (List<String>) null, null), "texts");
    }

    @Test
    void controllerShouldNormalizeTextToObjectList() {
        assertEquals(List.of("a"), ArkTokenizationController.toTexts("a"));
        assertEquals(List.of("a", "b"), ArkTokenizationController.toTexts(List.of("a", "b")));
        assertEquals(List.of(), ArkTokenizationController.toTexts(null));
        try {
            ArkTokenizationController.toTexts(42);
        } catch (IllegalArgumentException e) {
            assertNotNull(e.getMessage());
        }
    }

    private ArkTokenizationService service() {
        return new ArkTokenizationService(baseUrl(), "test-api-key");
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

    private void serve(String body) {
        server.createContext("/", exchange -> {
            capturedModelHeader = exchange.getRequestHeaders().getFirst("x-request-model");
            if (capturedModelHeader == null) {
                capturedModelHeader = exchange.getRequestHeaders().getFirst("X-Request-Model");
            }
            capturedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }
}
