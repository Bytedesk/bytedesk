package com.bytedesk.ai.provider.deepseek.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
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
 * {@link DeepseekFileRestController} 单元测试：验证 debug 开关、API Key 开关、
 * 服务异常到 JsonResult 状态码的映射（不启动 Spring 上下文）。
 */
class DeepseekFileRestControllerTest {

    private DeepseekFileService fileService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekFileRestController controller;

    @BeforeEach
    void setUp() {
        fileService = mock(DeepseekFileService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekFileRestController(fileService, bytedeskProperties);
    }

    private static MockMultipartFile png() {
        return new MockMultipartFile("file", "image.png", "image/png", new byte[] { 1, 2, 3 });
    }

    // ---------- gating ----------

    @Test
    void uploadShouldBeRejectedWhenDebugDisabled() throws Exception {
        bytedeskProperties.setDebug(false);
        when(fileService.isAvailable()).thenReturn(true);

        ResponseEntity<JsonResult<DeepseekFileObject>> response = controller.upload(
                png(), "user_data", null, null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("Deepseek file service is not available", response.getBody().getMessage());
        verify(fileService, never()).upload(any(), any(), any(), any(), any());
    }

    @Test
    void listShouldBeRejectedWhenApiKeyMissing() {
        when(fileService.isAvailable()).thenReturn(false);

        ResponseEntity<JsonResult<DeepseekFileListResponse>> response = controller.list(null, null, null, null, null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("Deepseek api key is not configured", response.getBody().getMessage());
        verify(fileService, never()).list(any(), any(), any(), any(), any());
    }

    @Test
    void listShouldBypassApiKeyGateWhenProviderUidGiven() {
        when(fileService.isAvailable()).thenReturn(false);
        DeepseekFileListResponse listResponse = new DeepseekFileListResponse();
        listResponse.setObject("list");
        when(fileService.list(null, null, null, null, "p1")).thenReturn(listResponse);

        ResponseEntity<JsonResult<DeepseekFileListResponse>> response =
                controller.list(null, null, null, null, "p1");

        assertEquals(200, response.getBody().getCode());
        assertEquals("list", response.getBody().getData().getObject());
    }

    @Test
    void retrieveAndDeleteShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);

        assertEquals(500, controller.retrieve("f1", null).getBody().getCode());
        assertEquals(500, controller.delete("f1", null).getBody().getCode());
        verify(fileService, never()).retrieve(any(), any());
        verify(fileService, never()).delete(any(), any());
    }

    // ---------- error mapping ----------

    @Test
    void uploadShouldMapIllegalArgumentTo400() throws Exception {
        when(fileService.isAvailable()).thenReturn(true);
        when(fileService.upload(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("purpose must be one of [...]"));

        ResponseEntity<JsonResult<DeepseekFileObject>> response = controller.upload(
                png(), "bad-purpose", null, null);

        assertEquals(400, response.getBody().getCode());
        assertEquals("purpose must be one of [...]", response.getBody().getMessage());
        assertNull(response.getBody().getData());
    }

    @Test
    void uploadShouldPassThroughUpstreamStatusAndMessage() throws Exception {
        when(fileService.isAvailable()).thenReturn(true);
        when(fileService.upload(any(), any(), any(), any(), any()))
                .thenThrow(new DeepseekApiException(413, "File is too large", "invalid_request_error", null));

        ResponseEntity<JsonResult<DeepseekFileObject>> response = controller.upload(
                png(), "user_data", null, null);

        assertEquals(413, response.getBody().getCode());
        assertEquals("File is too large", response.getBody().getMessage());
    }

    @Test
    void uploadShouldMapUnexpectedExceptionTo500() throws Exception {
        when(fileService.isAvailable()).thenReturn(true);
        when(fileService.upload(any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("boom"));

        ResponseEntity<JsonResult<DeepseekFileObject>> response = controller.upload(
                png(), "user_data", null, null);

        assertEquals(500, response.getBody().getCode());
        assertEquals("boom", response.getBody().getMessage());
    }

    // ---------- success ----------

    @Test
    void uploadShouldReturnFileObjectOnSuccess() throws Exception {
        when(fileService.isAvailable()).thenReturn(true);
        DeepseekFileObject file = new DeepseekFileObject();
        file.setId("file-api-abc");
        when(fileService.upload(any(), eq("image.png"), eq("user_data"), isNull(), isNull())).thenReturn(file);

        ResponseEntity<JsonResult<DeepseekFileObject>> response = controller.upload(
                png(), "user_data", null, null);

        assertEquals(200, response.getBody().getCode());
        assertEquals("file-api-abc", response.getBody().getData().getId());
    }

    @Test
    void uploadShouldForwardExpiresSeconds() throws Exception {
        when(fileService.isAvailable()).thenReturn(true);
        when(fileService.upload(any(), any(), any(), anyLong(), any())).thenReturn(new DeepseekFileObject());

        controller.upload(png(), "user_data", 7200L, "p1");

        verify(fileService).upload(any(), any(), eq("user_data"), eq(7200L), eq("p1"));
    }

    @Test
    void listShouldReturnDataOnSuccess() {
        when(fileService.isAvailable()).thenReturn(true);
        DeepseekFileListResponse listResponse = new DeepseekFileListResponse();
        listResponse.setHasMore(true);
        when(fileService.list("after", 10, "desc", "user_data", null)).thenReturn(listResponse);

        ResponseEntity<JsonResult<DeepseekFileListResponse>> response =
                controller.list("after", 10, "desc", "user_data", null);

        assertEquals(200, response.getBody().getCode());
        assertEquals(Boolean.TRUE, response.getBody().getData().getHasMore());
    }

    @Test
    void deleteShouldReturnDeletedResponse() {
        when(fileService.isAvailable()).thenReturn(true);
        DeepseekFileDeletedResponse deleted = new DeepseekFileDeletedResponse();
        deleted.setDeleted(true);
        when(fileService.delete("f1", null)).thenReturn(deleted);

        ResponseEntity<JsonResult<DeepseekFileDeletedResponse>> response = controller.delete("f1", null);

        assertEquals(Boolean.TRUE, response.getBody().getData().getDeleted());
    }
}
