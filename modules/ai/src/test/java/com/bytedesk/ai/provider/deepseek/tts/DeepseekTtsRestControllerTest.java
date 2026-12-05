package com.bytedesk.ai.provider.deepseek.tts;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;

/**
 * {@link DeepseekTtsRestController} 单元测试：验证 debug / API Key 开关、
 * 音频响应头（Content-Type / Content-Disposition / X-Audio-Sample-Rate）、
 * 流式体逐字节透传以及异常到 JsonResult 的映射。
 */
class DeepseekTtsRestControllerTest {

    private static final byte[] WAV_BYTES = "RIFF-WAVE".getBytes(StandardCharsets.ISO_8859_1);

    private DeepseekTtsService ttsService;

    private BytedeskProperties bytedeskProperties;

    private DeepseekTtsRestController controller;

    @BeforeEach
    void setUp() {
        ttsService = mock(DeepseekTtsService.class);
        bytedeskProperties = new BytedeskProperties();
        bytedeskProperties.setDebug(true);
        controller = new DeepseekTtsRestController(ttsService, bytedeskProperties);
    }

    private static DeepseekTtsService.AudioStream audio(byte[] bytes, String contentType, int sampleRate) {
        return new DeepseekTtsService.AudioStream(new java.io.ByteArrayInputStream(bytes),
                contentType == null ? null : MediaType.parseMediaType(contentType), sampleRate, null);
    }

    // ---------- gating ----------

    @Test
    void synthesizeShouldBeRejectedWhenDebugDisabled() {
        bytedeskProperties.setDebug(false);
        when(ttsService.isAvailable()).thenReturn(true);

        ResponseEntity<?> response = controller.synthesize(new DeepseekTtsRequest(), null);

        assertEquals(500, ((JsonResult<?>) response.getBody()).getCode());
        assertEquals("Deepseek TTS service is not available", ((JsonResult<?>) response.getBody()).getMessage());
        verify(ttsService, never()).synthesize(any(DeepseekTtsRequest.class), any());
    }

    @Test
    void synthesizeShouldBeRejectedWhenApiKeyMissing() {
        when(ttsService.isAvailable()).thenReturn(false);

        ResponseEntity<?> response = controller.synthesize(new DeepseekTtsRequest(), null);

        assertEquals("Deepseek api key is not configured", ((JsonResult<?>) response.getBody()).getMessage());
    }

    // ---------- audio response ----------

    @Test
    void synthesizeShouldStreamWavWithHeaders() throws Exception {
        when(ttsService.isAvailable()).thenReturn(true);
        when(ttsService.synthesize(any(DeepseekTtsRequest.class), isNull()))
                .thenReturn(audio(WAV_BYTES, "audio/wav", 0));

        ResponseEntity<?> response = controller.synthesize(new DeepseekTtsRequest(), null);

        assertEquals(MediaType.parseMediaType("audio/wav"), response.getHeaders().getContentType());
        assertEquals("attachment", response.getHeaders().getContentDisposition().getType());
        assertEquals("speech.wav", response.getHeaders().getContentDisposition().getFilename());
        assertEquals("0", response.getHeaders().getFirst("X-Audio-Sample-Rate"));
        assertNull(response.getHeaders().getFirst(HttpHeaders.CONTENT_LENGTH));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ((StreamingResponseBody) response.getBody()).writeTo(out);
        assertArrayEquals(WAV_BYTES, out.toByteArray());
    }

    @Test
    void synthesizeShouldUsePcmExtensionAndSampleRateHeader() throws Exception {
        when(ttsService.isAvailable()).thenReturn(true);
        when(ttsService.synthesize(any(DeepseekTtsRequest.class), isNull()))
                .thenReturn(audio(new byte[] { 1, 2 }, "audio/pcm", 24_000));

        ResponseEntity<?> response = controller.synthesize(new DeepseekTtsRequest(), null);

        assertEquals("speech.pcm", response.getHeaders().getContentDisposition().getFilename());
        assertEquals("24000", response.getHeaders().getFirst("X-Audio-Sample-Rate"));
    }

    @Test
    void streamingBodyShouldCloseUpstreamAfterCopy() throws Exception {
        when(ttsService.isAvailable()).thenReturn(true);
        boolean[] closed = { false };
        InputStream body = new java.io.ByteArrayInputStream(new byte[] { 9 }) {
            @Override
            public void close() throws IOException {
                closed[0] = true;
                super.close();
            }
        };
        when(ttsService.synthesize(any(DeepseekTtsRequest.class), isNull()))
                .thenReturn(new DeepseekTtsService.AudioStream(body, MediaType.parseMediaType("audio/wav"), 0, null));

        ResponseEntity<?> response = controller.synthesize(new DeepseekTtsRequest(), null);
        ((StreamingResponseBody) response.getBody()).writeTo(new ByteArrayOutputStream());

        org.junit.jupiter.api.Assertions.assertTrue(closed[0], "upstream stream must be closed after copy");
    }

    // ---------- error mapping ----------

    @Test
    void synthesizeShouldMapIllegalArgumentTo400() {
        when(ttsService.isAvailable()).thenReturn(true);
        when(ttsService.synthesize(any(DeepseekTtsRequest.class), isNull()))
                .thenThrow(new IllegalArgumentException("voice_id must be stella or tide"));

        ResponseEntity<?> response = controller.synthesize(new DeepseekTtsRequest(), null);

        assertEquals(400, ((JsonResult<?>) response.getBody()).getCode());
        assertNull(response.getHeaders().getContentType());
    }

    @Test
    void synthesizeShouldPassThroughUpstreamStatus() {
        when(ttsService.isAvailable()).thenReturn(true);
        when(ttsService.synthesize(any(DeepseekTtsRequest.class), isNull()))
                .thenThrow(new DeepseekApiException(429, "Rate limit reached"));

        ResponseEntity<?> response = controller.synthesize(new DeepseekTtsRequest(), null);

        assertEquals(429, ((JsonResult<?>) response.getBody()).getCode());
        assertEquals("Rate limit reached", ((JsonResult<?>) response.getBody()).getMessage());
    }
}
