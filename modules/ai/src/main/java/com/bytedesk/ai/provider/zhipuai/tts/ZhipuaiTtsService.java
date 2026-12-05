/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.tts;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 文本转语音（TTS）REST 服务
 * https://docs.bigmodel.cn/api-reference/模型-api/文本转语音
 * https://docs.bigmodel.cn/cn/guide/models/sound-and-video/glm-tts
 *
 * <p>
 * 直接通过 HTTP 调用开放平台（与 asr / ocr 子包一致，不经过 z-ai-sdk）：
 * </p>
 * <pre>
 * POST {base-url}/audio/speech
 * Authorization: Bearer {api-key}
 * Content-Type: application/json
 * </pre>
 * <p>
 * 同步模式（stream=false）响应体为音频二进制（wav / pcm）而非 JSON；流式模式（stream=true）响应体为
 * text/event-stream，每个 data 帧是 chat-completion 风格 JSON（见 {@link ZhipuaiTtsResponse}），
 * 以 {@code finish_reason=stop} 帧结束，<b>不发送</b> {@code [DONE]}。
 * </p>
 * <p>
 * base-url 复用 {@code spring.ai.zhipuai.base-url}，经 {@link ZhipuaiUrlUtils#normalizeBaseUrl}
 * 规范化为形如 {@code https://open.bigmodel.cn/api/paas/v4/}；api-key 复用
 * {@code spring.ai.zhipuai.api-key}。
 * </p>
 */
@Slf4j
@Service
public class ZhipuaiTtsService {

    /** 智谱文本转语音接口路径（相对于规范化后的 base-url） */
    static final String SPEECH_PATH = "audio/speech";

    /** SSE 保活注释帧前缀 */
    private static final String SSE_PING_PREFIX = ":";

    /** 默认 SSE 超时（毫秒） */
    public static final long DEFAULT_SSE_TIMEOUT_MILLIS = 120_000L;

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ZhipuaiTtsService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.objectMapper = new ObjectMapper();
        this.restClient = restClientBuilder
                .baseUrl(ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl))
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * 是否已配置 API Key（未配置时接口不可用，不会抛出异常）
     */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    /**
     * 同步合成的结果：音频字节 + 实际返回的 Content-Type。
     */
    public static final class AudioResult {

        private final byte[] audio;

        private final MediaType contentType;

        private final int sampleRate;

        AudioResult(byte[] audio, MediaType contentType, int sampleRate) {
            this.audio = audio;
            this.contentType = contentType;
            this.sampleRate = sampleRate;
        }

        /** 音频字节（wav 为完整文件头+数据；pcm 为裸采样） */
        public byte[] getAudio() {
            return audio;
        }

        /** 上游返回的 Content-Type，如 {@code audio/wav}；缺省为 {@code application/octet-stream} */
        public MediaType getContentType() {
            return contentType;
        }

        /** 采样率（Hz）：wav 由文件头解析，pcm 取官方推荐值 24000 */
        public int getSampleRate() {
            return sampleRate;
        }
    }

    /**
     * 同步合成：模型生成完所有内容后一次性返回完整音频。
     *
     * @param request 合成请求（model / input / voice 必填，其余可选）
     * @return 音频结果（wav / pcm 二进制）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key，或上游返回了错误体而非音频
     * @throws RestClientException      智谱接口调用失败
     */
    public AudioResult synthesize(ZhipuaiTtsRequest request) {
        Assert.notNull(request, "request must not be null");
        // 同步接口强制 stream=false，忽略调用方传入的 stream
        ZhipuaiTtsRequest normalized = normalize(request, false);
        validate(normalized);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        return restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(SPEECH_PATH.split("/")).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.ALL)
                .body(toJson(normalized))
                .exchange((req, response) -> {
                    if (response.getStatusCode().isError()) {
                        String errorBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        throw new IllegalStateException("Zhipuai TTS failed with status "
                                + response.getStatusCode() + ": " + errorBody);
                    }
                    MediaType contentType = response.getHeaders().getContentType();
                    byte[] audio = response.getBody().readAllBytes();
                    // 上游出错时可能返回 200 + JSON 错误体（如 {"error":{"code":"1214",...}}）
                    if (contentType != null && MediaType.APPLICATION_JSON.isCompatibleWith(contentType)) {
                        throw new IllegalStateException("Zhipuai TTS failed: " + new String(audio, StandardCharsets.UTF_8));
                    }
                    Assert.isTrue(audio.length > 0, "Zhipuai TTS returned empty audio");
                    int sampleRate = isWav(contentType, normalized.getResponseFormat())
                            ? parseWavSampleRate(audio)
                            : ZhipuaiTtsResponse.RECOMMENDED_SAMPLE_RATE;
                    log.debug("Zhipuai TTS sync response: bytes={}, contentType={}, sampleRate={}",
                            audio.length, contentType, sampleRate);
                    return new AudioResult(audio,
                            contentType != null ? contentType : MediaType.APPLICATION_OCTET_STREAM,
                            sampleRate);
                });
    }

    /**
     * 便捷重载：使用默认音色、默认输出格式（wav）同步合成。
     */
    public AudioResult synthesize(String input) {
        return synthesize(input, ZhipuaiTtsRequest.DEFAULT_VOICE, ZhipuaiTtsRequest.FORMAT_WAV);
    }

    /**
     * 便捷重载：指定音色与输出格式同步合成。
     */
    public AudioResult synthesize(String input, String voice, String responseFormat) {
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput(input);
        request.setVoice(voice);
        request.setResponseFormat(responseFormat);
        return synthesize(request);
    }

    /**
     * 流式合成句柄：可主动关闭上游连接，可等待流结束。
     */
    public static final class StreamHandle {

        private final AtomicBoolean closed = new AtomicBoolean(false);

        private volatile ClientHttpResponse response;

        private volatile Thread thread;

        private StreamHandle() {
        }

        /**
         * 主动关闭：释放底层 HTTP 连接并停止读取；不触发 onError。
         */
        public void close() {
            closed.set(true);
            ClientHttpResponse current = response;
            if (current != null) {
                try {
                    current.close();
                } catch (Exception e) {
                    log.debug("Error closing Zhipuai TTS stream response", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }

        /**
         * 等待流结束（上游关闭、收到 finish_reason=stop 或出错）。
         */
        public void await() throws InterruptedException {
            Thread current = thread;
            if (current != null) {
                current.join();
            }
        }

        public boolean isClosed() {
            return closed.get();
        }
    }

    /**
     * 底层流式合成：建立到智谱的 SSE 连接，逐帧回调 data（JSON 字符串）。
     * 收到 {@code finish_reason=stop} 帧后主动关闭上游连接，避免读取线程因服务端保持连接而阻塞。
     * 若上游在未发送结束帧的情况下关闭，则补发一个合成的 {@code finish_reason=stop} JSON 作为结束标记，
     * 使下游始终能以统一方式判断结束。与 asr 不同，本接口上游<b>不发送</b> {@code [DONE]}。
     * 非框架场景（如自行消费流）可直接使用本方法；Spring MVC 场景请用 {@link #synthesizeStreamToEmitter}。
     *
     * @param onData  每帧 data 回调（JSON 字符串，最后一个为结束帧）
     * @param onError 上游或网络错误回调
     * @return 可主动关闭、可等待的流句柄
     */
    public StreamHandle synthesizeStream(ZhipuaiTtsRequest request, Consumer<String> onData, Consumer<Throwable> onError) {
        Assert.notNull(request, "request must not be null");
        Assert.notNull(onData, "onData must not be null");
        Assert.notNull(onError, "onError must not be null");
        ZhipuaiTtsRequest normalized = normalize(request, true);
        validate(normalized);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        StreamHandle handle = new StreamHandle();
        handle.thread = Thread.startVirtualThread(() -> {
            try {
                restClient.post()
                        .uri(uriBuilder -> uriBuilder.pathSegment(SPEECH_PATH.split("/")).build())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(toJson(normalized))
                        .exchange((req, response) -> {
                            handle.response = response;
                            if (handle.closed.get()) {
                                response.close();
                                return null;
                            }
                            if (response.getStatusCode().isError()) {
                                String errorBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                                throw new IllegalStateException("TTS stream failed with status "
                                        + response.getStatusCode() + ": " + errorBody);
                            }
                            readSseStream(response, data -> {
                                if (handle.closed.get()) {
                                    return;
                                }
                                onData.accept(data);
                                if (isFinishOrErrorFrame(data)) {
                                    // 上游已结束，主动关闭以免读取线程在 readLine() 上阻塞
                                    handle.close();
                                }
                            }, handle.closed);
                            if (!handle.closed.get()) {
                                // 上游未发送结束帧便关闭：补发合成的结束标记，让下游按正常结束处理
                                onData.accept(SYNTHETIC_FINISH_FRAME);
                            }
                            return null;
                        });
            } catch (Exception e) {
                if (handle.closed.get()) {
                    return;
                }
                onError.accept(e);
            }
        });
        return handle;
    }

    /** 上游未发送结束帧时补发的合成结束标记 */
    static final String SYNTHETIC_FINISH_FRAME = "{\"choices\":[{\"finish_reason\":\"stop\",\"index\":-1}]}";

    /**
     * 流式合成并转发为 Spring {@link SseEmitter}，便于前端直接消费。
     * 每帧 data 为 JSON（见 {@link ZhipuaiTtsResponse}），结束帧后 {@code complete()}。
     * <p>
     * 先注册 emitter 回调再启动上游线程，确保 {@code complete()} / {@code completeWithError()}
     * 不会在 handler 绑定前触发而丢失；客户端断开、超时或上游出错时自动关闭上游连接。
     * </p>
     *
     * @param timeoutMillis SSE 超时（毫秒）
     * @return 可直接返回给前端的 SseEmitter
     */
    public SseEmitter synthesizeStreamToEmitter(ZhipuaiTtsRequest request, long timeoutMillis) {
        Assert.notNull(request, "request must not be null");
        ZhipuaiTtsRequest normalized = normalize(request, true);
        validate(normalized);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        SseEmitter emitter = new SseEmitter(timeoutMillis);
        AtomicBoolean clientGone = new AtomicBoolean(false);
        AtomicReference<StreamHandle> handleRef = new AtomicReference<>();

        // 1) 先注册回调：任何 complete()/completeWithError() 都发生在 handler 可见之后
        emitter.onCompletion(() -> {
            clientGone.set(true);
            StreamHandle handle = handleRef.get();
            if (handle != null) {
                handle.close();
            }
        });
        emitter.onTimeout(() -> {
            log.warn("Zhipuai TTS SSE connection timed out");
            clientGone.set(true);
            StreamHandle handle = handleRef.get();
            if (handle != null) {
                handle.close();
            }
            emitter.complete();
        });
        emitter.onError(e -> {
            clientGone.set(true);
            StreamHandle handle = handleRef.get();
            if (handle != null) {
                handle.close();
            }
            emitter.complete();
        });

        // 2) 再启动上游：此时 emitter 回调已就绪
        try {
            handleRef.set(synthesizeStream(normalized,
                    data -> {
                        if (clientGone.get()) {
                            return;
                        }
                        try {
                            // 必须发送 UTF-8 字节而非 String：SseEmitter 对 String data 走 writeStringData，
                            // 最终由 StringHttpMessageConverter 以默认 ISO-8859-1 写出，中文会变成 '?'，
                            // 且传入的 media type 不影响 charset；byte[] 走 ByteArrayHttpMessageConverter 原样透传
                            emitter.send(SseEmitter.event()
                                    .data(data.getBytes(StandardCharsets.UTF_8), MediaType.APPLICATION_OCTET_STREAM));
                            if (isFinishOrErrorFrame(data)) {
                                emitter.complete();
                            }
                        } catch (IOException | IllegalStateException e) {
                            // 客户端已断开：结束上游订阅
                            clientGone.set(true);
                            StreamHandle handle = handleRef.get();
                            if (handle != null) {
                                handle.close();
                            }
                            emitter.complete();
                        }
                    },
                    error -> {
                        if (clientGone.get()) {
                            emitter.complete();
                        } else {
                            log.error("Zhipuai TTS stream error", error);
                            emitter.completeWithError(error);
                        }
                    }));
        } catch (RuntimeException e) {
            // 校验/配置错误：直接完成，避免返回一个永远不会结束的 emitter
            emitter.completeWithError(e);
        }
        return emitter;
    }

    /**
     * 便捷重载：流式合成，使用默认音色、pcm + base64，默认超时。
     */
    public SseEmitter synthesizeStreamToEmitter(String input) {
        return synthesizeStreamToEmitter(input, ZhipuaiTtsRequest.DEFAULT_VOICE);
    }

    /**
     * 便捷重载：流式合成，指定音色，默认超时。
     */
    public SseEmitter synthesizeStreamToEmitter(String input, String voice) {
        ZhipuaiTtsRequest request = new ZhipuaiTtsRequest();
        request.setInput(input);
        request.setVoice(voice);
        return synthesizeStreamToEmitter(request, DEFAULT_SSE_TIMEOUT_MILLIS);
    }

    // ────────────────────────────── 内部 ──────────────────────────────

    /**
     * 补齐默认值并强制 stream 标志：model → glm-tts，voice → tongtong，
     * 同步默认 wav，流式强制 pcm（官方限制）且默认 base64 编码。
     */
    static ZhipuaiTtsRequest normalize(ZhipuaiTtsRequest request, boolean stream) {
        ZhipuaiTtsRequest normalized = new ZhipuaiTtsRequest();
        normalized.setModel(StringUtils.hasText(request.getModel()) ? request.getModel() : ZhipuaiTtsRequest.DEFAULT_MODEL);
        normalized.setInput(request.getInput());
        normalized.setVoice(StringUtils.hasText(request.getVoice()) ? request.getVoice() : ZhipuaiTtsRequest.DEFAULT_VOICE);
        normalized.setStream(stream);
        normalized.setSpeed(request.getSpeed());
        normalized.setVolume(request.getVolume());
        normalized.setWatermarkEnabled(request.getWatermarkEnabled());
        normalized.setEncodeFormat(stream
                ? (StringUtils.hasText(request.getEncodeFormat()) ? request.getEncodeFormat() : ZhipuaiTtsRequest.ENCODE_BASE64)
                : null);
        if (stream) {
            normalized.setResponseFormat(ZhipuaiTtsRequest.FORMAT_PCM);
        } else {
            normalized.setResponseFormat(StringUtils.hasText(request.getResponseFormat())
                    ? request.getResponseFormat() : ZhipuaiTtsRequest.FORMAT_WAV);
        }
        return normalized;
    }

    /**
     * 按官方文档约束校验参数。
     * https://docs.bigmodel.cn/api-reference/模型-api/文本转语音
     */
    static void validate(ZhipuaiTtsRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getInput(), "input must not be blank");
        Assert.isTrue(request.getInput().length() <= ZhipuaiTtsRequest.MAX_INPUT_LENGTH,
                "input must not exceed " + ZhipuaiTtsRequest.MAX_INPUT_LENGTH + " characters");

        Assert.hasText(request.getModel(), "model must not be blank");
        Assert.isTrue(ZhipuaiTtsRequest.DEFAULT_MODEL.equals(request.getModel()),
                "model must be " + ZhipuaiTtsRequest.DEFAULT_MODEL);

        // voice 支持系统音色以及复刻音色（复刻音色 id 为平台生成的字符串，无法本地穷举），
        // 因此仅校验非空
        Assert.hasText(request.getVoice(), "voice must not be blank");

        if (request.getSpeed() != null) {
            Assert.isTrue(request.getSpeed() >= ZhipuaiTtsRequest.MIN_SPEED
                    && request.getSpeed() <= ZhipuaiTtsRequest.MAX_SPEED,
                    "speed must be between " + ZhipuaiTtsRequest.MIN_SPEED + " and " + ZhipuaiTtsRequest.MAX_SPEED);
        }
        if (request.getVolume() != null) {
            Assert.isTrue(request.getVolume() > 0 && request.getVolume() <= ZhipuaiTtsRequest.MAX_VOLUME,
                    "volume must be in (0, " + ZhipuaiTtsRequest.MAX_VOLUME + "]");
        }
        if (StringUtils.hasText(request.getResponseFormat())) {
            Assert.isTrue(ZhipuaiTtsRequest.RESPONSE_FORMATS.contains(request.getResponseFormat()),
                    "response_format must be one of " + ZhipuaiTtsRequest.RESPONSE_FORMATS);
        }
        if (Boolean.TRUE.equals(request.getStream())) {
            // 官方限制：流式生成音频时仅支持返回 pcm 格式
            Assert.isTrue(ZhipuaiTtsRequest.FORMAT_PCM.equals(request.getResponseFormat()),
                    "response_format must be pcm when stream is true");
            if (StringUtils.hasText(request.getEncodeFormat())) {
                Assert.isTrue(ZhipuaiTtsRequest.ENCODE_FORMATS.contains(request.getEncodeFormat()),
                        "encode_format must be one of " + ZhipuaiTtsRequest.ENCODE_FORMATS);
            }
        }
    }

    private String toJson(ZhipuaiTtsRequest request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (Exception e) {
            throw new IllegalArgumentException("request is not serializable", e);
        }
    }

    /** 结束帧或错误帧：收到后应停止读取 */
    static boolean isFinishOrErrorFrame(String data) {
        if (!StringUtils.hasText(data)) {
            return false;
        }
        String trimmed = data.trim();
        if (SYNTHETIC_FINISH_FRAME.equals(trimmed)) {
            return true;
        }
        return trimmed.contains("\"finish_reason\"") || trimmed.contains("\"error\"");
    }

    /**
     * 逐行读取上游 SSE，遇到空行时将累积的 data 回调；保活注释帧忽略。
     */
    private void readSseStream(ClientHttpResponse response, Consumer<String> onData, AtomicBoolean stop)
            throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            StringBuilder data = new StringBuilder();
            while (!stop.get() && (line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (data.length() > 0) {
                        onData.accept(data.toString());
                        data.setLength(0);
                    }
                    continue;
                }
                if (line.startsWith(SSE_PING_PREFIX)) {
                    continue;
                }
                if (line.startsWith("data:")) {
                    data.append(line.substring(5).trim());
                }
            }
            if (!stop.get() && data.length() > 0) {
                onData.accept(data.toString());
            }
        }
    }

    private static boolean isWav(MediaType contentType, String responseFormat) {
        if (contentType != null && "audio".equals(contentType.getType())
                && ZhipuaiTtsRequest.FORMAT_WAV.equals(contentType.getSubtype())) {
            return true;
        }
        return contentType == null && ZhipuaiTtsRequest.FORMAT_WAV.equals(responseFormat);
    }

    /**
     * 从 RIFF/WAVE 文件头解析采样率（偏移 12 字节处为 "fmt " 块，采样率位于 fmt 块第 4~8 字节）。
     * 解析失败时回退为官方推荐值 24000。
     */
    static int parseWavSampleRate(byte[] audio) {
        if (audio == null || audio.length < 28) {
            return ZhipuaiTtsResponse.RECOMMENDED_SAMPLE_RATE;
        }
        // "RIFF" .... "WAVE"
        if (audio[0] != 'R' || audio[1] != 'I' || audio[2] != 'F' || audio[3] != 'F'
                || audio[8] != 'W' || audio[9] != 'A' || audio[10] != 'V' || audio[11] != 'E') {
            return ZhipuaiTtsResponse.RECOMMENDED_SAMPLE_RATE;
        }
        // 从偏移 12 开始遍历 chunk，寻找 "fmt "
        int offset = 12;
        while (offset + 8 <= audio.length) {
            String chunkId = new String(audio, offset, 4, StandardCharsets.US_ASCII);
            long chunkSize = readLittleEndianInt(audio, offset + 4) & 0xFFFFFFFFL;
            if ("fmt ".equals(chunkId)) {
                if (offset + 8 + 12 > audio.length) {
                    break;
                }
                int sampleRate = readLittleEndianInt(audio, offset + 8 + 4);
                return sampleRate > 0 ? sampleRate : ZhipuaiTtsResponse.RECOMMENDED_SAMPLE_RATE;
            }
            offset += 8 + (int) chunkSize;
            if (chunkSize % 2 == 1) {
                offset += 1; // chunk 按 2 字节对齐，奇数长度含 1 字节填充
            }
        }
        return ZhipuaiTtsResponse.RECOMMENDED_SAMPLE_RATE;
    }

    private static int readLittleEndianInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF)
                | (bytes[offset + 1] & 0xFF) << 8
                | (bytes[offset + 2] & 0xFF) << 16
                | (bytes[offset + 3] & 0xFF) << 24;
    }
}
