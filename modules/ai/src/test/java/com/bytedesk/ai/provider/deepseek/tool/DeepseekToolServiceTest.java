package com.bytedesk.ai.provider.deepseek.tool;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekProperties;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * {@link DeepseekSearchService} / {@link DeepseekFetchService} 单元测试：
 * 覆盖官方约束校验、请求体序列化（NON_NULL）、响应解析与上游错误透传。
 */
class DeepseekToolServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private DeepseekProperties properties;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekSearchService searchService;

    private DeepseekFetchService fetchService;

    @BeforeEach
    void setUp() {
        properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        DeepseekRestClientFactory factory = new DeepseekRestClientFactory(builder, new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()));
        DeepseekCredentialsResolver resolver = new DeepseekCredentialsResolver(properties,
                org.mockito.Mockito.mock(LlmProviderRestService.class));
        searchService = new DeepseekSearchService(factory, resolver);
        fetchService = new DeepseekFetchService(factory, resolver);
    }

    // ────────────────────────────── search validation ──────────────────────────────

    @Test
    void searchValidateShouldAcceptMinimalQuery() {
        DeepseekSearchRequest request = new DeepseekSearchRequest();
        request.setQuery("DeepSeek");
        assertDoesNotThrow(() -> DeepseekSearchService.validate(request));
    }

    @Test
    void searchValidateShouldRejectBlankOrNullRequest() {
        assertThrows(IllegalArgumentException.class, () -> DeepseekSearchService.validate(null));
        DeepseekSearchRequest blank = new DeepseekSearchRequest();
        blank.setQuery("   ");
        assertThrows(IllegalArgumentException.class, () -> DeepseekSearchService.validate(blank));
    }

    @Test
    void searchValidateShouldEnforceQueryLengthByCodePoints() {
        DeepseekSearchRequest request = new DeepseekSearchRequest();
        // 128 个中文（每个 1 个码点）应通过；129 个应拒绝
        request.setQuery("搜".repeat(128));
        assertDoesNotThrow(() -> DeepseekSearchService.validate(request));
        request.setQuery("搜".repeat(129));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> DeepseekSearchService.validate(request));
        assertTrue(e.getMessage().contains("128"));
    }

    @Test
    void searchValidateShouldEnforceCountRange() {
        DeepseekSearchRequest request = new DeepseekSearchRequest();
        request.setQuery("x");
        request.setCount(1);
        assertDoesNotThrow(() -> DeepseekSearchService.validate(request));
        request.setCount(50);
        assertDoesNotThrow(() -> DeepseekSearchService.validate(request));
        request.setCount(0);
        assertThrows(IllegalArgumentException.class, () -> DeepseekSearchService.validate(request));
        request.setCount(51);
        assertThrows(IllegalArgumentException.class, () -> DeepseekSearchService.validate(request));
        // null 交给服务端默认值
        request.setCount(null);
        assertDoesNotThrow(() -> DeepseekSearchService.validate(request));
    }

    // ────────────────────────────── search http ──────────────────────────────

    @Test
    void searchShouldPostJsonWithOnlyProvidedFieldsAndParseResponse() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"query\":\"DeepSeek API documentation\",\"count\":5,\"need_content\":false}"))
                .andRespond(withSuccess("""
                        {"results":[{"rerank_score":2.4,"title":"DeepSeek V4 released","url":"https://example.com/v4",
                          "snippet":"short","summary":"long summary","content":"","site_name":"Example News",
                          "site_icon":"https://example.com/favicon.ico","date":"2026-06-01T00:00:00+00:00","authority":3}]}
                        """, MediaType.APPLICATION_JSON));

        DeepseekSearchRequest request = new DeepseekSearchRequest();
        request.setQuery("DeepSeek API documentation");
        request.setCount(5);
        request.setNeedContent(false);

        DeepseekSearchResponse response = searchService.search(request, null);

        assertEquals(1, response.getResults().size());
        DeepseekSearchResponse.SearchResult result = response.getResults().get(0);
        assertEquals(2.4, result.getRerankScore());
        assertEquals("DeepSeek V4 released", result.getTitle());
        assertEquals("https://example.com/v4", result.getUrl());
        assertEquals("", result.getContent());
        assertEquals("Example News", result.getSiteName());
        assertEquals("2026-06-01T00:00:00+00:00", result.getDate());
        assertEquals(3, result.getAuthority());
        server.verify();
    }

    @Test
    void searchShouldOmitNullOptionalFields() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/search"))
                .andExpect(content().json("{\"query\":\"hello\"}", JsonCompareMode.STRICT))
                .andRespond(withSuccess("{\"results\":[]}", MediaType.APPLICATION_JSON));

        DeepseekSearchResponse response = searchService.search("hello", null);

        assertTrue(response.getResults().isEmpty());
        server.verify();
    }

    @Test
    void searchShouldPropagateUpstreamError() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/search"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Insufficient Balance\",\"type\":\"quota_error\",\"code\":\"invalid_request_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.PAYMENT_REQUIRED));

        DeepseekApiException e = assertThrows(DeepseekApiException.class, () -> searchService.search("x", null));

        assertEquals(402, e.getStatus());
        assertEquals("Insufficient Balance", e.getMessage());
        assertEquals("quota_error", e.getType());
    }

    // ────────────────────────────── fetch validation ──────────────────────────────

    @Test
    void fetchValidateShouldAcceptHttpAndHttps() {
        assertDoesNotThrow(() -> DeepseekFetchService.validate(fetch("https://api-docs.deepseek.com/zh-cn/")));
        assertDoesNotThrow(() -> DeepseekFetchService.validate(fetch("http://example.com/a?b=1#frag")));
    }

    @Test
    void fetchValidateShouldRejectInvalidUrls() {
        assertThrows(IllegalArgumentException.class, () -> DeepseekFetchService.validate(fetch("   ")));
        assertThrows(IllegalArgumentException.class, () -> DeepseekFetchService.validate(fetch(null)));
        assertThrows(IllegalArgumentException.class, () -> DeepseekFetchService.validate(fetch("ftp://example.com/x")));
        assertThrows(IllegalArgumentException.class, () -> DeepseekFetchService.validate(fetch("not a url")));
        // 官方：不能携带用户名或密码
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekFetchService.validate(fetch("https://user:pass@example.com/x")));
        // 含 host 的要求
        assertThrows(IllegalArgumentException.class, () -> DeepseekFetchService.validate(fetch("https:///path")));
    }

    @Test
    void fetchValidateShouldRejectUrlOver8192() {
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekFetchService.validate(fetch("https://example.com/" + "a".repeat(8192))));
    }

    // ────────────────────────────── fetch http ──────────────────────────────

    @Test
    void fetchShouldPostUrlAndParseMarkdownContent() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/fetch"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"url\":\"https://api-docs.deepseek.com/zh-cn/\"}"))
                .andRespond(withSuccess(
                        "{\"title\":\"首次调用 API | DeepSeek API Docs\",\"content\":\"# 首次调用 API\\n\\nDeepSeek API...\"}",
                        MediaType.APPLICATION_JSON));

        DeepseekFetchResponse response = fetchService.fetch("https://api-docs.deepseek.com/zh-cn/", null);

        assertEquals("首次调用 API | DeepSeek API Docs", response.getTitle());
        assertEquals("# 首次调用 API\n\nDeepSeek API...", response.getContent());
        server.verify();
    }

    @Test
    void fetchShouldPropagateNotFoundWhenPageHasNoExtractableContent() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/fetch"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Failed to fetch the page\",\"type\":\"invalid_request_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.NOT_FOUND));

        DeepseekApiException e = assertThrows(DeepseekApiException.class, () -> fetchService.fetch("https://x.y/", null));

        assertEquals(404, e.getStatus());
        assertNull(e.getCode());
    }

    private static DeepseekFetchRequest fetch(String url) {
        DeepseekFetchRequest request = new DeepseekFetchRequest();
        request.setUrl(url);
        return request;
    }

    @SuppressWarnings("unused")
    private static String json(Object value) throws Exception {
        return MAPPER.writeValueAsString(value);
    }
}
