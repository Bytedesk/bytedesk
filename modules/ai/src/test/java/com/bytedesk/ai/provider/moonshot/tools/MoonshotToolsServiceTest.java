package com.bytedesk.ai.provider.moonshot.tools;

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

import java.util.List;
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

class MoonshotToolsServiceTest {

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

    // ────────────────────────────── search ──────────────────────────────

    @Test
    void searchBasicShouldStripProOnlyFieldsAndParseResults() throws Exception {
        enqueue("""
                {"search_results":[{"authority":"S","date":"2026-06-01","icon":"https://i/favicon.ico","mime":"text/html",
                  "site_name":"Kimi API","snippet":"文档入口。","text":"正文","title":"API 概述",
                  "url":"https://platform.kimi.com/docs/api/overview"}]}
                """);
        MoonshotToolsService service = newService("key");
        MoonshotSearchRequest request = new MoonshotSearchRequest();
        request.setTextQuery("Kimi K2 模型 发布");
        request.setLimit(5);
        request.setTimeoutSeconds(10);
        request.setIncludeContent(true);
        request.setSites(List.of("moonshot.cn"));
        request.setTimeWindow(new MoonshotSearchRequest.TimeWindow("2026-01", "2026-09"));
        MoonshotSearchResponse response = service.search(request);

        assertTrue(response.hasResults());
        assertEquals("Kimi API", response.getSearchResults().get(0).getSiteName());
        assertEquals("正文", response.getSearchResults().get(0).getText());

        JsonNode body = mapper.readTree(take("/v1/tools/search", "POST").getBody().utf8());
        assertEquals("Kimi K2 模型 发布", body.get("text_query").asText());
        assertEquals(5, body.get("limit").asInt());
        assertTrue(body.get("include_content").asBoolean());
        assertFalse(body.has("sites"));
        assertFalse(body.has("time_window"));
    }

    @Test
    void searchProShouldStripBasicOnlyFieldAndParseChunks() throws Exception {
        enqueue("""
                {"search_results":[{"authority":"S","date":"2026-06-01","icon":"","mime":"text/html","site_name":"Kimi API",
                  "snippet":"","title":"API 概述","url":"https://e.com",
                  "chunks":[{"text":"片段","score":1.23}]}]}
                """);
        MoonshotToolsService service = newService("key");
        MoonshotSearchRequest request = new MoonshotSearchRequest();
        request.setTextQuery("Kimi K2 模型 发布");
        request.setIncludeContent(true);
        request.setSites(List.of("moonshot.cn", "kimi.com"));
        MoonshotSearchResponse response = service.searchPro(request);

        assertEquals(1.23, response.getSearchResults().get(0).getChunks().get(0).getScore());
        JsonNode body = mapper.readTree(take("/v1/tools/search_pro", "POST").getBody().utf8());
        assertFalse(body.has("include_content"));
        assertEquals(2, body.get("sites").size());
    }

    @Test
    void searchShouldValidateOfficialConstraints() {
        MoonshotToolsService service = newService("key");
        assertThrows(IllegalArgumentException.class, () -> service.search(" "));
        assertThrows(IllegalArgumentException.class, () -> {
            MoonshotSearchRequest request = new MoonshotSearchRequest();
            request.setTextQuery("x");
            request.setLimit(21);
            service.search(request);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            MoonshotSearchRequest request = new MoonshotSearchRequest();
            request.setTextQuery("x");
            request.setTimeoutSeconds(61);
            service.search(request);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            MoonshotSearchRequest request = new MoonshotSearchRequest();
            request.setTextQuery("x");
            request.setSites(List.of("a.com", "b.com", "c.com", "d.com", "e.com", "f.com"));
            service.searchPro(request);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            MoonshotSearchRequest request = new MoonshotSearchRequest();
            request.setTextQuery("x");
            request.setSites(List.of("has space.com"));
            service.searchPro(request);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            MoonshotSearchRequest request = new MoonshotSearchRequest();
            request.setTextQuery("x");
            request.setTimeWindow(new MoonshotSearchRequest.TimeWindow("2026/01", "2026-09"));
            service.searchPro(request);
        });
    }

    // ────────────────────────────── fetch ──────────────────────────────

