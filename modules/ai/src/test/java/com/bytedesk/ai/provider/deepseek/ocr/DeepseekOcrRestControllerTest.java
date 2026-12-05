package com.bytedesk.ai.provider.deepseek.ocr;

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
 * {@link DeepseekOcrRestController} 单元测试：验证 debug / API Key 开关与异常到 JsonResult 状态码的映射。
 */
class DeepseekOcrRestControllerTest {

    private DeepseekOcrService ocrService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekOcrRestController controller;

    @BeforeEach
    void setUp() {
        ocrService = mock(DeepseekOcrService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekOcrRestController(ocrService, bytedeskProperties);
    }

    private static MockMultipartFile pdf() {
        return new MockMultipartFile("file", "document.pdf", "application/pdf", new byte[] { 1, 2, 3 });
    }

    @Test
    void recognizeShouldBeRejectedWhenDebugDisabled() throws Exception {
        bytedeskProperties.setDebug(false);
        when(ocrService.isAvailable()).thenReturn(true);

        ResponseEntity<JsonResult<DeepseekOcrResponse>> response = controller.recognize(pdf(), "text_recognition", null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("Deepseek OCR service is not available", response.getBody().getMessage());
        verify(ocrService, never()).recognize(any(), anyString(), anyString(), any());
    }

    @Test
    void recognizeShouldBeRejectedWhenApiKeyMissing() throws Exception {
        when(ocrService.isAvailable()).thenReturn(false);

        ResponseEntity<JsonResult<DeepseekOcrResponse>> response = controller.recognize(pdf(), "text_recognition", null);

        assertEquals("Deepseek api key is not configured", response.getBody().getMessage());
    }

    @Test
    void recognizeShouldBypassGateWithProviderUid() throws Exception {
        when(ocrService.isAvailable()).thenReturn(false);
        DeepseekOcrResponse data = new DeepseekOcrResponse();
        data.setId("ocr-1");
        when(ocrService.recognize(any(), anyString(), anyString(), org.mockito.ArgumentMatchers.eq("p1"))).thenReturn(data);

        ResponseEntity<JsonResult<DeepseekOcrResponse>> response = controller.recognize(pdf(), "text_recognition", "p1");

        assertEquals(200, response.getBody().getCode());
        assertEquals("ocr-1", response.getBody().getData().getId());
    }

    @Test
    void recognizeShouldMapIllegalArgumentTo400() throws Exception {
        when(ocrService.isAvailable()).thenReturn(true);
        when(ocrService.recognize(any(), anyString(), anyString(), isNull()))
                .thenThrow(new IllegalArgumentException("purpose must be one of [...]"));

        ResponseEntity<JsonResult<DeepseekOcrResponse>> response = controller.recognize(pdf(), "bad", null);

        assertEquals(400, response.getBody().getCode());
        assertNull(response.getBody().getData());
    }

    @Test
    void recognizeShouldPassThroughUpstreamStatus() throws Exception {
        when(ocrService.isAvailable()).thenReturn(true);
        when(ocrService.recognize(any(), anyString(), anyString(), isNull()))
                .thenThrow(new DeepseekApiException(413, "File is too large"));

        ResponseEntity<JsonResult<DeepseekOcrResponse>> response = controller.recognize(pdf(), "text_recognition", null);

        assertEquals(413, response.getBody().getCode());
        assertEquals("File is too large", response.getBody().getMessage());
    }

    @Test
    void recognizeShouldMapUnexpectedExceptionTo500() throws Exception {
        when(ocrService.isAvailable()).thenReturn(true);
        when(ocrService.recognize(any(), anyString(), anyString(), isNull())).thenThrow(new RuntimeException("boom"));

        ResponseEntity<JsonResult<DeepseekOcrResponse>> response = controller.recognize(pdf(), "text_recognition", null);

        assertEquals(500, response.getBody().getCode());
    }
}
