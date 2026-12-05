package com.bytedesk.ai.provider.deepseek.completion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

/**
 * {@link DeepseekCompletionRestController} 单元测试：验证 debug / API Key 开关、
 * {@code stream} 分流以及异常到 JsonResult 状态码的映射。
 */
class DeepseekCompletionRestControllerTest {

    private DeepseekCompletionService completionService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekCompletionRestController controller;

    @BeforeEach
    void setUp() {
        completionService = mock(DeepseekCompletionService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekCompletionRestController(completionService, bytedeskProperties);
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonResult<T> body(Object response) {
        return ((ResponseEntity<JsonResult<T>>) response).getBody();
    }

    @Test
    void createShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);
        when(completionService.isAvailable()).thenReturn(true);
        DeepseekCompletionRequest request = DeepseekCompletionRequest.of("m", "p");

        Object response = controller.create(request, null);

        assertEquals(500, body(response).getCode());
        assertEquals("Deepseek completion service is not available", body(response).getMessage());
        verify(completionService, never()).complete(any(), any());
    }

    @Test
    void createShouldBeRejectedWhenApiKeyMissing() {
        when(completionService.isAvailable()).thenReturn(false);

        Object response = controller.create(DeepseekCompletionRequest.of("m", "p"), null);

        assertEquals("Deepseek api key is not configured", body(response).getMessage());
    }

    @Test
    void createShouldBypassGateWithProviderUid() {
        when(completionService.isAvailable()).thenReturn(false);
        when(completionService.complete(any(), org.mockito.ArgumentMatchers.eq("p1")))
                .thenReturn(new DeepseekCompletionResponse());

        Object response = controller.create(DeepseekCompletionRequest.of("m", "p"), "p1");

        assertEquals(200, body(response).getCode());
    }

    @Test
    void createShouldReturnJsonResultWhenStreamFalseOrAbsent() {
        when(completionService.isAvailable()).thenReturn(true);
        DeepseekCompletionResponse data = new DeepseekCompletionResponse();
        data.setId("c1");
        when(completionService.complete(any(), isNull())).thenReturn(data);

        Object response = controller.create(DeepseekCompletionRequest.of("m", "p"), null);

        assertInstanceOf(ResponseEntity.class, response);
        assertEquals("c1", DeepseekCompletionResponse.class.cast(body(response).getData()).getId());
        verify(completionService, never()).completeStreamToEmitter(any(), any(), anyLong());
    }

    @Test
    void createShouldReturnSseEmitterWhenStreamTrue() {
        when(completionService.isAvailable()).thenReturn(true);
        when(completionService.completeStreamToEmitter(any(), isNull(), anyLong())).thenReturn(new SseEmitter(0L));
        DeepseekCompletionRequest request = DeepseekCompletionRequest.of("m", "p");
        request.setStream(true);

        Object response = controller.create(request, null);

        assertInstanceOf(SseEmitter.class, response);
        verify(completionService, never()).complete(any(), any());
    }

    @Test
    void createShouldMapIllegalArgumentTo400() {
        when(completionService.isAvailable()).thenReturn(true);
        when(completionService.complete(any(), isNull()))
                .thenThrow(new IllegalArgumentException("echo cannot be used together with suffix"));

        Object response = controller.create(DeepseekCompletionRequest.of("m", "p"), null);

        assertEquals(400, body(response).getCode());
        assertEquals("echo cannot be used together with suffix", body(response).getMessage());
    }

    @Test
    void createShouldPassThroughUpstreamStatus() {
        when(completionService.isAvailable()).thenReturn(true);
        when(completionService.complete(any(), isNull()))
                .thenThrow(new DeepseekApiException(404, "Model not found", "invalid_request_error", null));

        Object response = controller.create(DeepseekCompletionRequest.of("m", "p"), null);

        assertEquals(404, body(response).getCode());
        assertEquals("Model not found", body(response).getMessage());
    }

    @Test
    void createShouldMapUnexpectedExceptionTo500() {
        when(completionService.isAvailable()).thenReturn(true);
        when(completionService.complete(any(), isNull())).thenThrow(new RuntimeException("boom"));

        Object response = controller.create(DeepseekCompletionRequest.of("m", "p"), null);

        assertEquals(500, body(response).getCode());
    }
}
