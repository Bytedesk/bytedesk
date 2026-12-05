package com.bytedesk.ai.provider.deepseek.tts;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekProperties;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;

/**
 * {@link DeepseekTtsService} 单元测试：覆盖官方约束校验、请求体序列化、
 * 音频流透传（Content-Type / 采样率）与"2xx 但返回 JSON 错误体"的识别。
 */
class DeepseekTtsServiceTest {

    private static final byte[] WAV_BYTES = "RIFF....WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1);

    private DeepseekProperties properties;

    private RestClient.Builder builder;

    private MockRestServiceServer server;

    private DeepseekTtsService service;

    @BeforeEach
    void setUp() {
        properties = new DeepseekProperties();
        properties.setApiKey("sk-test");
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new DeepseekTtsService(
                new DeepseekRestClientFactory(builder, new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment())),
                new DeepseekCredentialsResolver(properties,
                        org.mockito.Mockito.mock(LlmProviderRestService.class)));
    }

    private static DeepseekTtsRequest request(String text) {
        DeepseekTtsRequest request = new DeepseekTtsRequest();
        request.setText(text);
        return request;
    }

    // ────────────────────────────── validation ──────────────────────────────

    @Test
    void validateShouldAcceptMinimalText() {
        assertDoesNotThrow(() -> DeepseekTtsService.validate(request("你好")));
        assertThrows(IllegalArgumentException.class, () -> DeepseekTtsService.validate(request("   ")));
        assertThrows(IllegalArgumentException.class, () -> DeepseekTtsService.validate(null));
    }

    @Test
    void validateShouldEnforceVoiceAndFormatEnums() {
        DeepseekTtsRequest r = request("hi");
        r.setVoiceId("stella");
        r.setFormat("pcm");
        assertDoesNotThrow(() -> DeepseekTtsService.validate(r));
        r.setVoiceId("alice");
        assertThrows(IllegalArgumentException.class, () -> DeepseekTtsService.validate(r));
        r.setVoiceId("tide");
        r.setFormat("mp3");
        assertThrows(IllegalArgumentException.class, () -> DeepseekTtsService.validate(r));
        r.setFormat("WAV"); // 大小写不敏感
        assertDoesNotThrow(() -> DeepseekTtsService.validate(r));
    }

    @Test
    void synthesizeShouldRejectBodyOver64KiB() {
        assertThrows(IllegalArgumentException.class, () -> service.synthesize(request("a".repeat(70_000)), null));
    }

    // ────────────────────────────── streaming passthrough ──────────────────────────────

    @Test
    void synthesizeShouldStreamWavBytesAndPassThroughContentType() throws IOException {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/tts"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"text\":\"Hello from DeepSeek.\",\"voice_id\":\"stella\"}"))
                .andRespond(withSuccess(WAV_BYTES, MediaType.parseMediaType("audio/wav")));

        DeepseekTtsRequest r = request("Hello from DeepSeek.");
        r.setVoiceId("stella");
        try (DeepseekTtsService.AudioStream audio = service.synthesize(r, null)) {
            assertEquals(MediaType.parseMediaType("audio/wav"), audio.getContentType());
            assertEquals(0, audio.getSampleRate(), "wav sample rate is parsed by the client, not the service");
            assertArrayEquals(WAV_BYTES, audio.getBody().readAllBytes());
        }
        server.verify();
    }

    @Test
    void synthesizeShouldReportPcmSampleRate() throws IOException {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/tts"))
                .andRespond(withSuccess(new byte[] { 0, 1, 2 }, MediaType.parseMediaType("audio/pcm")));

        DeepseekTtsRequest r = request("hi");
        r.setFormat("pcm");
        try (DeepseekTtsService.AudioStream audio = service.synthesize(r, null)) {
            assertEquals(MediaType.parseMediaType("audio/pcm"), audio.getContentType());
            assertEquals(24_000, audio.getSampleRate());
        }
    }

    @Test
    void synthesizeShouldOmitNullOptionalFields() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/tts"))
                .andExpect(content().json("{\"text\":\"hi\"}", JsonCompareMode.STRICT))
                .andRespond(withSuccess(new byte[0], MediaType.parseMediaType("audio/wav")));

        try (DeepseekTtsService.AudioStream ignored = service.synthesize(request("hi"), null)) {
            // 仅验证请求体序列化
        }
        server.verify();
    }

    // ────────────────────────────── error bodies ──────────────────────────────

    @Test
    void synthesizeShouldThrowWhenUpstreamReturnsJsonErrorWith200() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/tts"))
                .andRespond(withSuccess(
                        "{\"error\":{\"message\":\"text must not be empty\",\"type\":\"invalid_request_error\"}}",
                        MediaType.APPLICATION_JSON));

        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> service.synthesize(request("hi"), null));

        assertEquals(400, e.getStatus());
        assertEquals("text must not be empty", e.getMessage());
        assertEquals("invalid_request_error", e.getType());
    }

    @Test
    void synthesizeShouldPropagateNon2xxFromStatusHandler() {
        server.expect(requestTo("https://api.deepseek.com/v1/tools/tts"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"Rate limit reached\"}}"));

        DeepseekApiException e = assertThrows(DeepseekApiException.class,
                () -> service.synthesize(request("hi"), null));

        assertEquals(429, e.getStatus());
        assertEquals("Rate limit reached", e.getMessage());
    }
}
