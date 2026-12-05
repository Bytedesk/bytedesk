package com.bytedesk.ai.provider.volcengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.volcengine.model.ArkModelCatalog.Model;
import com.bytedesk.ai.provider.volcengine.model.ArkModelCatalog.OpenApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

/**
 * 模型查询 + 管控面 OpenAPI 签名回归测试（真实本地 HTTP：目录过滤 / V4 签名头 / 响应解包 / 签名稳定性）。
 */
class ArkModelServiceTest {

    private static final String CATALOG_JSON = "{\"site\":\"https://ark.volcengine.com\","
            + "\"generatedAt\":\"2026-12-03T04:34:09Z\",\"models\":["
            + "{\"name\":\"glm-5-4\",\"displayName\":\"GLM-5.4\",\"vendor\":\"智谱AI\",\"domains\":[\"LLM\"],"
            + "\"taskTypes\":[\"Chat\"],\"tags\":[\"agent\"]},"
            + "{\"name\":\"doubao-seedream-4-0\",\"displayName\":\"Seedream 4.0\",\"vendor\":\"字节跳动\","
            + "\"domains\":[\"ComputerVision\"],\"taskTypes\":[\"TextToImage\",\"ImageToImage\"],\"tags\":[]},"
            + "{\"name\":\"doubao-embedding-vision\",\"displayName\":\"Embedding Vision\",\"vendor\":\"字节跳动\","
            + "\"domains\":[\"Embedding\"],\"taskTypes\":[\"MultimodalEmbedding\"],\"tags\":[]}]}";

    private HttpServer server;

    private volatile String capturedQuery;

    private volatile Map<String, String> capturedHeaders;

    private volatile String capturedBody;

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
    void shouldParseCatalogAndFilterByDimensions() {
        ArkModelService service = serviceWithLocalCatalog();
        ArkModelCatalog catalog = service.getCatalog();
        assertEquals(3, catalog.getModels().size());
        assertEquals("https://ark.volcengine.com", catalog.getSite());

        assertEquals(List.of("glm-5-4"), names(service.search("LLM", "Chat", null, null)));
        assertEquals(List.of("doubao-seedream-4-0"), names(service.search("ComputerVision", "TextToImage", null, null)));
        assertEquals(2, service.search(null, null, "字节跳动", null).size());
        assertEquals(List.of("glm-5-4"), names(service.search(null, null, null, "AGENT")));
        assertEquals(List.of(), service.search("Audio", null, null, null));
        assertEquals("doubao-embedding-vision", service.getModel("Doubao-Embedding-Vision").getName());
        assertFalse(service.isOpenApiAvailable());
    }

    @Test
    void shouldSignOpenApiGetRequestWithV4SchemeAndUnwrapResult() {
        serveOpenApi("{\"ResponseMetadata\":{\"RequestId\":\"req-2\",\"Action\":\"GetEndpoint\"},"
                + "\"Result\":{\"Id\":\"ep-1\",\"Name\":\"n\"}}");

        ArkOpenApiClient client = new ArkOpenApiClient("AKTEST", "SKTEST", host());
        OpenApiResponse response = client.get("GetEndpoint", null, Map.of("Id", "ep-1"));

        assertTrue(capturedQuery.contains("Action=GetEndpoint"));
        assertTrue(capturedQuery.contains("Version=2024-01-01"));
        assertTrue(capturedQuery.contains("Id=ep-1"));
        String auth = header("Authorization");
        assertNotNull(auth);
        assertTrue(auth.startsWith("HMAC-SHA256 Credential=AKTEST/"));
        assertTrue(auth.contains("/cn-beijing/ark/request"));
        assertTrue(auth.contains("SignedHeaders=content-type;host;x-date"));
        assertTrue(auth.contains("Signature="));
        String xDate = header("X-Date");
        assertNotNull(xDate);
        assertTrue(xDate.matches("\\d{8}T\\d{6}Z"), xDate);

        assertTrue(response.isSuccess());
        assertEquals("req-2", response.getRequestId());
        assertEquals("ep-1", response.getResult().get("Id"));
    }

    @Test
    void shouldPostOpenApiWithJsonBodyAndUnwrapError() {
        serveOpenApi("{\"ResponseMetadata\":{\"RequestId\":\"req-3\","
                + "\"Error\":{\"Code\":\"Forbidden\",\"Message\":\"no\"}},\"Result\":null}");

        ArkOpenApiClient client = new ArkOpenApiClient("AK", "SK", host());
        OpenApiResponse response = client.post("GetEndpoint", Map.of("Id", "ep-1"));

        assertEquals("{\"Id\":\"ep-1\"}", capturedBody);
        assertEquals("application/json", header("Content-Type"));
        assertFalse(response.isSuccess());
        assertEquals("Forbidden", response.getError().get("Code"));
        assertEquals("req-3", response.getRequestId());
    }

