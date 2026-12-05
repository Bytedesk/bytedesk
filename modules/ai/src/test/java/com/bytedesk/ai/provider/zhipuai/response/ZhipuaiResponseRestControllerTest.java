package com.bytedesk.ai.provider.zhipuai.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

/**
 * {@link ZhipuaiResponseRestController} 单元测试：验证 debug 开关、API Key 开关、
 * stream=true 走 SSE 分支以及服务异常到 JsonResult 状态码的映射（不启动 Spring 上下文）。
 */
class ZhipuaiResponseRestControllerTest {

    private ZhipuaiResponseService responseService;

    private BytedeskProperties bytedeskProperties;

    private ZhipuaiResponseRestController controller;

    @BeforeEach
    void setUp() {
        responseService = mock(ZhipuaiResponseService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new ZhipuaiResponseRestController(responseService, bytedeskProperties);
    }

    // ---------- gating ----------

    @Test
    void createShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);
        when(responseService.isAvailable()).thenReturn(true);

        Object result = controller.create(textRequest(false));

        assertEquals(500, codeOf(result));
        assertEquals("Zhipuai response service is not available", messageOf(result));
        verify(responseService, never()).create(any(ZhipuaiResponseCreateRequest.class));
        verify(responseService, never()).createStreamToEmitter(any(), anyLong());
    }

    @Test
    void createShouldBeRejectedWhenApiKeyMissing() {
        when(responseService.isAvailable()).thenReturn(false);

        Object result = controller.create(textRequest(false));

        assertEquals(500, codeOf(result));
        assertEquals("Zhipuai api key is not configured", messageOf(result));
        verify(responseService, never()).create(any(ZhipuaiResponseCreateRequest.class));
    }

    @Test
    void retrieveListAndDeleteShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);
        when(responseService.isAvailable()).thenReturn(true);

        assertEquals(500, controller.retrieve("resp_1").getBody().getCode());
        assertEquals(500, controller.listInputItems("resp_1", null, null, null).getBody().getCode());
        assertEquals(500, controller.delete("resp_1").getBody().getCode());
        verify(responseService, never()).retrieve(any());
        verify(responseService, never()).listInputItems(any(), any(), any(), any());
        verify(responseService, never()).delete(any());
    }

    // ---------- create: json vs sse ----------

    @Test
    void createShouldReturnJsonResultWhenStreamIsFalse() {
        when(responseService.isAvailable()).thenReturn(true);
        ZhipuaiResponse response = new ZhipuaiResponse();
        response.setId("resp_1");
        response.setStatus(ZhipuaiResponse.STATUS_COMPLETED);
        when(responseService.create(any(ZhipuaiResponseCreateRequest.class))).thenReturn(response);

        Object result = controller.create(textRequest(false));

        ResponseEntity<?> entity = assertInstanceOf(ResponseEntity.class, result);
        JsonResult<?> json = (JsonResult<?>) entity.getBody();
        assertEquals(200, json.getCode());
        assertSame(response, json.getData());
        verify(responseService, never()).createStreamToEmitter(any(), anyLong());
    }

    @Test
    void createShouldReturnSseEmitterWhenStreamIsTrue() {
        when(responseService.isAvailable()).thenReturn(true);
        SseEmitter emitter = new SseEmitter(0L);
        when(responseService.createStreamToEmitter(any(ZhipuaiResponseCreateRequest.class), eq(0L))).thenReturn(emitter);

        Object result = controller.create(textRequest(true));

        assertSame(emitter, result);
        verify(responseService, never()).create(any(ZhipuaiResponseCreateRequest.class));
    }

    @Test
    void createShouldMapIllegalArgumentExceptionTo400() {
        when(responseService.isAvailable()).thenReturn(true);
        when(responseService.create(any(ZhipuaiResponseCreateRequest.class)))
                .thenThrow(new IllegalArgumentException("temperature must be between 0.0 and 1.0"));

        Object result = controller.create(textRequest(false));

        assertEquals(400, codeOf(result));
        assertEquals("temperature must be between 0.0 and 1.0", messageOf(result));
    }

    @Test
    void createShouldMapOtherExceptionsTo500() {
        when(responseService.isAvailable()).thenReturn(true);
        when(responseService.create(any(ZhipuaiResponseCreateRequest.class)))
                .thenThrow(new IllegalStateException("Zhipuai api key is not configured"));

        Object result = controller.create(textRequest(false));

        assertEquals(500, codeOf(result));
    }

    // ---------- retrieve / list / delete ----------

    @Test
    void retrieveShouldDelegateAndWrapInJsonResult() {
        when(responseService.isAvailable()).thenReturn(true);
        ZhipuaiResponse response = new ZhipuaiResponse();
        response.setId("resp_1");
        when(responseService.retrieve("resp_1")).thenReturn(response);

        ResponseEntity<JsonResult<ZhipuaiResponse>> entity = controller.retrieve("resp_1");

        assertEquals(200, entity.getBody().getCode());
        assertSame(response, entity.getBody().getData());
    }

    @Test
    void listInputItemsShouldPassPaginationParamsThrough() {
        when(responseService.isAvailable()).thenReturn(true);
        ZhipuaiResponseInputItemList page = new ZhipuaiResponseInputItemList();
        when(responseService.listInputItems("resp_1", "asc", 50, "item_9")).thenReturn(page);

        ResponseEntity<JsonResult<ZhipuaiResponseInputItemList>> entity =
                controller.listInputItems("resp_1", "asc", 50, "item_9");

        assertEquals(200, entity.getBody().getCode());
        assertSame(page, entity.getBody().getData());
    }

    @Test
    void listInputItemsShouldMapIllegalArgumentExceptionTo400() {
        when(responseService.isAvailable()).thenReturn(true);
        when(responseService.listInputItems(any(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("limit must be between 1 and 100"));

        ResponseEntity<JsonResult<ZhipuaiResponseInputItemList>> entity =
                controller.listInputItems("resp_1", "asc", 101, null);

        assertEquals(400, entity.getBody().getCode());
    }

    @Test
    void deleteShouldDelegateAndWrapInJsonResult() {
        when(responseService.isAvailable()).thenReturn(true);
        ZhipuaiResponseDeleted deleted = new ZhipuaiResponseDeleted();
        deleted.setId("resp_1");
        deleted.setDeleted(true);
        when(responseService.delete("resp_1")).thenReturn(deleted);

        ResponseEntity<JsonResult<ZhipuaiResponseDeleted>> entity = controller.delete("resp_1");

        assertEquals(200, entity.getBody().getCode());
        assertTrue(entity.getBody().getData().isDeleted());
    }

    @Test
    void deleteShouldMapOtherExceptionsTo500() {
        when(responseService.isAvailable()).thenReturn(true);
        when(responseService.delete("resp_1")).thenThrow(new RuntimeException("upstream down"));

        ResponseEntity<JsonResult<ZhipuaiResponseDeleted>> entity = controller.delete("resp_1");

        assertEquals(500, entity.getBody().getCode());
        assertEquals("upstream down", entity.getBody().getMessage());
    }

    // ---------- helpers ----------

    private static ZhipuaiResponseCreateRequest textRequest(boolean stream) {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputText("hello");
        request.setStream(stream);
        return request;
    }

    @SuppressWarnings("unchecked")
    private static int codeOf(Object result) {
        return ((JsonResult<Object>) assertInstanceOf(ResponseEntity.class, result).getBody()).getCode();
    }

    @SuppressWarnings("unchecked")
    private static String messageOf(Object result) {
        return ((JsonResult<Object>) assertInstanceOf(ResponseEntity.class, result).getBody()).getMessage();
    }
}
