package com.bytedesk.ai.provider.aliyun.openai.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

/**
 * {@link AliyunOpenaiResponseRestController} 单元测试：验证 debug 开关、API Key 开关、
 * stream=true 走 SSE 分支以及服务异常到 JsonResult 状态码的映射（不启动 Spring 上下文）。
 */
class AliyunOpenaiResponseRestControllerTest {

    private AliyunOpenaiResponseService responseService;

    private BytedeskProperties bytedeskProperties;

    private AliyunOpenaiResponseRestController controller;

    @BeforeEach
    void setUp() {
        responseService = mock(AliyunOpenaiResponseService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new AliyunOpenaiResponseRestController(responseService, bytedeskProperties);
        when(responseService.isAvailable(isNull())).thenReturn(true);
        when(responseService.isAvailable(eq("provider_1"))).thenReturn(true);
    }

    // ---------- gating ----------

    @Test
    void createShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);

        Object result = controller.create(textRequest(false));

        assertEquals(500, codeOf(result));
        assertEquals("Aliyun openai response service is not available", messageOf(result));
        verify(responseService, never()).create(any(AliyunOpenaiResponseCreateRequest.class));
        verify(responseService, never()).createStreamToEmitter(any(), anyLong());
    }

    @Test
    void createShouldBeRejectedWhenApiKeyMissing() {
        when(responseService.isAvailable(isNull())).thenReturn(false);

        Object result = controller.create(textRequest(false));

        assertEquals(500, codeOf(result));
        assertEquals("aliyun_openai apiKey is not configured", messageOf(result));
        verify(responseService, never()).create(any(AliyunOpenaiResponseCreateRequest.class));
    }

    @Test
    void createShouldReportProviderUidWhenProviderKeyMissing() {
        when(responseService.isAvailable(eq("provider_1"))).thenReturn(false);
        AliyunOpenaiResponseCreateRequest request = textRequest(false);
        request.setProviderUid("provider_1");

        Object result = controller.create(request);

        assertEquals(500, codeOf(result));
        assertEquals("aliyun_openai apiKey is not configured for provider provider_1", messageOf(result));
    }

    @Test
    void retrieveListAndDeleteShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);

        assertEquals(500, controller.retrieve("resp_1", null).getBody().getCode());
        assertEquals(500, controller.listInputItems("resp_1", null, null, null, null).getBody().getCode());
        assertEquals(500, controller.delete("resp_1", null).getBody().getCode());
        assertEquals(500, controller.config(null).getBody().getCode());
        verify(responseService, never()).retrieve(any(), any());
        verify(responseService, never()).listInputItems(any(), any(), any(), any(), any());
        verify(responseService, never()).delete(any(), any());
        verify(responseService, never()).resolveEndpoint(any());
    }

    // ---------- create: json vs sse ----------

    @Test
    void createShouldReturnJsonResultWhenStreamIsFalse() {
        AliyunOpenaiResponse response = new AliyunOpenaiResponse();
        response.setId("resp_1");
        response.setStatus(AliyunOpenaiResponse.STATUS_COMPLETED);
        when(responseService.create(any(AliyunOpenaiResponseCreateRequest.class))).thenReturn(response);

        Object result = controller.create(textRequest(false));

        ResponseEntity<?> entity = assertInstanceOf(ResponseEntity.class, result);
        JsonResult<?> json = (JsonResult<?>) entity.getBody();
        assertEquals(200, json.getCode());
        assertSame(response, json.getData());
        verify(responseService, never()).createStreamToEmitter(any(), anyLong());
    }

    @Test
    void createShouldReturnSseEmitterWhenStreamIsTrue() {
        SseEmitter emitter = new SseEmitter(0L);
        when(responseService.createStreamToEmitter(any(AliyunOpenaiResponseCreateRequest.class), eq(0L)))
                .thenReturn(emitter);

        Object result = controller.create(textRequest(true));

        assertSame(emitter, result);
        verify(responseService, never()).create(any(AliyunOpenaiResponseCreateRequest.class));
    }

    @Test
    void createShouldMapIllegalArgumentExceptionTo400() {
        when(responseService.create(any(AliyunOpenaiResponseCreateRequest.class)))
                .thenThrow(new IllegalArgumentException("temperature must be between 0.0 and 2.0 (exclusive)"));

        Object result = controller.create(textRequest(false));

        assertEquals(400, codeOf(result));
        assertEquals("temperature must be between 0.0 and 2.0 (exclusive)", messageOf(result));
    }

    @Test
    void createShouldMapOtherExceptionsTo500() {
        when(responseService.create(any(AliyunOpenaiResponseCreateRequest.class)))
                .thenThrow(new IllegalStateException("aliyun_openai apiKey is not configured"));

        Object result = controller.create(textRequest(false));

        assertEquals(500, codeOf(result));
    }

    // ---------- retrieve / list / delete ----------

    @Test
    void retrieveShouldDelegateWithProviderUidAndWrapInJsonResult() {
        AliyunOpenaiResponse response = new AliyunOpenaiResponse();
        response.setId("resp_1");
        when(responseService.retrieve("resp_1", "provider_1")).thenReturn(response);

        ResponseEntity<JsonResult<AliyunOpenaiResponse>> entity = controller.retrieve("resp_1", "provider_1");

        assertEquals(200, entity.getBody().getCode());
        assertSame(response, entity.getBody().getData());
    }

    @Test
    void retrieveShouldMapIllegalArgumentExceptionTo400() {
        when(responseService.retrieve(any(), any()))
                .thenThrow(new IllegalArgumentException("response_id must not be blank"));

        ResponseEntity<JsonResult<AliyunOpenaiResponse>> entity = controller.retrieve("resp_1", null);

        assertEquals(400, entity.getBody().getCode());
    }

    @Test
    void listInputItemsShouldPassPaginationParamsThrough() {
        AliyunOpenaiResponseInputItemList page = new AliyunOpenaiResponseInputItemList();
        when(responseService.listInputItems("resp_1", "provider_1", "asc", 50, "item_9")).thenReturn(page);

        ResponseEntity<JsonResult<AliyunOpenaiResponseInputItemList>> entity =
                controller.listInputItems("resp_1", "provider_1", "asc", 50, "item_9");

        assertEquals(200, entity.getBody().getCode());
        assertSame(page, entity.getBody().getData());
    }

    @Test
    void listInputItemsShouldMapIllegalArgumentExceptionTo400() {
        when(responseService.listInputItems(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("limit must be between 1 and 100"));

        ResponseEntity<JsonResult<AliyunOpenaiResponseInputItemList>> entity =
                controller.listInputItems("resp_1", null, "asc", 101, null);

        assertEquals(400, entity.getBody().getCode());
    }

    @Test
    void deleteShouldDelegateAndWrapInJsonResult() {
        AliyunOpenaiResponseDeleted deleted = new AliyunOpenaiResponseDeleted();
        deleted.setId("resp_1");
        deleted.setDeleted(true);
        when(responseService.delete("resp_1", "provider_1")).thenReturn(deleted);

        ResponseEntity<JsonResult<AliyunOpenaiResponseDeleted>> entity = controller.delete("resp_1", "provider_1");

        assertEquals(200, entity.getBody().getCode());
        assertTrue(entity.getBody().getData().isDeleted());
    }

    @Test
    void deleteShouldMapOtherExceptionsTo500() {
        when(responseService.delete(any(), any())).thenThrow(new RuntimeException("upstream down"));

        ResponseEntity<JsonResult<AliyunOpenaiResponseDeleted>> entity = controller.delete("resp_1", null);

        assertEquals(500, entity.getBody().getCode());
        assertEquals("upstream down", entity.getBody().getMessage());
    }

    // ---------- config ----------

    @Test
    void configShouldExposeEffectiveEndpointAndAvailability() {
        when(responseService.resolveEndpoint("provider_1"))
                .thenReturn("https://ws.cn-beijing.maas.aliyuncs.com/compatible-mode/v1");

        ResponseEntity<JsonResult<Map<String, Object>>> entity = controller.config("provider_1");

        assertEquals(200, entity.getBody().getCode());
        Map<String, Object> data = entity.getBody().getData();
        assertEquals("aliyun_openai", data.get("provider"));
        assertEquals("provider_1", data.get("providerUid"));
        assertEquals("https://ws.cn-beijing.maas.aliyuncs.com/compatible-mode/v1", data.get("endpoint"));
        assertEquals(true, data.get("available"));
    }

    // ---------- helpers ----------

    private static AliyunOpenaiResponseCreateRequest textRequest(boolean stream) {
        AliyunOpenaiResponseCreateRequest request = new AliyunOpenaiResponseCreateRequest();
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
