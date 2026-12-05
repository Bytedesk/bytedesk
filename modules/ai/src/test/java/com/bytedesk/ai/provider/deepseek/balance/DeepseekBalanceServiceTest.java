package com.bytedesk.ai.provider.deepseek.balance;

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
 * {@link DeepseekBalanceService} 单元测试：覆盖官方示例解析（金额保持字符串）、
 * 字段缺省容错与上游错误透传。
 */
class DeepseekBalanceServiceTest {

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekBalanceService service;

    @BeforeEach
    void setUp() {
        DeepseekProperties properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new DeepseekBalanceService(
                new DeepseekRestClientFactory(builder,
                        new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment())),
                new DeepseekCredentialsResolver(properties, org.mockito.Mockito.mock(LlmProviderRestService.class)));
    }

    @Test
    void getBalanceShouldParseDocumentedResponseKeepingStringAmounts() {
        server.expect(requestTo("https://api.deepseek.com/user/balance"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andRespond(withSuccess("""
                        {"is_available":true,"balance_infos":[
                          {"currency":"CNY","total_balance":"110.00","granted_balance":"10.00","topped_up_balance":"100.00"},
                          {"currency":"USD","total_balance":"0.50","granted_balance":"0.00","topped_up_balance":"0.50"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        DeepseekBalanceResponse response = service.getBalance(null);

        assertEquals(Boolean.TRUE, response.getIsAvailable());
        assertEquals(2, response.getBalanceInfos().size());
        DeepseekBalanceResponse.BalanceInfo cny = response.getBalanceInfos().get(0);
        assertEquals("CNY", cny.getCurrency());
        // 官方为字符串：不做数值解析，保留原格式
        assertEquals("110.00", cny.getTotalBalance());
        assertEquals("10.00", cny.getGrantedBalance());
        assertEquals("100.00", cny.getToppedUpBalance());
        assertEquals("USD", response.getBalanceInfos().get(1).getCurrency());
        assertEquals("0.50", response.getBalanceInfos().get(1).getTotalBalance());
        server.verify();
    }

    @Test
    void getBalanceShouldTolerateMissingOptionalFields() {
        server.expect(requestTo("https://api.deepseek.com/user/balance"))
                .andRespond(withSuccess("{\"is_available\":false}", MediaType.APPLICATION_JSON));

        DeepseekBalanceResponse response = service.getBalance(null);

        assertEquals(Boolean.FALSE, response.getIsAvailable());
        assertTrue(response.getBalanceInfos().isEmpty());

        server.reset();
        server.expect(requestTo("https://api.deepseek.com/user/balance"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertNull(service.getBalance(null).getIsAvailable());
    }

    @Test
    void getBalanceShouldPropagateUpstreamError() {
        server.expect(requestTo("https://api.deepseek.com/user/balance"))
                .andRespond(request -> new MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Authentication Fails\",\"type\":\"authentication_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        HttpStatus.UNAUTHORIZED));

        DeepseekApiException e = assertThrows(DeepseekApiException.class, () -> service.getBalance(null));

        assertEquals(401, e.getStatus());
        assertEquals("Authentication Fails", e.getMessage());
    }
}
