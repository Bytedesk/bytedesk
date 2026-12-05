package com.bytedesk.ai.provider.volcengine.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/**
 * Files API 回归测试（走真实本地 HTTP，覆盖 multipart 上传 / URL 上传 / 查询 / 列表 / 删除 + 参数校验）。
 */
class ArkFileServiceTest {

    private HttpServer server;

    private volatile String capturedMethod;

    private volatile String capturedPath;

    private volatile String capturedQuery;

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
    void shouldUploadMultipartFileAndMapResponse() {
        serveJson(Map.of("/api/v3/files", "{\"object\":\"file\",\"id\":\"file-1\",\"purpose\":\"user_data\","
                + "\"filename\":\"demo.mp4\",\"bytes\":695110,\"mime_type\":\"video/mp4\",\"created_at\":1760759307,"
                + "\"expire_at\":1761364107,\"status\":\"processing\",\"preprocess_configs\":{\"video\":{\"fps\":0.3}}}"));

        ArkFileObject file = service().upload("hello".getBytes(StandardCharsets.UTF_8), "demo.mp4", "video/mp4",
                ArkFileService.PURPOSE_USER_DATA, 1761364107L, 0.3);

        assertEquals("POST", capturedMethod);
        assertEquals("/api/v3/files", capturedPath);
        assertTrue(capturedContentType.startsWith("multipart/form-data"));
        String body = new String(capturedBody, StandardCharsets.UTF_8);
        assertTrue(body.contains("name=\"file\"; filename=\"demo.mp4\""));
        assertTrue(body.contains("name=\"purpose\""));
        assertTrue(body.contains("user_data"));
        assertTrue(body.contains("name=\"expire_at\""));
        assertTrue(body.contains("1761364107"));
        assertTrue(body.contains("name=\"preprocess_configs[video][fps]\""));

        assertEquals("file-1", file.getId());
        assertEquals("user_data", file.getPurpose());
        assertEquals("demo.mp4", file.getFilename());
        assertEquals(695110L, file.getBytes());
        assertEquals("video/mp4", file.getMimeType());
        assertEquals("processing", file.getStatus());
        assertEquals(1760759307L, file.getCreatedAt());
        assertEquals(1761364107L, file.getExpireAt());
        assertNotNull(file.getPreprocessConfigs());
        assertEquals(0.3, file.getPreprocessConfigs().getVideo().getFps());
        assertFalse(file.isActive());
    }

    @Test
    void shouldUploadByUrlThenRetrieveListAndDelete() {
        Map<String, String> routes = new HashMap<>();
        routes.put("/api/v3/files", "{\"object\":\"file\",\"id\":\"file-2\",\"purpose\":\"agent\","
                + "\"status\":\"active\",\"download_url\":\"https://download\"}");
        routes.put("/api/v3/files/file-2", "{\"object\":\"file\",\"id\":\"file-2\",\"purpose\":\"agent\","
                + "\"status\":\"active\",\"download_url\":\"https://download\"}");
        serveJson(routes);

        ArkFileService service = service();
        ArkFileObject uploaded = service.uploadByUrl("https://example.com/a.pdf", ArkFileService.PURPOSE_AGENT, null);
        String body = new String(capturedBody, StandardCharsets.UTF_8);
        assertTrue(body.contains("name=\"url\""));
        assertTrue(body.contains("https://example.com/a.pdf"));
        assertFalse(body.contains("name=\"file\""));
        assertEquals("agent", uploaded.getPurpose());
        assertTrue(uploaded.isActive());

        ArkFileObject retrieved = service.retrieve("file-2");
        assertEquals("GET", capturedMethod);
        assertEquals("/api/v3/files/file-2", capturedPath);
        assertEquals("file-2", retrieved.getId());
        assertEquals("https://download", retrieved.getDownloadUrl());

        // 列表接口按方法 + 路径区分：GET /api/v3/files 返回列表
        // 真实接口返回 object=list；SDK 单值枚举无法解析，已由 platformObjectMapper mixin 放宽
        routes.put("/api/v3/files", "{\"object\":\"list\",\"data\":[{\"object\":\"file\",\"id\":\"file-2\","
                + "\"purpose\":\"agent\",\"status\":\"active\"}],\"first_id\":\"file-2\",\"last_id\":\"file-2\","
                + "\"has_more\":false}");
        ArkFileObject.FilePage page = service.list(10, "file-1", "agent", "asc");
        assertEquals("GET", capturedMethod);
        assertTrue(capturedQuery.contains("limit=10"));
        assertTrue(capturedQuery.contains("after=file-1"));
        assertTrue(capturedQuery.contains("purpose=agent"));
        assertTrue(capturedQuery.contains("order=asc"));
        assertEquals("list", page.getObject());
        assertEquals(1, page.getData().size());
        assertEquals("file-2", page.getFirstId());
        assertFalse(page.getHasMore());

        routes.put("/api/v3/files/file-2", "{\"object\":\"file\",\"id\":\"file-2\",\"deleted\":true}");
        ArkFileObject.Deleted deleted = service.delete("file-2");
        assertEquals("DELETE", capturedMethod);
        assertEquals("file-2", deleted.getId());
        assertTrue(deleted.getDeleted());
    }

