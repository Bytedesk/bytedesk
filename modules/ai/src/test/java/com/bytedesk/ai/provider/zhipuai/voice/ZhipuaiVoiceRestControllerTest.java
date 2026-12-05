package com.bytedesk.ai.provider.zhipuai.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

/**
 * {@link ZhipuaiVoiceRestController} 单元测试：验证 debug 开关、API Key 开关以及
 * 服务异常到 JsonResult 状态码的映射（不启动 Spring 上下文）。
 */
class ZhipuaiVoiceRestControllerTest {

    private ZhipuaiVoiceService voiceService;

    private BytedeskProperties bytedeskProperties;

    private ZhipuaiVoiceRestController controller;

    @BeforeEach
    void setUp() {
        voiceService = mock(ZhipuaiVoiceService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new ZhipuaiVoiceRestController(voiceService, bytedeskProperties);
    }

    // ---------- gating ----------

    @Test
    void cloneShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);
        when(voiceService.isAvailable()).thenReturn(true);

        ResponseEntity<JsonResult<ZhipuaiVoiceCloneResponse>> response = controller.cloneVoice(cloneRequest());

        assertEquals(500, response.getBody().getCode());
        assertEquals("Zhipuai voice service is not available", response.getBody().getMessage());
        verify(voiceService, never()).cloneVoice(any(ZhipuaiVoiceCloneRequest.class));
    }

    @Test
    void cloneShouldBeRejectedWhenApiKeyMissing() {
        when(voiceService.isAvailable()).thenReturn(false);

        ResponseEntity<JsonResult<ZhipuaiVoiceCloneResponse>> response = controller.cloneVoice(cloneRequest());

        assertEquals(500, response.getBody().getCode());
        assertEquals("Zhipuai api key is not configured", response.getBody().getMessage());
        verify(voiceService, never()).cloneVoice(any(ZhipuaiVoiceCloneRequest.class));
    }

    @Test
    void listShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);

        ResponseEntity<JsonResult<ZhipuaiVoiceListResponse>> response = controller.listVoices(null, null);

        assertEquals(500, response.getBody().getCode());
        verify(voiceService, never()).listVoices(any(), any());
    }

    @Test
    void deleteShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);

        ResponseEntity<JsonResult<ZhipuaiVoiceDeleteResponse>> response = controller.deleteVoice(new ZhipuaiVoiceDeleteRequest());

        assertEquals(500, response.getBody().getCode());
        verify(voiceService, never()).deleteVoice(any(ZhipuaiVoiceDeleteRequest.class));
    }

    // ---------- success ----------

    @Test
    void cloneShouldReturnServiceResult() {
        when(voiceService.isAvailable()).thenReturn(true);
        ZhipuaiVoiceCloneResponse cloned = new ZhipuaiVoiceCloneResponse();
        cloned.setVoice("voice_clone_001");
        when(voiceService.cloneVoice(any(ZhipuaiVoiceCloneRequest.class))).thenReturn(cloned);

        ResponseEntity<JsonResult<ZhipuaiVoiceCloneResponse>> response = controller.cloneVoice(cloneRequest());

        assertEquals(200, response.getBody().getCode());
        assertSame(cloned, response.getBody().getData());
    }

    @Test
    void listShouldForwardFiltersToService() {
        when(voiceService.isAvailable()).thenReturn(true);
        ZhipuaiVoiceListResponse list = new ZhipuaiVoiceListResponse();
        when(voiceService.listVoices("my_custom_voice", "PRIVATE")).thenReturn(list);

        ResponseEntity<JsonResult<ZhipuaiVoiceListResponse>> response = controller.listVoices("my_custom_voice", "PRIVATE");

        assertEquals(200, response.getBody().getCode());
        assertSame(list, response.getBody().getData());
        verify(voiceService).listVoices(eq("my_custom_voice"), eq("PRIVATE"));
    }

    @Test
    void deleteShouldReturnServiceResult() {
        when(voiceService.isAvailable()).thenReturn(true);
        ZhipuaiVoiceDeleteResponse deleted = new ZhipuaiVoiceDeleteResponse();
        deleted.setVoice("voice_clone_001");
        when(voiceService.deleteVoice(any(ZhipuaiVoiceDeleteRequest.class))).thenReturn(deleted);

        ResponseEntity<JsonResult<ZhipuaiVoiceDeleteResponse>> response = controller.deleteVoice(new ZhipuaiVoiceDeleteRequest());

        assertEquals(200, response.getBody().getCode());
        assertSame(deleted, response.getBody().getData());
    }

    // ---------- error mapping ----------

    @Test
    void cloneShouldMapIllegalArgumentTo400() {
        when(voiceService.isAvailable()).thenReturn(true);
        when(voiceService.cloneVoice(any(ZhipuaiVoiceCloneRequest.class)))
                .thenThrow(new IllegalArgumentException("voice_name must not be blank"));

        ResponseEntity<JsonResult<ZhipuaiVoiceCloneResponse>> response = controller.cloneVoice(cloneRequest());

        assertEquals(400, response.getBody().getCode());
        assertEquals("voice_name must not be blank", response.getBody().getMessage());
        assertNull(response.getBody().getData());
    }

    @Test
    void listShouldMapIllegalArgumentTo400() {
        when(voiceService.isAvailable()).thenReturn(true);
        when(voiceService.listVoices(any(), any()))
                .thenThrow(new IllegalArgumentException("voiceType must be one of [OFFICIAL, PRIVATE]"));

        ResponseEntity<JsonResult<ZhipuaiVoiceListResponse>> response = controller.listVoices(null, "CUSTOM");

        assertEquals(400, response.getBody().getCode());
    }

    @Test
    void deleteShouldMapIllegalArgumentTo400() {
        when(voiceService.isAvailable()).thenReturn(true);
        when(voiceService.deleteVoice(any(ZhipuaiVoiceDeleteRequest.class)))
                .thenThrow(new IllegalArgumentException("voice must not be blank"));

        ResponseEntity<JsonResult<ZhipuaiVoiceDeleteResponse>> response = controller.deleteVoice(new ZhipuaiVoiceDeleteRequest());

        assertEquals(400, response.getBody().getCode());
    }

    @Test
    void cloneShouldMapUpstreamFailureTo500() {
        when(voiceService.isAvailable()).thenReturn(true);
        when(voiceService.cloneVoice(any(ZhipuaiVoiceCloneRequest.class)))
                .thenThrow(new IllegalStateException("upstream failed"));

        ResponseEntity<JsonResult<ZhipuaiVoiceCloneResponse>> response = controller.cloneVoice(cloneRequest());

        assertEquals(500, response.getBody().getCode());
        assertEquals("upstream failed", response.getBody().getMessage());
    }

    private static ZhipuaiVoiceCloneRequest cloneRequest() {
        ZhipuaiVoiceCloneRequest request = new ZhipuaiVoiceCloneRequest();
        request.setVoiceName("my_custom_voice_001");
        request.setInput("欢迎使用");
        request.setFileId("file_abc123");
        return request;
    }
}
