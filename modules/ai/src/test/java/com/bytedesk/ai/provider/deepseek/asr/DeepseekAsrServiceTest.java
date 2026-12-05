package com.bytedesk.ai.provider.deepseek.asr;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekProperties;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;

/**
 * {@link DeepseekAsrService} 单元测试：覆盖官方约束校验（大小 / 扩展名 / WAV 头解析：PCM、16 bit、
 * 采样率、时长）、multipart 请求体与响应解析。
 */
class DeepseekAsrServiceTest {

    private DeepseekProperties properties;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekAsrService service;

    @BeforeEach
    void setUp() {
        properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new DeepseekAsrService(
                new DeepseekRestClientFactory(builder,
                        new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment())),
                new DeepseekCredentialsResolver(properties, org.mockito.Mockito.mock(LlmProviderRestService.class)));
    }

    /**
     * 构造一个带 44 字节标准头的 16 位 PCM WAV。
     */
    private static byte[] wav(int sampleRate, int channels, int bitsPerSample, int audioFormat, long dataBytes) {
        ByteBuffer buffer = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        buffer.putInt(36 + (int) dataBytes);
        buffer.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        buffer.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        buffer.putInt(16);
        buffer.putShort((short) audioFormat);
        buffer.putShort((short) channels);
        buffer.putInt(sampleRate);
        buffer.putInt(sampleRate * channels * bitsPerSample / 8);
        buffer.putShort((short) (channels * bitsPerSample / 8));
        buffer.putShort((short) bitsPerSample);
        buffer.put("data".getBytes(StandardCharsets.US_ASCII));
        buffer.putInt((int) dataBytes);
        return buffer.array();
    }

    /** 16 kHz 单声道 16 bit，指定秒数的 WAV（含真实数据区） */
    private static byte[] wavOfDuration(int seconds) {
        int sampleRate = 16000;
        int bytesPerSecond = sampleRate * 1 * 16 / 8;
        int dataBytes = bytesPerSecond * seconds;
        byte[] header = wav(sampleRate, 1, 16, 1, dataBytes);
        byte[] all = new byte[header.length + Math.min(dataBytes, 1024)];
        System.arraycopy(header, 0, all, 0, header.length);
        return all;
    }

    private static ByteArrayResource resource(byte[] bytes, String name) {
        return new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return name;
            }
        };
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldAcceptValidPcmWav() {
        assertDoesNotThrow(() -> DeepseekAsrService.validate(resource(wavOfDuration(3), "a.wav"), "a.wav"));
        assertDoesNotThrow(() -> DeepseekAsrService.validate(resource(wavOfDuration(120), "a.wav"), "a.wav"));
    }

    @Test
    void validateShouldRejectDurationOver120Seconds() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(wavOfDuration(121), "a.wav"), "a.wav"));
        assertTrue(e.getMessage().contains("120 seconds"));
    }

    @Test
    void validateShouldRejectNonPcmWav() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(wav(16000, 1, 16, 3, 1000), "a.wav"), "a.wav"));
        assertTrue(e.getMessage().contains("audioFormat=1"));
        IllegalArgumentException e2 = assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(wav(16000, 1, 8, 1, 1000), "a.wav"), "a.wav"));
        assertTrue(e2.getMessage().contains("16-bit"));
    }

    @Test
    void validateShouldRejectUnsupportedSampleRateOrChannels() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(wav(44101, 1, 16, 1, 1000), "a.wav"), "a.wav"));
        assertTrue(e.getMessage().contains("sample rate"));
        IllegalArgumentException e2 = assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(wav(16000, 3, 16, 1, 1000), "a.wav"), "a.wav"));
        assertTrue(e2.getMessage().contains("mono or stereo"));
        assertDoesNotThrow(() -> DeepseekAsrService.validate(resource(wav(48000, 2, 16, 1, 1000), "a.wav"), "a.wav"));
    }

    @Test
    void validateShouldRejectWrongContainerAndExtensions() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource("OGGS....".getBytes(StandardCharsets.US_ASCII), "a.wav"), "a.wav"));
        assertTrue(e.getMessage().contains("RIFF/WAVE"));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(new byte[] { 1 }, "a.mp3"), "a.mp3"));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(new byte[] { 1 }, "noext"), "noext"));
        assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(new byte[0], "a.wav"), "a.wav"));
        // opus 不解析头，交给上游判断
        assertDoesNotThrow(() -> DeepseekAsrService.validate(resource(new byte[] { 1 }, "a.opus"), "a.opus"));
    }

    @Test
    void validateShouldRejectFileOver8MiB() {
        byte[] big = new byte[(int) DeepseekAsrService.MAX_FILE_SIZE + 1];
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> DeepseekAsrService.validate(resource(big, "a.opus"), "a.opus"));
        assertTrue(e.getMessage().contains("8 MiB"));
    }

    // ────────────────────────────── http ──────────────────────────────

    @Test
    void recognizeShouldPostMultipartAndParseResponse() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/asr"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andExpect(request -> {
                    String body = request.getBody().toString();
                    assertTrue(body.contains("name=\"file\""), "file part missing");
                    assertTrue(body.contains("filename=\"speech.wav\""), "filename must be forwarded");
                })
                .andRespond(withSuccess(
                        "{\"request_id\":\"0b8c1c7e-3c0e-4d0f-9d3a-5f2a6f7e8b90\",\"text\":\"今天上海的天气怎么样？\",\"duration_ms\":3200}",
                        MediaType.APPLICATION_JSON));

        DeepseekAsrResponse response = service.recognize(resource(wavOfDuration(3), "speech.wav"), "speech.wav", null);

        assertEquals("0b8c1c7e-3c0e-4d0f-9d3a-5f2a6f7e8b90", response.getRequestId());
        assertEquals("今天上海的天气怎么样？", response.getText());
        assertEquals(3200L, response.getDurationMs());
        server.verify();
    }

    @Test
    void recognizeShouldPropagateUpstreamFormatError() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/asr"))
                .andRespond(request -> new org.springframework.mock.http.client.MockClientHttpResponse(
                        "{\"error\":{\"message\":\"Audio must be 16-bit PCM WAV or Ogg Opus\",\"type\":\"invalid_request_error\"}}"
                                .getBytes(StandardCharsets.UTF_8),
                        org.springframework.http.HttpStatus.BAD_REQUEST));

        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> service.recognize(resource(wavOfDuration(1), "a.wav"), "a.wav", null));

        assertEquals(400, e.getStatus());
        assertEquals("Audio must be 16-bit PCM WAV or Ogg Opus", e.getMessage());
    }

    @SuppressWarnings("unused")
    private static byte[] concat(byte[] a, byte[] b) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(a);
        out.write(b);
        return out.toByteArray();
    }
}
