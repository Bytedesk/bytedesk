package com.bytedesk.ai.provider.deepseek.response;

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
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@link DeepseekResponseRestController} 单元测试：验证 debug / API Key 开关、
 * {@code stream} 分流（JsonResult vs SseEmitter）以及异常到 JsonResult 状态码的映射。
 */
class DeepseekResponseRestControllerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private DeepseekResponseService responseService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekResponseRestController controller;

    @BeforeEach
    void setUp() {
        responseService = mock(DeepseekResponseService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekResponseRestController(responseService, bytedeskProperties);
    }

    private static ObjectNode json(String raw) throws Exception {
        return (ObjectNode) MAPPER.readTree(raw);
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonResult<T> body(Object response) {
        return ((ResponseEntity<JsonResult<T>>) response).getBody();
    }

    // ---------- gating ----------

    @Test
    void createShouldBeRejectedWhenDebugDisabled() throws Exception {
        bytedeskProperties.setDebug(false);
        when(responseService.isAvailable()).thenReturn(true);

        Object response = controller.create(json("{\"model\":\"m\"}"), null);

        assertEquals(500, body(response).getCode());
        assertEquals("Deepseek response service is not available", body(response).getMessage());
        verify(responseService, never()).create(any(), any());
    }

    @Test
    void createShouldBeRejectedWhenApiKeyMissing() throws Exception {
        when(responseService.isAvailable()).thenReturn(false);

        Object response = controller.create(json("{\"model\":\"m\"}"), null);

        assertEquals("Deepseek api key is not configured", body(response).getMessage());
    }

    @Test
    void createShouldBypassGateWithProviderUid() throws Exception {
        when(responseService.isAvailable()).thenReturn(false);
        when(responseService.create(any(), org.mockito.ArgumentMatchers.eq("p1"))).thenReturn(MAPPER.createObjectNode());

        Object response = controller.create(json("{\"model\":\"m\"}"), "p1");

        assertEquals(200, body(response).getCode());
    }

    // ---------- routing ----------

    @Test
    void createShouldReturnJsonResultWhenStreamFalseOrAbsent() throws Exception {
        when(responseService.isAvailable()).thenReturn(true);
        ObjectNode node = MAPPER.createObjectNode();
        node.put("id", "resp-1");
        when(responseService.create(any(), isNull())).thenReturn(node);

        Object response = controller.create(json("{\"model\":\"deepseek-flash\",\"input\":\"hi\"}"), null);

        assertInstanceOf(ResponseEntity.class, response);
        assertEquals("resp-1", ((ObjectNode) body(response).getData()).get("id").asText());
        verify(responseService, never()).createStreamToEmitter(any(), any(), anyLong());
    }

    @Test
    void createShouldReturnSseEmitterWhenStreamTrue() throws Exception {
        when(responseService.isAvailable()).thenReturn(true);
        when(responseService.createStreamToEmitter(any(), isNull(), anyLong())).thenReturn(new SseEmitter(0L));

        Object response = controller.create(json("{\"model\":\"deepseek-flash\",\"input\":\"hi\",\"stream\":true}"), null);

        assertInstanceOf(SseEmitter.class, response);
        verify(responseService, never()).create(any(), any());
    }

    // ---------- error mapping ----------

    @Test
    void createShouldMapIllegalArgumentTo400() throws Exception {
        when(responseService.isAvailable()).thenReturn(true);
        when(responseService.create(any(), isNull()))
                .thenThrow(new IllegalArgumentException("model must not be blank"));

        Object response = controller.create(json("{\"input\":\"hi\"}"), null);

        assertEquals(400, body(response).getCode());
        assertEquals("model must not be blank", body(response).getMessage());
    }

    @Test
    void createShouldPassThroughUpstreamStatus() throws Exception {
        when(responseService.isAvailable()).thenReturn(true);
        when(responseService.create(any(), isNull()))
                .thenThrow(new DeepseekApiException(400, "input exceeds context window", "invalid_request_error", null));

        Object response = controller.create(json("{\"model\":\"m\"}"), null);

        assertEquals(400, body(response).getCode());
        assertEquals("input exceeds context window", body(response).getMessage());
    }

    @Test
    void createShouldMapUnexpectedExceptionTo500() throws Exception {
        when(responseService.isAvailable()).thenReturn(true);
        when(responseService.create(any(), isNull())).thenThrow(new RuntimeException("boom"));

        Object response = controller.create(json("{\"model\":\"m\"}"), null);

        assertEquals(500, body(response).getCode());
    }
}
