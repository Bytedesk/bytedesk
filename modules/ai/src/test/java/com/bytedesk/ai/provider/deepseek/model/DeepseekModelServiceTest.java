package com.bytedesk.ai.provider.deepseek.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekProperties;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;

/**
 * {@link DeepseekModelService} 单元测试：覆盖官方示例响应的完整解析（含可选元数据缺省）、
 * {@code api_capabilities} 的透传字段，以及上游错误透传。
 */
class DeepseekModelServiceTest {

    private static final String DOCUMENTED_RESPONSE = """
            {"object":"list","data":[
              {"id":"deepseek-flash","object":"model","owned_by":"deepseek","name":"DeepSeek-V4.1-Flash",
               "context_window":1048576,"max_output_tokens":393216,
               "input_modalities":["text","image"],"output_modalities":["text"],
               "effort":{"supported_levels":["low","high","max"],"default_level":"high"},
               "api_capabilities":{"anthropic_messages":{"system_prompt_update":"in-history","tool_update":"addition-only"}}},
              {"id":"deepseek-v4-pro","object":"model","owned_by":"deepseek","name":"DeepSeek-V4-Pro",
               "context_window":1048576,"max_output_tokens":393216,
               "input_modalities":["text"],"output_modalities":["text"],
               "effort":{"supported_levels":["low","high","max"],"default_level":"high"},
               "api_capabilities":{"anthropic_messages":{"system_prompt_update":"leading-only","tool_update":"leading-only"}}}
            ]}
            """;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekModelService service;

    @BeforeEach
    void setUp() {
        DeepseekProperties properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new DeepseekModelService(
                new DeepseekRestClientFactory(builder,
                        new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment())),
                new DeepseekCredentialsResolver(properties, org.mockito.Mockito.mock(LlmProviderRestService.class)));
    }

    @Test
    void listShouldGetModelsAndParseDocumentedResponse() {
        server.expect(requestTo("https://api.deepseek.com/models"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andRespond(withSuccess(DOCUMENTED_RESPONSE, MediaType.APPLICATION_JSON));

        DeepseekModelListResponse response = service.list(null);

        assertEquals("list", response.getObject());
        assertEquals(2, response.getData().size());

        DeepseekModel flash = response.getData().get(0);
        assertEquals("deepseek-flash", flash.getId());
        assertEquals("model", flash.getObject());
        assertEquals("deepseek", flash.getOwnedBy());
        assertEquals("DeepSeek-V4.1-Flash", flash.getName());
        assertEquals(1048576L, flash.getContextWindow());
        assertEquals(393216L, flash.getMaxOutputTokens());
        assertEquals(java.util.List.of("text", "image"), flash.getInputModalities());
        assertEquals(java.util.List.of("text"), flash.getOutputModalities());
        assertEquals(java.util.List.of("low", "high", "max"), flash.getEffort().getSupportedLevels());
        assertEquals("high", flash.getEffort().getDefaultLevel());
        assertEquals("in-history", flash.getApiCapabilities().get("anthropic_messages").get("system_prompt_update"));
        assertEquals("addition-only", flash.getApiCapabilities().get("anthropic_messages").get("tool_update"));

        DeepseekModel pro = response.getData().get(1);
        assertEquals("deepseek-v4-pro", pro.getId());
        assertEquals(java.util.List.of("text"), pro.getInputModalities());
        assertEquals("leading-only", pro.getApiCapabilities().get("anthropic_messages").get("system_prompt_update"));

        server.verify();
    }

    @Test
    void listShouldTolerateModelsWithoutOptionalMetadata() {
        server.expect(requestTo("https://api.deepseek.com/models"))
                .andRespond(withSuccess("""
                        {"object":"list","data":[{"id":"legacy","object":"model","owned_by":"deepseek"}]}
                        """, MediaType.APPLICATION_JSON));

        DeepseekModel legacy = service.list(null).getData().get(0);

        assertEquals("legacy", legacy.getId());
        assertNull(legacy.getName());
        assertNull(legacy.getContextWindow());
        assertNull(legacy.getEffort());
        assertTrue(legacy.getInputModalities().isEmpty());
        assertTrue(legacy.getApiCapabilities().isEmpty());
    }

    @Test
    void listShouldIgnoreUnknownFieldsAndKeepProtocolAttributes() {
        server.expect(requestTo("https://api.deepseek.com/models"))
                .andRespond(withSuccess("""
                        {"object":"list","data":[{"id":"m","object":"model","owned_by":"deepseek","future_field":1,
                          "api_capabilities":{"responses":{"store":"disabled"},"anthropic_messages":{"tool_update":"addition-only"}}}]}
                        """, MediaType.APPLICATION_JSON));

        DeepseekModel model = service.list(null).getData().get(0);

        assertEquals("disabled", model.getApiCapabilities().get("responses").get("store"));
        assertEquals("addition-only", model.getApiCapabilities().get("anthropic_messages").get("tool_update"));
    }

    @Test
    void listShouldPropagateUpstreamError() {
        server.expect(requestTo("https://api.deepseek.com/models"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Authentication Fails\",\"type\":\"authentication_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.UNAUTHORIZED));

        DeepseekApiException e = assertThrows(DeepseekApiException.class, () -> service.list(null));

        assertEquals(401, e.getStatus());
        assertEquals("Authentication Fails", e.getMessage());
    }
}
