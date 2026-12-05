package com.bytedesk.ai.provider.deepseek.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

/**
 * {@link DeepseekSearchRestController} / {@link DeepseekFetchRestController} 单元测试：
 * 验证 debug 开关、API Key 开关以及异常到 JsonResult 状态码的映射。
 */
class DeepseekToolRestControllerTest {

    private DeepseekSearchService searchService;

    private DeepseekFetchService fetchService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekSearchRestController searchController;

    private DeepseekFetchRestController fetchController;

    @BeforeEach
    void setUp() {
        searchService = mock(DeepseekSearchService.class);
        fetchService = mock(DeepseekFetchService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        searchController = new DeepseekSearchRestController(searchService, bytedeskProperties);
        fetchController = new DeepseekFetchRestController(fetchService, bytedeskProperties);
    }

    // ---------- gating ----------

    @Test
    void searchShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);
        when(searchService.isAvailable()).thenReturn(true);

        ResponseEntity<JsonResult<DeepseekSearchResponse>> response =
                searchController.search(new DeepseekSearchRequest(), null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("Deepseek search service is not available", response.getBody().getMessage());
        verify(searchService, never()).search(any(DeepseekSearchRequest.class), any());
    }

    @Test
    void fetchShouldBeRejectedWhenApiKeyMissing() {
        when(fetchService.isAvailable()).thenReturn(false);

        ResponseEntity<JsonResult<DeepseekFetchResponse>> response =
                fetchController.fetch(new DeepseekFetchRequest(), null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("Deepseek api key is not configured", response.getBody().getMessage());
        verify(fetchService, never()).fetch(any(DeepseekFetchRequest.class), any());
    }

    @Test
    void searchShouldBypassGateWithProviderUid() {
        when(searchService.isAvailable()).thenReturn(false);
        DeepseekSearchResponse data = new DeepseekSearchResponse();
        when(searchService.search(any(DeepseekSearchRequest.class), org.mockito.ArgumentMatchers.eq("p1"))).thenReturn(data);

        ResponseEntity<JsonResult<DeepseekSearchResponse>> response =
                searchController.search(new DeepseekSearchRequest(), "p1");

        assertEquals(200, response.getBody().getCode());
        org.junit.jupiter.api.Assertions.assertTrue(response.getBody().getData().getResults().isEmpty());
    }

    // ---------- error mapping ----------

    @Test
    void searchShouldMapIllegalArgumentTo400() {
        when(searchService.isAvailable()).thenReturn(true);
        when(searchService.search(any(DeepseekSearchRequest.class), isNull()))
                .thenThrow(new IllegalArgumentException("count must be between 1 and 50"));

        ResponseEntity<JsonResult<DeepseekSearchResponse>> response =
                searchController.search(new DeepseekSearchRequest(), null);

        assertEquals(400, response.getBody().getCode());
        assertEquals("count must be between 1 and 50", response.getBody().getMessage());
        assertNull(response.getBody().getData());
    }

    @Test
    void searchShouldPassThroughUpstreamStatus() {
        when(searchService.isAvailable()).thenReturn(true);
        when(searchService.search(any(DeepseekSearchRequest.class), isNull()))
                .thenThrow(new DeepseekApiException(429, "Rate limit reached", "rate_limit_error", null));

        ResponseEntity<JsonResult<DeepseekSearchResponse>> response =
                searchController.search(new DeepseekSearchRequest(), null);

        assertEquals(429, response.getBody().getCode());
        assertEquals("Rate limit reached", response.getBody().getMessage());
    }

    @Test
    void fetchShouldMapUnexpectedExceptionTo500() {
        when(fetchService.isAvailable()).thenReturn(true);
        when(fetchService.fetch(any(DeepseekFetchRequest.class), isNull())).thenThrow(new RuntimeException("boom"));

        ResponseEntity<JsonResult<DeepseekFetchResponse>> response =
                fetchController.fetch(new DeepseekFetchRequest(), null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("boom", response.getBody().getMessage());
    }

    // ---------- success ----------

    @Test
    void fetchShouldReturnMarkdownOnSuccess() {
        when(fetchService.isAvailable()).thenReturn(true);
        DeepseekFetchResponse data = new DeepseekFetchResponse();
        data.setTitle("t");
        data.setContent("# c");
        when(fetchService.fetch(any(DeepseekFetchRequest.class), isNull())).thenReturn(data);

        ResponseEntity<JsonResult<DeepseekFetchResponse>> response =
                fetchController.fetch(new DeepseekFetchRequest(), null);

        assertEquals(200, response.getBody().getCode());
        assertEquals("t", response.getBody().getData().getTitle());
        assertEquals("# c", response.getBody().getData().getContent());
    }
}
