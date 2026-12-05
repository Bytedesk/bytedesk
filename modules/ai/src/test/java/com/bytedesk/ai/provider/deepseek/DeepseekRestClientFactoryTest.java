package com.bytedesk.ai.provider.deepseek;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;

/**
 * {@link DeepseekRestClientFactory} / {@link DeepseekCredentialsResolver} 单元测试：
 * 覆盖凭据解析（默认 / providerUid / 类型校验）、Authorization 头、Accept-Encoding: identity、
 * 上游错误体到 {@link DeepseekApiException} 的映射，以及客户端缓存复用。
 */
class DeepseekRestClientFactoryTest {

    private DeepseekProperties properties;

    private LlmProviderRestService llmProviderRestService;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        properties = new DeepseekProperties();
        properties.setApiKey("sk-global");
        llmProviderRestService = mock(LlmProviderRestService.class);
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
    }

    private DeepseekRestClientFactory factory() {
        return new DeepseekRestClientFactory(builder, new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()));
    }

    private DeepseekCredentials credentials() {
        return new DeepseekCredentials("https://api.deepseek.com", "sk-global");
    }

    private static LlmProviderEntity provider(String type, String apiKey, String baseUrl) {
        LlmProviderEntity provider = new LlmProviderEntity();
        provider.setType(type);
        provider.setApiKey(apiKey);
        provider.setBaseUrl(baseUrl);
        return provider;
    }

    // ────────────────────────────── credentials ──────────────────────────────

    @Test
    void resolverShouldFallbackToGlobalPropertiesWhenProviderUidBlank() {
        DeepseekCredentialsResolver resolver = new DeepseekCredentialsResolver(properties, llmProviderRestService);

        DeepseekCredentials credentials = resolver.resolve("  ");

        assertEquals("https://api.deepseek.com", credentials.baseUrl());
        assertEquals("sk-global", credentials.apiKey());
        verify(llmProviderRestService, never()).findByUid(anyString());
    }

    @Test
    void resolverShouldRejectUnknownProviderUid() {
        when(llmProviderRestService.findByUid("missing")).thenReturn(Optional.empty());
        DeepseekCredentialsResolver resolver = new DeepseekCredentialsResolver(properties, llmProviderRestService);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolver.resolve("missing"));

        assertTrue(e.getMessage().contains("missing"));
    }

    @Test
    void resolverShouldRejectNonDeepseekProvider() {
        when(llmProviderRestService.findByUid("p1"))
                .thenReturn(Optional.of(provider("openai", "sk-x", null)));
        DeepseekCredentialsResolver resolver = new DeepseekCredentialsResolver(properties, llmProviderRestService);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolver.resolve("p1"));

        assertTrue(e.getMessage().contains("not a deepseek provider"));
    }

    @Test
    void resolverShouldRejectProviderWithoutApiKey() {
        when(llmProviderRestService.findByUid("p1")).thenReturn(Optional.of(provider("deepseek", "  ", null)));
        DeepseekCredentialsResolver resolver = new DeepseekCredentialsResolver(properties, llmProviderRestService);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> resolver.resolve("p1"));

        assertTrue(e.getMessage().contains("api key is not configured"));
    }

    @Test
    void resolverShouldUseProviderBaseUrlAndKey() {
        when(llmProviderRestService.findByUid("p1"))
                .thenReturn(Optional.of(provider("deepseek", "sk-provider", "https://proxy.example.com/v1/")));
        DeepseekCredentialsResolver resolver = new DeepseekCredentialsResolver(properties, llmProviderRestService);

        DeepseekCredentials credentials = resolver.resolve("p1");

        assertEquals("https://proxy.example.com", credentials.baseUrl());
        assertEquals("sk-provider", credentials.apiKey());
    }

    @Test
    void resolverShouldFallbackBaseUrlWhenProviderHasNone() {
        when(llmProviderRestService.findByUid("p1"))
                .thenReturn(Optional.of(provider("deepseek", "sk-provider", null)));
        DeepseekCredentialsResolver resolver = new DeepseekCredentialsResolver(properties, llmProviderRestService);

        DeepseekCredentials credentials = resolver.resolve("p1");

        assertEquals("https://api.deepseek.com", credentials.baseUrl());
        assertEquals("sk-provider", credentials.apiKey());
    }

    // ────────────────────────────── headers ──────────────────────────────

    @Test
    void clientShouldSendBearerTokenAndIdentityEncoding() {
        DeepseekRestClientFactory factory = factory();
        server.expect(requestTo("https://api.deepseek.com/v1/tools/search"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-global"))
                .andExpect(header(HttpHeaders.ACCEPT_ENCODING, "identity"))
                .andRespond(request -> new MockClientHttpResponse("{\"results\":[]}".getBytes(), HttpStatus.OK));

        factory.create(credentials()).post().uri("/v1/tools/search").retrieve().body(String.class);

        server.verify();
    }

    // ────────────────────────────── error mapping ──────────────────────────────

    @Test
    void shouldThrowApiExceptionWithOpenAiErrorFields() {
        DeepseekRestClientFactory factory = factory();
        server.expect(anything())
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"'count' must be between 1 and 50\",\"type\":\"invalid_request_error\",\"param\":\"count\",\"code\":\"invalid_request_error\"}}"
                                .getBytes(),
                        HttpStatus.BAD_REQUEST));

        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> factory.create(credentials()).post().uri("/v1/tools/search").retrieve().body(String.class));

        assertEquals(400, e.getStatus());
        assertEquals("'count' must be between 1 and 50", e.getMessage());
        assertEquals("invalid_request_error", e.getType());
        assertEquals("invalid_request_error", e.getCode());
    }

    @Test
    void shouldFallBackToRawBodyWhenErrorIsNotJson() {
        DeepseekRestClientFactory factory = factory();
        server.expect(anything())
                .andRespond(request -> new MockClientHttpResponse("<html>bad gateway</html>".getBytes(), HttpStatus.BAD_GATEWAY));

        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> factory.create(credentials()).post().uri("/files").retrieve().body(String.class));

        assertEquals(502, e.getStatus());
        assertEquals("<html>bad gateway</html>", e.getMessage());
        assertNull(e.getType());
    }

    @Test
    void shouldReportStatusWhenErrorBodyEmpty() {
        MockClientHttpResponse response = new MockClientHttpResponse(new byte[0], HttpStatus.TOO_MANY_REQUESTS);

        DeepseekApiException e = DeepseekRestClientFactory.toApiException(response);

        assertEquals(429, e.getStatus());
        assertEquals("DeepSeek API error (HTTP 429)", e.getMessage());
    }

    @Test
    void unwrapShouldSurfaceNestedApiException() {
        DeepseekApiException api = new DeepseekApiException(402, "Insufficient Balance");
        RuntimeException wrapped = new RuntimeException(new java.io.IOException(api));

        DeepseekApiException result = DeepseekRestClientFactory.unwrap(wrapped);

        assertInstanceOf(DeepseekApiException.class, result);
        assertEquals(402, result.getStatus());
    }

    // ────────────────────────────── cache ──────────────────────────────

    @Test
    void factoryShouldReuseClientForSameCredentials() {
        DeepseekRestClientFactory factory = factory();
        DeepseekCredentials c = credentials();
        DeepseekCredentials other = new DeepseekCredentials("https://api.deepseek.com", "sk-other");

        RestClient first = factory.create(c);
        RestClient second = factory.create(c);

        assertEquals(first, second, "same credentials must reuse the cached client");
        assertTrue(first != factory.create(other), "different api key must build a different client");
        factory.clearCache();
        assertTrue(first != factory.create(c), "cache must be cleared on demand");
    }

    @Test
    void defaultClientShouldKeepInjectedRequestFactory() {
        // 默认路径必须克隆原 builder 的 request factory（含 Spring Boot 自动配置与测试 mock），
        // 否则单元测试会打到真实网络；显式传 readTimeout 时才按 Boot detect() 重建 factory
        DeepseekRestClientFactory factory = factory();
        server.expect(requestTo("https://api.deepseek.com/models"))
                .andRespond(request -> new MockClientHttpResponse("{\"data\":[]}".getBytes(), HttpStatus.OK));

        factory.create(credentials()).get().uri("/models").retrieve().body(String.class);

        server.verify();
    }
}
