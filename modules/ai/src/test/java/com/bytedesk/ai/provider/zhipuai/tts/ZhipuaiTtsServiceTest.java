package com.bytedesk.ai.provider.zhipuai.tts;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * {@link ZhipuaiTtsService} 单元测试：覆盖官方约束校验、默认值补齐、wav 采样率解析与
 * 流式结束帧识别，不发起网络请求。
 */
class ZhipuaiTtsServiceTest {

    // ────────────────────────────── validate ──────────────────────────────

    @Test
    void validateShouldAcceptMinimalRequest() {
        ZhipuaiTtsRequest request = normalize("你好，今天天气怎么样");
        assertDoesNotThrow(() -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldRejectBlankInput() {
        ZhipuaiTtsRequest request = normalize("   ");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldRejectInputOver1024Characters() {
        ZhipuaiTtsRequest request = normalize("a".repeat(ZhipuaiTtsRequest.MAX_INPUT_LENGTH + 1));
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldAcceptInputAtExactLimit() {
        ZhipuaiTtsRequest request = normalize("a".repeat(ZhipuaiTtsRequest.MAX_INPUT_LENGTH));
        assertDoesNotThrow(() -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldRejectUnknownModel() {
        ZhipuaiTtsRequest request = normalize("hello");
        request.setModel("glm-4-tts");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldRejectBlankVoice() {
        ZhipuaiTtsRequest request = normalize("hello");
        request.setVoice("");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldAcceptClonedVoiceId() {
        // 复刻音色 id 由平台生成，无法本地穷举，只要非空即通过
        ZhipuaiTtsRequest request = normalize("hello");
        request.setVoice("custom-voice-xyz");
        assertDoesNotThrow(() -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldEnforceSpeedRange() {
        ZhipuaiTtsRequest request = normalize("hello");
        request.setSpeed(0.5);
        assertDoesNotThrow(() -> ZhipuaiTtsService.validate(request));
        request.setSpeed(2.0);
        assertDoesNotThrow(() -> ZhipuaiTtsService.validate(request));
        request.setSpeed(0.49);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
        request.setSpeed(2.01);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldEnforceVolumeRangeExcludingZero() {
        ZhipuaiTtsRequest request = normalize("hello");
        request.setVolume(0.01);
        assertDoesNotThrow(() -> ZhipuaiTtsService.validate(request));
        request.setVolume(10.0);
        assertDoesNotThrow(() -> ZhipuaiTtsService.validate(request));
        request.setVolume(0.0);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
        request.setVolume(10.01);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldRejectUnknownResponseFormat() {
        ZhipuaiTtsRequest request = normalize("hello");
        request.setResponseFormat("mp3");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldRejectWavWhenStreaming() {
        // 官方限制：流式仅支持 pcm
        ZhipuaiTtsRequest request = normalizeStream("hello");
        request.setResponseFormat(ZhipuaiTtsRequest.FORMAT_WAV);
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldRejectUnknownEncodeFormatWhenStreaming() {
        ZhipuaiTtsRequest request = normalizeStream("hello");
        request.setEncodeFormat("utf8");
        assertThrows(IllegalArgumentException.class, () -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void validateShouldAcceptHexEncodeFormatWhenStreaming() {
        ZhipuaiTtsRequest request = normalizeStream("hello");
        request.setEncodeFormat(ZhipuaiTtsRequest.ENCODE_HEX);
        assertDoesNotThrow(() -> ZhipuaiTtsService.validate(request));
    }

    @Test
    void synthesizeShouldThrowWithoutApiKey() {
        // 仅验证未配置 Key 时的快速失败，不发请求：校验通过后立即抛 IllegalStateException
        ZhipuaiTtsService service = new ZhipuaiTtsService(
                org.springframework.web.client.RestClient.builder(), "https://open.bigmodel.cn/api/paas", "");
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput("hello");
        assertThrows(IllegalStateException.class, () -> service.synthesize(request));
    }

    @Test
    void validateShouldPropagateIllegalArgumentBeforeAvailabilityCheck() {
        ZhipuaiTtsService service = new ZhipuaiTtsService(
                org.springframework.web.client.RestClient.builder(), "https://open.bigmodel.cn/api/paas", "");
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput("");
        // 参数错误优先于未配置 Key
        assertThrows(IllegalArgumentException.class, () -> service.synthesize(request));
    }

    // ────────────────────────────── normalize ──────────────────────────────

    @Test
    void normalizeShouldFillSyncDefaults() {
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput("hello");
        ZhipuaiTtsRequest normalized = ZhipuaiTtsService.normalize(request, false);
        assertEquals(ZhipuaiTtsRequest.DEFAULT_MODEL, normalized.getModel());
        assertEquals(ZhipuaiTtsRequest.DEFAULT_VOICE, normalized.getVoice());
        assertEquals(ZhipuaiTtsRequest.FORMAT_WAV, normalized.getResponseFormat());
        assertFalse(normalized.getStream());
        assertNull(normalized.getEncodeFormat());
    }

    @Test
    void normalizeShouldForcePcmAndBase64WhenStreaming() {
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput("hello");
        request.setResponseFormat(ZhipuaiTtsRequest.FORMAT_WAV);
        ZhipuaiTtsRequest normalized = ZhipuaiTtsService.normalize(request, true);
        assertTrue(normalized.getStream());
        assertEquals(ZhipuaiTtsRequest.FORMAT_PCM, normalized.getResponseFormat());
        assertEquals(ZhipuaiTtsRequest.ENCODE_BASE64, normalized.getEncodeFormat());
    }

    @Test
    void normalizeShouldOverrideCallerStreamFlag() {
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput("hello");
        request.setStream(true);
        assertFalse(ZhipuaiTtsService.normalize(request, false).getStream());
        request.setStream(false);
        assertTrue(ZhipuaiTtsService.normalize(request, true).getStream());
    }

    @Test
    void normalizeShouldKeepExplicitValues() {
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput("hello");
        request.setVoice("xiaochen");
        request.setSpeed(1.5);
        request.setVolume(3.0);
        request.setWatermarkEnabled(false);
        ZhipuaiTtsRequest normalized = ZhipuaiTtsService.normalize(request, false);
        assertEquals("xiaochen", normalized.getVoice());
        assertEquals(1.5, normalized.getSpeed());
        assertEquals(3.0, normalized.getVolume());
        assertEquals(Boolean.FALSE, normalized.getWatermarkEnabled());
    }

    // ────────────────────────────── wav header ──────────────────────────────

    @Test
    void parseWavSampleRateShouldReadFmtChunk() {
        byte[] wav = new byte[44];
        writeAscii(wav, 0, "RIFF");
        writeIntLE(wav, 4, 36);
        writeAscii(wav, 8, "WAVE");
        writeAscii(wav, 12, "fmt ");
        writeIntLE(wav, 16, 16);
        writeIntLE(wav, 20, 1);    // PCM
        writeIntLE(wav, 22, 1);    // mono
        writeIntLE(wav, 24, 24000); // sample rate
        writeIntLE(wav, 28, 48000); // byte rate
        writeAscii(wav, 36, "data");
        writeIntLE(wav, 40, 0);
        assertEquals(24000, ZhipuaiTtsService.parseWavSampleRate(wav));
    }

    @Test
    void parseWavSampleRateShouldSkipUnknownChunkBeforeFmt() {
        // 某些编码器会在 fmt 前插入 LIST 等 chunk
        byte[] wav = new byte[60];
        writeAscii(wav, 0, "RIFF");
        writeAscii(wav, 8, "WAVE");
        writeAscii(wav, 12, "LIST");
        writeIntLE(wav, 16, 4);
        writeAscii(wav, 20, "INFO");
        writeAscii(wav, 24, "fmt ");
        writeIntLE(wav, 28, 16);
        writeIntLE(wav, 36, 16000);
        assertEquals(16000, ZhipuaiTtsService.parseWavSampleRate(wav));
    }

    @Test
    void parseWavSampleRateShouldFallBackOnNonWavBytes() {
        byte[] pcm = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24,
                25, 26, 27, 28, 29, 30, 31};
        assertEquals(ZhipuaiTtsResponse.RECOMMENDED_SAMPLE_RATE, ZhipuaiTtsService.parseWavSampleRate(pcm));
        assertEquals(ZhipuaiTtsResponse.RECOMMENDED_SAMPLE_RATE, ZhipuaiTtsService.parseWavSampleRate(new byte[0]));
        assertEquals(ZhipuaiTtsResponse.RECOMMENDED_SAMPLE_RATE, ZhipuaiTtsService.parseWavSampleRate(null));
    }

    // ────────────────────────────── finish frame ──────────────────────────────

    @Test
    void isFinishOrErrorFrameShouldDetectFinishErrorAndSynthetic() {
        assertTrue(ZhipuaiTtsService.isFinishOrErrorFrame(
                "{\"choices\":[{\"finish_reason\":\"stop\",\"index\":2}],\"created\":1752579445091}"));
        assertTrue(ZhipuaiTtsService.isFinishOrErrorFrame(
                "{\"error\":{\"code\":\"1214\",\"message\":\"音色id不存在\"}}"));
        assertTrue(ZhipuaiTtsService.isFinishOrErrorFrame(ZhipuaiTtsService.SYNTHETIC_FINISH_FRAME));
    }

    @Test
    void isFinishOrErrorFrameShouldNotMatchAudioDelta() {
        // base64 内容只含 [A-Za-z0-9+/=]，不会包含引号，因此不会误判
        String delta = "{\"id\":\"202507151937066dbff80cdc994b58\",\"created\":1752579443,\"model\":\"glm-tts\","
                + "\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"return_sample_rate\":24000,"
                + "\"content\":\"AgAAAAEAAAAAAAEAAAABAAEAAQABAAEAAQABAAEAAQABAAEAAgABAAEAAQABAAEAAQABAAEAAQABAAAA\"}}]}";
        assertFalse(ZhipuaiTtsService.isFinishOrErrorFrame(delta));
        assertFalse(ZhipuaiTtsService.isFinishOrErrorFrame(""));
        assertFalse(ZhipuaiTtsService.isFinishOrErrorFrame(null));
    }

    // ────────────────────────────── response dto ──────────────────────────────

    @Test
    void responseShouldExposeDeltaAndFinishConveniences() throws Exception {
        String delta = "{\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"return_sample_rate\":24000,"
                + "\"content\":\"QUJD\"}}]}";
        ZhipuaiTtsResponse chunk = new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(delta, ZhipuaiTtsResponse.class);
        assertTrue(chunk.isAudioDelta());
        assertFalse(chunk.isFinish());
        assertEquals("QUJD", chunk.getAudioContent());
        assertEquals(24000, chunk.getSampleRate());

        String finish = "{\"choices\":[{\"finish_reason\":\"stop\",\"index\":1}]}";
        ZhipuaiTtsResponse end = new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(finish, ZhipuaiTtsResponse.class);
        assertTrue(end.isFinish());
        assertFalse(end.isAudioDelta());
        assertNull(end.getAudioContent());
    }

    @Test
    void responseShouldParseErrorFrame() throws Exception {
        String error = "{\"error\":{\"code\":\"1214\",\"message\":\"音色id不存在\"}}";
        ZhipuaiTtsResponse parsed = new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(error, ZhipuaiTtsResponse.class);
        assertEquals("1214", parsed.getError().getCode());
        assertEquals("音色id不存在", parsed.getError().getMessage());
    }

    // ────────────────────────────── helpers ──────────────────────────────

    private static ZhipuaiTtsRequest normalize(String input) {
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput(input);
        return ZhipuaiTtsService.normalize(request, false);
    }

    private static ZhipuaiTtsRequest normalizeStream(String input) {
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput(input);
        return ZhipuaiTtsService.normalize(request, true);
    }

    private static void writeAscii(byte[] target, int offset, String value) {
        for (int i = 0; i < value.length(); i++) {
            target[offset + i] = (byte) value.charAt(i);
        }
    }

    private static void writeIntLE(byte[] target, int offset, int value) {
        target[offset] = (byte) value;
        target[offset + 1] = (byte) (value >>> 8);
        target[offset + 2] = (byte) (value >>> 16);
        target[offset + 3] = (byte) (value >>> 24);
    }
}
