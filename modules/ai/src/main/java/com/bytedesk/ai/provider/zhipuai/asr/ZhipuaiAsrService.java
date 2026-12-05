/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.asr;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.MultipartBodyBuilder;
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
 * 智谱 语音转文本（ASR）REST 服务
 * https://docs.bigmodel.cn/api-reference/模型-api/语音转文本
 * https://docs.bigmodel.cn/cn/guide/models/sound-and-video/glm-asr-2512
 *
 * <p>
 * z-ai-sdk（0.3.5）的 {@code AudioTranscriptionRequest} 只接受本地 {@code java.io.File}（内部校验
 * {@code File.exists()}），且未实现文档中的 {@code hotwords} / {@code prompt} / {@code file_base64} 参数，
 * 因此直接通过 HTTP multipart 调用开放平台：
 * </p>
 * <pre>
 * POST {base-url}/audio/transcriptions
 * Authorization: Bearer {api-key}
 * Content-Type: multipart/form-data
 * </pre>
 * <p>
 * base-url 复用 {@code spring.ai.zhipuai.base-url}，经 {@link ZhipuaiUrlUtils#normalizeBaseUrl}
 * 规范化为形如 {@code https://open.bigmodel.cn/api/paas/v4/}；api-key 复用
 * {@code spring.ai.zhipuai.api-key}。
 * </p>
 */
@Slf4j
@Service
public class ZhipuaiAsrService {

    /** 智谱语音转文本接口路径（相对于规范化后的 base-url） */
    static final String TRANSCRIPTIONS_PATH = "audio/transcriptions";

    /** SSE 保活注释帧前缀 */
    private static final String SSE_PING_PREFIX = ":";

    /** 最大文件大小：25 MB */
    public static final long MAX_FILE_SIZE = 25L * 1024 * 1024;

    /** 最大音频时长（秒） */
    public static final int MAX_DURATION_SECONDS = 30;

    /** 支持的音频扩展名 */
    public static final Set<String> ALLOWED_EXTENSIONS = Set.of("wav", "mp3");

    /** 热词表最大数量 */
    public static final int MAX_HOTWORDS = 100;

    /** prompt 建议最大长度（字符） */
    public static final int MAX_PROMPT_LENGTH = 8000;

    /** request_id 长度范围（字符） */
    public static final int REQUEST_ID_MIN_LENGTH = 6;
    public static final int REQUEST_ID_MAX_LENGTH = 64;

    /** user_id 长度范围（字符） */
    public static final int USER_ID_MIN_LENGTH = 6;
    public static final int USER_ID_MAX_LENGTH = 128;

    /** 默认 SSE 超时（毫秒） */
    public static final long DEFAULT_SSE_TIMEOUT_MILLIS = 120_000L;

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ZhipuaiAsrService(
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
     * 同步转录：模型生成完所有内容后一次性返回完整文本。
     *
     * @param file     音频资源（WAV / MP3，25MB 内，时长 ≤ 30 秒）
     * @param filename 文件名，用于推断类型与透传
     * @param prompt   可选，长文本场景中提供之前的转录结果作为上下文（建议 &lt; 8000 字）
     * @param hotwords 可选，热词表，如 ["人名","地名"]（建议 ≤ 100 个）
     * @param requestId 可选，请求唯一标识（6~64 字符）
     * @param userId   可选，终端用户唯一 ID（6~128 字符）
     * @return 转录结果（含完整 text）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiAsrResponse transcribe(
            Resource file, String filename, String prompt, List<String> hotwords, String requestId, String userId) {
        validate(file, filename, prompt, hotwords, requestId, userId);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(TRANSCRIPTIONS_PATH.split("/")).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(buildBody(file, filename, false, prompt, hotwords, requestId, userId))
                .retrieve()
                .body(String.class);

        try {
            ZhipuaiAsrResponse response = objectMapper.readValue(raw, ZhipuaiAsrResponse.class);
            log.debug("Zhipuai ASR response: id={}, textLength={}", response.getId(),
                    response.getText() != null ? response.getText().length() : 0);
            return response;
        } catch (Exception e) {
            log.error("Failed to parse Zhipuai ASR response: {}", raw, e);
            throw new IllegalStateException("Failed to parse Zhipuai ASR response", e);
        }
    }

    /**
     * 便捷重载：同步转录，仅上传文件。
     */
    public ZhipuaiAsrResponse transcribe(Resource file, String filename) {
        return transcribe(file, filename, null, null, null, null);
    }

    /**
     * 流式转录句柄：可主动关闭上游连接，可等待流结束。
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
                    log.debug("Error closing Zhipuai ASR stream response", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }

        /**
         * 等待流结束（上游关闭、收到 [DONE] 或出错）。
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
     * 底层流式转录：建立到智谱的 SSE 连接，逐帧回调 data（JSON 字符串），结束时回调 {@code [DONE]}。
     * 收到 {@code [DONE]} 后主动关闭上游连接，避免读取线程因服务端保持连接而阻塞。
     * 非框架场景（如自行消费流）可直接使用本方法；Spring MVC 场景请用 {@link #transcribeStreamToEmitter}。
     *
     * @param onData  每帧 data 回调（含结束标记 {@code [DONE]}）
     * @param onError 上游或网络错误回调
     * @return 可主动关闭、可等待的流句柄
     */
    public StreamHandle transcribeStream(
            Resource file, String filename, String prompt, List<String> hotwords,
            String requestId, String userId, Consumer<String> onData, Consumer<Throwable> onError) {
        validate(file, filename, prompt, hotwords, requestId, userId);
        Assert.notNull(onData, "onData must not be null");
        Assert.notNull(onError, "onError must not be null");
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        StreamHandle handle = new StreamHandle();
        handle.thread = Thread.startVirtualThread(() -> {
            try {
                restClient.post()
                        .uri(uriBuilder -> uriBuilder.pathSegment(TRANSCRIPTIONS_PATH.split("/")).build())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .body(buildBody(file, filename, true, prompt, hotwords, requestId, userId))
                        .exchange((request, response) -> {
                            handle.response = response;
                            if (handle.closed.get()) {
                                response.close();
                                return null;
                            }
                            if (response.getStatusCode().isError()) {
                                String errorBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                                throw new IllegalStateException("ASR stream failed with status "
                                        + response.getStatusCode() + ": " + errorBody);
                            }
                            readSseStream(response, data -> {
                                if (handle.closed.get()) {
                                    return;
                                }
                                onData.accept(data);
                                if (ZhipuaiAsrResponse.STREAM_DONE.equals(data)) {
                                    // 上游已结束，主动关闭以免读取线程在 readLine() 上阻塞
                                    handle.close();
                                }
                            }, handle.closed);
                            if (!handle.closed.get()) {
                                // 上游未发送 [DONE] 便关闭：补发结束标记，让下游按正常结束处理
                                onData.accept(ZhipuaiAsrResponse.STREAM_DONE);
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

    /**
     * 流式转录并转发为 Spring {@link SseEmitter}，便于前端直接消费。
     * 每帧 data 为 JSON（含 type / delta），结束时转发 {@code data: [DONE]} 后 {@code complete()}。
     * <p>
     * 先注册 emitter 回调再启动上游线程，确保 {@code complete()} / {@code completeWithError()}
     * 不会在 handler 绑定前触发而丢失；客户端断开、超时或上游出错时自动关闭上游连接。
     * </p>
     *
     * @param timeoutMillis SSE 超时（毫秒）
     * @return 可直接返回给前端的 SseEmitter
     */
    public SseEmitter transcribeStreamToEmitter(
            Resource file, String filename, String prompt, List<String> hotwords,
            String requestId, String userId, long timeoutMillis) {
        validate(file, filename, prompt, hotwords, requestId, userId);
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
            log.warn("Zhipuai ASR SSE connection timed out");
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
            handleRef.set(transcribeStream(file, filename, prompt, hotwords, requestId, userId,
                    data -> {
                        if (clientGone.get()) {
                            return;
                        }
                        try {
                            if (ZhipuaiAsrResponse.STREAM_DONE.equals(data)) {
                                emitter.send(SseEmitter.event().data(ZhipuaiAsrResponse.STREAM_DONE));
                                emitter.complete();
                                return;
                            }
                            // 必须发送 UTF-8 字节而非 String：SseEmitter 对 String data 走 writeStringData，
                            // 最终由 StringHttpMessageConverter 以默认 ISO-8859-1 写出，中文会变成 '?'，
                            // 且传入的 media type 不影响 charset；byte[] 走 ByteArrayHttpMessageConverter 原样透传
                            emitter.send(SseEmitter.event()
                                    .data(data.getBytes(StandardCharsets.UTF_8), MediaType.APPLICATION_OCTET_STREAM));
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
                            log.error("Zhipuai ASR stream error", error);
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
     * 便捷重载：流式转录，仅上传文件，默认超时。
     */
    public SseEmitter transcribeStreamToEmitter(Resource file, String filename) {
        return transcribeStreamToEmitter(file, filename, null, null, null, null, DEFAULT_SSE_TIMEOUT_MILLIS);
    }

    // ────────────────────────────── 内部 ──────────────────────────────

    private org.springframework.util.MultiValueMap<String, org.springframework.http.HttpEntity<?>> buildBody(
            Resource file, String filename, boolean stream, String prompt, List<String> hotwords,
            String requestId, String userId) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("model", ZhipuaiAsrResponse.DEFAULT_MODEL);
        builder.part("stream", Boolean.toString(stream));
        builder.part("file", file, MediaType.APPLICATION_OCTET_STREAM)
                .filename(StringUtils.hasText(filename) ? filename : "audio");
        if (StringUtils.hasText(prompt)) {
            builder.part("prompt", prompt);
        }
        if (hotwords != null && !hotwords.isEmpty()) {
            try {
                builder.part("hotwords", objectMapper.writeValueAsString(hotwords));
            } catch (Exception e) {
                throw new IllegalArgumentException("hotwords must be serializable", e);
            }
        }
        if (StringUtils.hasText(requestId)) {
            builder.part("request_id", requestId);
        }
        if (StringUtils.hasText(userId)) {
            builder.part("user_id", userId);
        }
        return builder.build();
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

    /**
     * 按官方文档约束校验参数。
     * https://docs.bigmodel.cn/api-reference/模型-api/语音转文本
     */
    static void validate(Resource file, String filename, String prompt, List<String> hotwords,
            String requestId, String userId) {
        Assert.notNull(file, "file must not be null");
        try {
            long size = file.contentLength();
            Assert.isTrue(size > 0, "file must not be empty");
            Assert.isTrue(size <= MAX_FILE_SIZE, "file must not exceed 25MB");
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        String extension = extension(filename);
        Assert.hasText(extension, "filename must have an extension");
        Assert.isTrue(ALLOWED_EXTENSIONS.contains(extension),
                "file must be one of " + ALLOWED_EXTENSIONS + ", got: " + extension);

        if (StringUtils.hasText(prompt)) {
            Assert.isTrue(prompt.length() <= MAX_PROMPT_LENGTH,
                    "prompt must not exceed " + MAX_PROMPT_LENGTH + " characters");
        }
        if (hotwords != null) {
            Assert.isTrue(hotwords.size() <= MAX_HOTWORDS, "hotwords must not exceed " + MAX_HOTWORDS + " items");
        }
        checkIdLength("request_id", requestId, REQUEST_ID_MIN_LENGTH, REQUEST_ID_MAX_LENGTH);
        checkIdLength("user_id", userId, USER_ID_MIN_LENGTH, USER_ID_MAX_LENGTH);
    }

    private static void checkIdLength(String field, String value, int minLength, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        int length = value.length();
        Assert.isTrue(length >= minLength && length <= maxLength,
                field + " length must be between " + minLength + " and " + maxLength + " characters");
    }

    private static String extension(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot < 0 || dot == filename.length() - 1 ? "" : filename.substring(dot + 1).toLowerCase();
    }
}
