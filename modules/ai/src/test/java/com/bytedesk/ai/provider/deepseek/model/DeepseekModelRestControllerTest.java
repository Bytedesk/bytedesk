package com.bytedesk.ai.provider.deepseek.model;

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
 * {@link DeepseekModelRestController} 单元测试：验证 debug / API Key 开关与异常到 JsonResult 状态码的映射。
 */
class DeepseekModelRestControllerTest {

    private DeepseekModelService modelService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekModelRestController controller;

    @BeforeEach
    void setUp() {
        modelService = mock(DeepseekModelService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekModelRestController(modelService, bytedeskProperties);
    }

    @Test
    void listShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);
        when(modelService.isAvailable()).thenReturn(true);

        ResponseEntity<JsonResult<DeepseekModelListResponse>> response = controller.list(null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("Deepseek model service is not available", response.getBody().getMessage());
        verify(modelService, never()).list(isNull());
    }

    @Test
    void listShouldBeRejectedWhenApiKeyMissing() {
        when(modelService.isAvailable()).thenReturn(false);

        ResponseEntity<JsonResult<DeepseekModelListResponse>> response = controller.list(null);

        assertEquals("Deepseek api key is not configured", response.getBody().getMessage());
    }

    @Test
    void listShouldBypassGateWithProviderUid() {
        when(modelService.isAvailable()).thenReturn(false);
        when(modelService.list(org.mockito.ArgumentMatchers.eq("p1"))).thenReturn(new DeepseekModelListResponse());

        ResponseEntity<JsonResult<DeepseekModelListResponse>> response = controller.list("p1");

        assertEquals(200, response.getBody().getCode());
    }

    @Test
    void listShouldPassThroughUpstreamStatus() {
        when(modelService.isAvailable()).thenReturn(true);
        when(modelService.list(isNull()))
                .thenThrow(new DeepseekApiException(401, "Authentication Fails", "authentication_error", null));

        ResponseEntity<JsonResult<DeepseekModelListResponse>> response = controller.list(null);

        assertEquals(401, response.getBody().getCode());
        assertEquals("Authentication Fails", response.getBody().getMessage());
    }

    @Test
    void listShouldMapUnexpectedExceptionTo500() {
        when(modelService.isAvailable()).thenReturn(true);
        when(modelService.list(isNull())).thenThrow(new RuntimeException("boom"));

        ResponseEntity<JsonResult<DeepseekModelListResponse>> response = controller.list(null);

        assertEquals(500, response.getBody().getCode());
    }
}