    @Test
    void fetchShouldPostUrlAndParseMarkdown() throws Exception {
        enqueue("{\"url\":\"https://platform.kimi.com/docs/api/overview\",\"markdown\":\"# API 概述\",\"title\":\"API 概述\"}");
        MoonshotToolsService service = newService("key");
        MoonshotFetchRequest.FetchResponse response = service.fetch("https://platform.kimi.com/docs/api/overview");
        assertEquals("API 概述", response.getTitle());
        assertEquals("# API 概述", response.getMarkdown());
        JsonNode body = mapper.readTree(take("/v1/tools/fetch", "POST").getBody().utf8());
        assertEquals("https://platform.kimi.com/docs/api/overview", body.get("url").asText());

        assertThrows(IllegalArgumentException.class, () -> service.fetch("ftp://example.com/a"));
        assertThrows(IllegalArgumentException.class, () -> service.fetch(" "));
    }

    // ────────────────────────────── models / tokens / balance ──────────────────────────────

    @Test
    void listModelsAndBalanceShouldUseGet() throws Exception {
        enqueue("{\"object\":\"list\",\"data\":[{\"id\":\"kimi-k3.1-pro\",\"object\":\"model\",\"created\":1,"
                + "\"owned_by\":\"moonshot\",\"context_length\":1048576,\"supports_image_in\":true,"
                + "\"supports_video_in\":false,\"supports_reasoning\":true}]}");
        enqueue("{\"code\":0,\"data\":{\"available_balance\":49.58,\"voucher_balance\":46.58,\"cash_balance\":3.0},"
                + "\"scode\":\"0x0\",\"status\":true}");
        MoonshotToolsService service = newService("key");

        MoonshotModelListResponse models = service.listModels();
        assertEquals("kimi-k3.1-pro", models.getData().get(0).getId());
        assertEquals(1048576, models.getData().get(0).getContextLength());
        assertTrue(models.getData().get(0).getSupportsImageIn());
        take("/v1/models", "GET");

        MoonshotBalanceResponse balance = service.balance();
        assertTrue(balance.isOk());
        assertEquals(49.58, balance.getData().getAvailableBalance());
        take("/v1/users/me/balance", "GET");
    }

    @Test
    void estimateTokenCountShouldPostMessagesAndParseTotal() throws Exception {
        enqueue("{\"data\":{\"total_tokens\":80}}");
        MoonshotToolsService service = newService("key");
        int tokens = service.estimateTokenCount("kimi-k3.1-pro",
                List.of(Map.of("role", "user", "content", "你好")));
        assertEquals(80, tokens);
        JsonNode body = mapper.readTree(take("/v1/tokenizers/estimate-token-count", "POST").getBody().utf8());
        assertEquals("kimi-k3.1-pro", body.get("model").asText());

        assertThrows(IllegalArgumentException.class,
                () -> service.estimateTokenCount(new MoonshotEstimateTokenRequest("kimi-k3.1-pro", List.of())));
        assertThrows(IllegalArgumentException.class, () -> service.estimateTokenCount(
                new MoonshotEstimateTokenRequest(" ", List.of(Map.of("role", "user", "content", "x")))));
    }

    @Test
    void servicesShouldRequireApiKeyAndSurfaceUpstreamErrors() {
        MoonshotToolsService noKey = newService("  ");
        assertFalse(noKey.isAvailable());
        assertThrows(IllegalStateException.class, noKey::listModels);

        MoonshotToolsService service = newService("key");
        server.enqueue(new MockResponse.Builder().code(401).body("unauthorized").build());
        assertThrows(RestClientResponseException.class, service::balance);
    }

    // ────────────────────────────── controller ──────────────────────────────

    @Test
    void controllerShouldRejectWhenDebugDisabled() {
        MoonshotToolsService service = mock(MoonshotToolsService.class);
        BytedeskProperties properties = mock(BytedeskProperties.class);
        MoonshotToolsRestController controller = new MoonshotToolsRestController(service, properties);

        ResponseEntity<JsonResult<MoonshotSearchResponse>> search = controller.search(new MoonshotSearchRequest());
        assertEquals(500, search.getBody().getCode());
        assertEquals(500, controller.balance().getBody().getCode());
        verifyNoInteractions(service);
    }

    @Test
    void controllerShouldReturnUnavailableWhenKeyMissing() {
        MoonshotToolsService service = mock(MoonshotToolsService.class);
        BytedeskProperties properties = mock(BytedeskProperties.class);
        when(properties.getDebug()).thenReturn(true);
        MoonshotToolsRestController controller = new MoonshotToolsRestController(service, properties);

        ResponseEntity<JsonResult<MoonshotModelListResponse>> response = controller.listModels();
        assertEquals(500, response.getBody().getCode());
        verify(service).isAvailable();
        verifyNoMoreInteractions(service);
    }

    private MoonshotToolsService newService(String apiKey) {
        return new MoonshotToolsService(RestClient.builder(), baseUrl, apiKey);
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
