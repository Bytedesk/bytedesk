package com.bytedesk.ai.provider.deepseek.asr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

/**
 * {@link DeepseekAsrRestController} 单元测试：验证 debug / API Key 开关与异常到 JsonResult 状态码的映射。
 */
class DeepseekAsrRestControllerTest {

    private DeepseekAsrService asrService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekAsrRestController controller;

    @BeforeEach
    void setUp() {
        asrService = mock(DeepseekAsrService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekAsrRestController(asrService, bytedeskProperties);
    }

    private static MockMultipartFile wav() {
        return new MockMultipartFile("file", "speech.wav", "audio/wav", new byte[] { 1, 2, 3 });
    }

    @Test
    void recognizeShouldBeRejectedWhenDebugDisabled() throws Exception {
        bytedeskProperties.setDebug(false);
        when(asrService.isAvailable()).thenReturn(true);

        ResponseEntity<JsonResult<DeepseekAsrResponse>> response = controller.recognize(wav(), null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("Deepseek ASR service is not available", response.getBody().getMessage());
        verify(asrService, never()).recognize(any(), anyString(), any());
    }

    @Test
    void recognizeShouldBeRejectedWhenApiKeyMissing() throws Exception {
        when(asrService.isAvailable()).thenReturn(false);

        ResponseEntity<JsonResult<DeepseekAsrResponse>> response = controller.recognize(wav(), null);

        assertEquals("Deepseek api key is not configured", response.getBody().getMessage());
    }

    @Test
    void recognizeShouldBypassGateWithProviderUid() throws Exception {
        when(asrService.isAvailable()).thenReturn(false);
        DeepseekAsrResponse data = new DeepseekAsrResponse();
        data.setText("hi");
        when(asrService.recognize(any(), anyString(), org.mockito.ArgumentMatchers.eq("p1"))).thenReturn(data);

        ResponseEntity<JsonResult<DeepseekAsrResponse>> response = controller.recognize(wav(), "p1");

        assertEquals(200, response.getBody().getCode());
        assertEquals("hi", response.getBody().getData().getText());
    }

    @Test
    void recognizeShouldMapIllegalArgumentTo400() throws Exception {
        when(asrService.isAvailable()).thenReturn(true);
        when(asrService.recognize(any(), anyString(), isNull()))
                .thenThrow(new IllegalArgumentException("audio must not exceed 120 seconds"));

        ResponseEntity<JsonResult<DeepseekAsrResponse>> response = controller.recognize(wav(), null);

        assertEquals(400, response.getBody().getCode());
        assertNull(response.getBody().getData());
    }

    @Test
    void recognizeShouldPassThroughUpstreamStatus() throws Exception {
        when(asrService.isAvailable()).thenReturn(true);
        when(asrService.recognize(any(), anyString(), isNull()))
                .thenThrow(new DeepseekApiException(413, "File is too large"));

        ResponseEntity<JsonResult<DeepseekAsrResponse>> response = controller.recognize(wav(), null);

        assertEquals(413, response.getBody().getCode());
        assertEquals("File is too large", response.getBody().getMessage());
    }

    @Test
    void recognizeShouldMapUnexpectedExceptionTo500() throws Exception {
        when(asrService.isAvailable()).thenReturn(true);
        when(asrService.recognize(any(), anyString(), isNull())).thenThrow(new RuntimeException("boom"));

        ResponseEntity<JsonResult<DeepseekAsrResponse>> response = controller.recognize(wav(), null);

        assertEquals(500, response.getBody().getCode());
    }
}