    @Test
    void shouldRejectInvalidCommandsBeforeCallingUpstream() {
        ArkFileService service = service();
        assertInvalid(() -> service.upload(new ArkFileService.UploadCommand()), "content or url");
        assertInvalid(() -> service.upload(new ArkFileService.UploadCommand().setContent(new byte[] {1})
                .setUrl("https://x")), "mutually exclusive");
        assertInvalid(() -> service.upload(new ArkFileService.UploadCommand().setContent(new byte[] {1})
                .setPurpose("bad")), "purpose");
        assertInvalid(() -> service.upload(new ArkFileService.UploadCommand().setUrl("https://x")
                .setPurpose(ArkFileService.PURPOSE_VOICE)), "local file");
        assertInvalid(() -> service.upload(new ArkFileService.UploadCommand().setContent(new byte[] {1})
                .setVideoFps(9.0)), "fps");
        assertInvalid(() -> service.upload(new ArkFileService.UploadCommand().setUrl("ftp://x")), "url must start");
        assertInvalid(() -> service.list(10, null, "bad", null), "purpose");
        assertInvalid(() -> service.list(10, null, null, "up"), "order");
        assertInvalid(() -> service.retrieve(""), "fileId");
    }

    @Test
    void shouldWaitUntilActiveAndFailFastOnProcessingError() throws IOException {
        serveJson(Map.of("/api/v3/files/file-3", "{\"object\":\"file\",\"id\":\"file-3\",\"status\":\"active\"}"));
        ArkFileObject active = service().waitUntilActive("file-3", 5000, 10);
        assertEquals("active", active.getStatus());

        server.stop(0);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serveJson(Map.of("/api/v3/files/file-4", "{\"object\":\"file\",\"id\":\"file-4\",\"status\":\"failed\","
                + "\"error\":{\"code\":\"UnsupportedFormat\",\"message\":\"bad\"}}"));
        try {
            service().waitUntilActive("file-4", 5000, 10);
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage().contains("UnsupportedFormat"));
        }
    }

    @Test
    void shouldNotBeAvailableWithoutApiKey() {
        ArkFileService service = new ArkFileService("http://127.0.0.1:1", "");
        assertFalse(service.isAvailable());
        try {
            service.retrieve("x");
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage().contains("api key"));
        }
    }

    // =====================================================================================
    // 辅助
    // =====================================================================================

    private ArkFileService service() {
        return new ArkFileService(baseUrl(), "test-api-key");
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

    private void serveJson(Map<String, String> routes) {
        server.createContext("/", exchange -> {
            capturedMethod = exchange.getRequestMethod();
            capturedPath = exchange.getRequestURI().getPath();
            capturedQuery = exchange.getRequestURI().getQuery();
            capturedContentType = exchange.getRequestHeaders().getFirst("Content-Type");
            capturedBody = exchange.getRequestBody().readAllBytes();
            String json = routes.getOrDefault(exchange.getRequestURI().getPath(), "{}");
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }
}
