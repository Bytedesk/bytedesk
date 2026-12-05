package com.bytedesk.ai.provider.deepseek.balance;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * {@link DeepseekBalanceRestController} 单元测试：验证 debug / API Key 开关与异常到 JsonResult 状态码的映射。
 */
class DeepseekBalanceRestControllerTest {

    private DeepseekBalanceService balanceService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekBalanceRestController controller;

    @BeforeEach
    void setUp() {
        balanceService = mock(DeepseekBalanceService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekBalanceRestController(balanceService, bytedeskProperties);
    }

    @Test
    void getBalanceShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);
        when(balanceService.isAvailable()).thenReturn(true);

        ResponseEntity<JsonResult<DeepseekBalanceResponse>> response = controller.getBalance(null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("Deepseek balance service is not available", response.getBody().getMessage());
        verify(balanceService, never()).getBalance(isNull());
    }

    @Test
    void getBalanceShouldBeRejectedWhenApiKeyMissing() {
        when(balanceService.isAvailable()).thenReturn(false);

        ResponseEntity<JsonResult<DeepseekBalanceResponse>> response = controller.getBalance(null);

        assertEquals("Deepseek api key is not configured", response.getBody().getMessage());
    }

    @Test
    void getBalanceShouldBypassGateWithProviderUid() {
        when(balanceService.isAvailable()).thenReturn(false);
        DeepseekBalanceResponse data = new DeepseekBalanceResponse();
        data.setIsAvailable(true);
        when(balanceService.getBalance(org.mockito.ArgumentMatchers.eq("p1"))).thenReturn(data);

        ResponseEntity<JsonResult<DeepseekBalanceResponse>> response = controller.getBalance("p1");

        assertEquals(200, response.getBody().getCode());
        assertEquals(Boolean.TRUE, response.getBody().getData().getIsAvailable());
    }

    @Test
    void getBalanceShouldPassThroughUpstreamStatus() {
        when(balanceService.isAvailable()).thenReturn(true);
        when(balanceService.getBalance(isNull()))
                .thenThrow(new DeepseekApiException(401, "Authentication Fails", "authentication_error", null));

        ResponseEntity<JsonResult<DeepseekBalanceResponse>> response = controller.getBalance(null);

        assertEquals(401, response.getBody().getCode());
    }

    @Test
    void getBalanceShouldMapUnexpectedExceptionTo500() {
        when(balanceService.isAvailable()).thenReturn(true);
        when(balanceService.getBalance(isNull())).thenThrow(new RuntimeException("boom"));

        ResponseEntity<JsonResult<DeepseekBalanceResponse>> response = controller.getBalance(null);

        assertEquals(500, response.getBody().getCode());
    }
}
