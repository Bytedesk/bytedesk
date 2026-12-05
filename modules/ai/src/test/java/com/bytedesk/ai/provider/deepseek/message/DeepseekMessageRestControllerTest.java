package com.bytedesk.ai.provider.deepseek.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@link DeepseekMessageRestController} 单元测试：验证 debug / API Key 开关、
 * {@code stream} 分流、anthropic-* 请求头透传以及异常到 JsonResult 状态码的映射。
 */
class DeepseekMessageRestControllerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private DeepseekMessageService messageService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekMessageRestController controller;

    @BeforeEach
    void setUp() {
        messageService = mock(DeepseekMessageService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekMessageRestController(messageService, bytedeskProperties);
    }

    private static ObjectNode json(String raw) throws Exception {
        return (ObjectNode) MAPPER.readTree(raw);
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonResult<T> body(Object response) {
        return ((ResponseEntity<JsonResult<T>>) response).getBody();
    }

    @Test
    void createShouldBeRejectedWhenDebugDisabled() throws Exception {
        bytedeskProperties.setDebug(false);
        when(messageService.isAvailable()).thenReturn(true);

        Object response = controller.create(json("{\"model\":\"m\",\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]}"),
                null, null, null);

        assertEquals(500, body(response).getCode());
        assertEquals("Deepseek message service is not available", body(response).getMessage());
        verify(messageService, never()).create(any(), any(), any(), any());
    }

    @Test
    void createShouldBeRejectedWhenApiKeyMissing() throws Exception {
        when(messageService.isAvailable()).thenReturn(false);

        Object response = controller.create(json("{\"model\":\"m\"}"), null, null, null);

        assertEquals("Deepseek api key is not configured", body(response).getMessage());
    }

    @Test
    void createShouldReturnJsonResultWhenStreamAbsent() throws Exception {
        when(messageService.isAvailable()).thenReturn(true);
        ObjectNode node = MAPPER.createObjectNode();
        node.put("id", "msg_1");
        when(messageService.create(any(), eq("2023-06-01"), isNull(), isNull())).thenReturn(node);

        Object response = controller.create(json("{\"model\":\"m\",\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]}"),
                "2023-06-01", null, null);

        assertInstanceOf(ResponseEntity.class, response);
        assertEquals("msg_1", ((ObjectNode) body(response).getData()).get("id").asText());
        verify(messageService, never()).createStreamToEmitter(any(), any(), any(), any(), anyLong());
    }

    @Test
    void createShouldReturnSseEmitterAndForwardHeadersWhenStreamTrue() throws Exception {
        when(messageService.isAvailable()).thenReturn(true);
        when(messageService.createStreamToEmitter(any(), eq("2023-06-01"), eq("files-api-2025-04-14"), isNull(), anyLong()))
                .thenReturn(new SseEmitter(0L));

        Object response = controller.create(
                json("{\"model\":\"m\",\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}],\"stream\":true}"),
                "2023-06-01", "files-api-2025-04-14", null);

        assertInstanceOf(SseEmitter.class, response);
        verify(messageService, never()).create(any(), any(), any(), any());
    }

    @Test
    void createShouldMapIllegalArgumentTo400() throws Exception {
        when(messageService.isAvailable()).thenReturn(true);
        when(messageService.create(any(), isNull(), isNull(), isNull()))
                .thenThrow(new IllegalArgumentException("messages must be a non-empty array"));

        Object response = controller.create(json("{\"model\":\"m\"}"), null, null, null);

        assertEquals(400, body(response).getCode());
        assertEquals("messages must be a non-empty array", body(response).getMessage());
    }

    @Test
    void createShouldPassThroughUpstreamStatus() throws Exception {
        when(messageService.isAvailable()).thenReturn(true);
        when(messageService.create(any(), isNull(), isNull(), isNull()))
                .thenThrow(new DeepseekApiException(429, "rate_limit_error", "rate_limit_error", null));

        Object response = controller.create(json("{\"model\":\"m\"}"), null, null, null);

        assertEquals(429, body(response).getCode());
    }

    @Test
    void createShouldMapUnexpectedExceptionTo500() throws Exception {
        when(messageService.isAvailable()).thenReturn(true);
        when(messageService.create(any(), isNull(), isNull(), isNull())).thenThrow(new RuntimeException("boom"));

        Object response = controller.create(json("{\"model\":\"m\"}"), null, null, null);

        assertEquals(500, body(response).getCode());
    }
}