    @Test
    void shouldRequireAkSkAndPassThroughFromService() {
        ArkOpenApiClient noKeys = new ArkOpenApiClient("", "", host());
        assertFalse(noKeys.isAvailable());
        try {
            noKeys.get("ListEndpoints", null, null);
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage().contains("access-key"));
        }

        serveOpenApi("{\"ResponseMetadata\":{\"RequestId\":\"req-4\"},\"Result\":{\"Items\":[]}}");
        ArkModelService service = new ArkModelService(RestClient.builder(), "AK", "SK", host()) {
            @Override
            public ArkModelCatalog getCatalog(boolean refresh) {
                return parseCatalog();
            }
        };
        assertTrue(service.isOpenApiAvailable());
        OpenApiResponse response = service.listEndpoints(1, 10, "prod");
        assertTrue(capturedQuery.contains("Action=ListEndpoints"));
        assertTrue(capturedQuery.contains("PageNumber=1"));
        assertTrue(capturedQuery.contains("PageSize=10"));
        assertTrue(capturedQuery.contains("FilterName=prod"));
        assertTrue(response.isSuccess());
        assertEquals("req-4", response.getRequestId());
    }

    @Test
    void shouldProduceStableSignatureMaterial() {
        byte[] kDate = ArkOpenApiClient.hmacSha256("SK", "20260101");
        byte[] kRegion = ArkOpenApiClient.hmacSha256(kDate, "cn-beijing");
        byte[] kService = ArkOpenApiClient.hmacSha256(kRegion, "ark");
        byte[] kSigning = ArkOpenApiClient.hmacSha256(kService, "request");
        String sig1 = ArkOpenApiClient.hex(ArkOpenApiClient.hmacSha256(kSigning, "sts-1"));
        String sig2 = ArkOpenApiClient.hex(ArkOpenApiClient.hmacSha256(kSigning, "sts-1"));
        String sig3 = ArkOpenApiClient.hex(ArkOpenApiClient.hmacSha256(kSigning, "sts-2"));
        assertEquals(sig1, sig2);
        assertNotEquals(sig1, sig3);
        assertEquals(64, sig1.length());
        // 已知向量：空串 SHA-256
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                ArkOpenApiClient.sha256Hex(""));
        // RFC 3986：空格 → %20，+ → %2B，= → %3D
        assertEquals("a%20b%2Bc%3Dd", ArkOpenApiClient.encode("a b+c=d"));
        TreeMap<String, String> params = new TreeMap<>(Map.of("Version", "2024-01-01", "Action", "ListEndpoints"));
        assertEquals("Action=ListEndpoints&Version=2024-01-01", ArkOpenApiClient.canonicalQuery(params));
    }

    // =====================================================================================
    // 辅助
    // =====================================================================================

    /** 目录 URL 固定为公网地址，测试中用本地 JSON 替换 getCatalog。 */
    private ArkModelService serviceWithLocalCatalog() {
        return new ArkModelService(RestClient.builder(), "", "", "") {
            @Override
            public ArkModelCatalog getCatalog(boolean refresh) {
                return parseCatalog();
            }
        };
    }

    private static ArkModelCatalog parseCatalog() {
        try {
            return new ObjectMapper().readValue(CATALOG_JSON, ArkModelCatalog.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<@Nullable String> names(List<Model> models) {
        return models.stream().map(m -> m.getName()).toList();
    }

    /** HttpServer 会把头名规范化为首字母大写，故大小写不敏感查找。 */
    private String header(String name) {
        for (Map.Entry<String, String> e : capturedHeaders.entrySet()) {
            if (e.getKey().equalsIgnoreCase(name)) {
                return e.getValue();
            }
        }
        return null;
    }

    private String host() {
        return "127.0.0.1:" + server.getAddress().getPort();
    }

    private void serveOpenApi(String body) {
        server.createContext("/", exchange -> {
            capturedQuery = exchange.getRequestURI().getRawQuery();
            capturedHeaders = new HashMap<>();
            exchange.getRequestHeaders().forEach((k, v) -> capturedHeaders.put(k, v.get(0)));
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
