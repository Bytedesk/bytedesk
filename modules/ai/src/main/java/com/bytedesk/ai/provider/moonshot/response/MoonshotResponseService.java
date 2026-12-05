/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.response;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.moonshot.MoonshotUrlUtils;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Kimi Responses API REST 服务
 * https://platform.kimi.com/docs/api/responses
 *
 * <p>
 * OpenAI Responses 兼容接口，基址为 {@code https://api.moonshot.cn/v1}：
 * </p>
 * <pre>
 * POST {base-url}/responses                         创建 Response（stream=true 时返回 SSE）
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * Kimi Responses 仅支持 {@code POST /v1/responses} 单个端点：不支持 retrieve / input_items /
 * delete，{@code store} 固定为 false，{@code previous_response_id} 固定为 null。
 * base-url 取 {@code spring.ai.moonshot.base-url}，经 {@link MoonshotUrlUtils#normalizeBaseUrl}
 * 规范化；api-key 复用 {@code spring.ai.moonshot.api-key}。
 * </p>
 */
@Slf4j
@Service
public class MoonshotResponseService {

    private static final String SSE_PING_PREFIX = ":";

    private static final String SSE_DATA_PREFIX = "data:";

    /** 创建 Response 的路径段 */
    static final String RESPONSES_PATH = "responses";

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public MoonshotResponseService(
            RestClient.Builder restClientBuilder,
            AcceptEncodingIdentityRestClientCustomizer acceptEncodingIdentityRestClientCustomizer,
            @Value("${spring.ai.moonshot.base-url:}") String baseUrl,
            @Value("${spring.ai.moonshot.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.objectMapper = new ObjectMapper();
        String normalizedBaseUrl = MoonshotUrlUtils.normalizeBaseUrl(baseUrl);
        acceptEncodingIdentityRestClientCustomizer.customizeForBaseUrl(restClientBuilder, normalizedBaseUrl);
        this.restClient = restClientBuilder
                .baseUrl(normalizedBaseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();
    }

    /**
     * 是否已配置 API Key（未配置时接口不可用，不会抛出异常）
     */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    // ────────────────────────────── 创建 ──────────────────────────────

    /**
     * 创建一次模型响应（同步，非流式）。
     *
     * @param request 创建请求（model / input 必填）
     * @return Response 对象（含 output / usage / status）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      Kimi 接口调用失败
     */
    public MoonshotResponse create(MoonshotResponseCreateRequest request) {
        validate(request);
        if (!isAvailable()) {
            throw new IllegalStateException("Kimi api key is not configured");
        }
        // 同步接口强制 stream=false，避免拿到 SSE 事件流
        request.setStream(Boolean.FALSE);

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH).build())
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(String.class);
        return parse(raw, MoonshotResponse.class, "create response");
    }

    /**
     * 便捷重载：使用默认模型，纯文本输入。
     */
    public MoonshotResponse create(String input) {
        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setInputText(input);
        return create(request);
    }

    /**
     * 便捷重载：指定模型与纯文本输入。
     */
    public MoonshotResponse create(String model, String input) {
        MoonshotResponseCreateRequest request = new MoonshotResponseCreateRequest();
        request.setModel(model);
        request.setInputText(input);
        return create(request);
    }

    /**
     * 创建一次模型响应（流式），逐事件回调。请求体会被强制设置为 {@code stream=true}。
     * 流结束以 {@code response.completed / incomplete / failed / error} 事件为准；读到终止事件后连接自动关闭。
     *
     * @param request 创建请求（model / input 必填）
     * @param onEvent 每条 SSE 事件解析后的回调（已解析为 {@link MoonshotResponseStreamEvent}）
     * @param onError 异常回调（主动 close 不触发）
     * @return 事件流句柄，可用于等待连接 / 等待结束 / 主动关闭
     */
    public EventStream createStream(
            MoonshotResponseCreateRequest request,
            Consumer<MoonshotResponseStreamEvent> onEvent,
            Consumer<Throwable> onError) {
        validate(request);
        Assert.notNull(onEvent, "onEvent must not be null");
        request.setStream(Boolean.TRUE);

        EventStream stream = new EventStream();
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                if (!isAvailable()) {
                    throw new IllegalStateException("Kimi api key is not configured");
                }
                String body = objectMapper.writeValueAsString(request);
                restClient.post()
                        .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH).build())
                        .header(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .exchange((httpRequest, httpResponse) -> {
                            stream.response = httpResponse;
                            try {
                                if (stream.closed) {
                                    httpResponse.close();
                                    return null;
                                }
                                if (httpResponse.getStatusCode().isError()) {
                                    String errorBody = new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                                    throw new IllegalStateException("Response stream failed with status "
                                            + httpResponse.getStatusCode() + ": " + errorBody);
                                }
                            } finally {
                                stream.connected.countDown();
                            }
                            readSseStream(httpResponse, stream, data -> {
                                MoonshotResponseStreamEvent event = parse(data, MoonshotResponseStreamEvent.class, "stream event");
                                if (event.isTerminal()) {
                                    // 终止事件：回调后主动关闭，避免等待服务端 FIN
                                    onEvent.accept(event);
                                    stream.close();
                                    return;
                                }
                                onEvent.accept(event);
                            });
                            return null;
                        });
            } catch (Exception e) {
                if (stream.closed) {
                    log.debug("Kimi response stream closed");
                    return;
                }
                log.error("Error reading Kimi response stream", e);
                if (onError != null) {
                    onError.accept(e);
                }
            } finally {
                stream.connected.countDown();
            }
        });
        stream.thread = thread;
        return stream;
    }

    /**
     * 创建一次模型响应（流式）并转发为 Spring {@link SseEmitter}，便于浏览器 / 前端直接消费。
     * 每条 SSE data 为 Kimi 原始事件 JSON（透传），客户端断开、超时或上游出错时自动关闭上游连接。
     *
     * @param request       创建请求（model / input 必填）
     * @param timeoutMillis SseEmitter 超时毫秒数，0 表示不超时
     */
    public SseEmitter createStreamToEmitter(MoonshotResponseCreateRequest request, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        AtomicBoolean clientGone = new AtomicBoolean(false);

        EventStream stream = createStream(
                request,
                event -> {
                    if (clientGone.get()) {
                        return;
                    }
                    try {
                        emitter.send(SseEmitter.event().name(event.getType()).data(event));
                    } catch (IOException | IllegalStateException e) {
                        clientGone.set(true);
                        emitter.complete();
                    }
                },
                error -> {
                    if (clientGone.get()) {
                        emitter.complete();
                    } else {
                        emitter.completeWithError(error);
                    }
                });

        Runnable shutdown = () -> {
            clientGone.set(true);
            stream.close();
        };
        emitter.onCompletion(shutdown);
        emitter.onTimeout(() -> {
            log.warn("Kimi response SSE connection timed out");
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("Kimi response SSE connection error", e);
            emitter.complete();
        });
        return emitter;
    }

    /**
     * 创建一次模型响应（流式），在服务端聚合为完整 Response 后返回。
     * 以 {@code response.completed / incomplete / failed} 事件携带的 {@code response} 对象为准；
     * 若流异常终止（如 error 事件）则抛出异常。
     *
     * @param request 创建请求（model / input 必填）
     * @return 完整的 Response 对象
     */
    public MoonshotResponse createStreaming(MoonshotResponseCreateRequest request) {
        validate(request);
        MoonshotResponse[] holder = new MoonshotResponse[1];
        Throwable[] failure = new Throwable[1];
        EventStream stream = createStream(request, event -> {
            if (event.getResponse() != null && event.isTerminal()) {
                holder[0] = event.getResponse();
            } else if (MoonshotResponseStreamEvent.TYPE_ERROR.equals(event.getType())) {
                failure[0] = new IllegalStateException("Response stream error: " + event.getError());
            }
        }, error -> failure[0] = error);
        try {
            stream.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Kimi response stream", e);
        }
        if (failure[0] != null) {
            throw failure[0] instanceof RuntimeException runtimeException
                    ? runtimeException
                    : new IllegalStateException("Kimi response stream failed", failure[0]);
        }
        if (holder[0] == null) {
            throw new IllegalStateException("Kimi response stream ended without a terminal response event");
        }
        return holder[0];
    }

    // ────────────────────────────── 校验与解析 ──────────────────────────────

    /**
     * 按官方文档约束校验请求参数。
     * https://platform.kimi.com/docs/api/responses
     */
    static void validate(MoonshotResponseCreateRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getModel(), "model must not be blank");

        Object input = request.getInput();
        Assert.notNull(input, "input must not be null");
        if (input instanceof String text) {
            Assert.hasText(text, "input must not be blank");
        } else if (input instanceof List<?> items) {
            Assert.notEmpty(items, "input must not be empty");
            for (Object item : items) {
                Assert.isTrue(item instanceof Map<?, ?>, "input items must be JSON objects");
                Object type = ((Map<?, ?>) item).get("type");
                // 省略 type 时官方按 message 处理
                Assert.isTrue(type == null || (type instanceof String
                        && MoonshotResponseCreateRequest.INPUT_TYPES.contains(type)),
                        "input item type must be one of " + MoonshotResponseCreateRequest.INPUT_TYPES + ", got: " + type);
            }
        } else {
            throw new IllegalArgumentException("input must be a string or a list of input items");
        }

        if (request.getMaxOutputTokens() != null) {
            Assert.isTrue(request.getMaxOutputTokens() >= 1
                    && request.getMaxOutputTokens() <= MoonshotResponseCreateRequest.MAX_OUTPUT_TOKENS_LIMIT,
                    "max_output_tokens must be between 1 and " + MoonshotResponseCreateRequest.MAX_OUTPUT_TOKENS_LIMIT);
        }
        if (StringUtils.hasText(request.getToolChoice())) {
            Assert.isTrue(MoonshotResponseCreateRequest.TOOL_CHOICES.contains(request.getToolChoice()),
                    "tool_choice must be one of " + MoonshotResponseCreateRequest.TOOL_CHOICES);
        }
        if (request.getTools() != null) {
            int webSearchCount = 0;
            for (Map<String, Object> tool : request.getTools()) {
                Assert.notNull(tool, "tools must not contain null");
                Object type = tool.get("type");
                Assert.isTrue(type instanceof String && MoonshotResponseCreateRequest.TOOL_TYPES.contains(type),
                        "tools type must be one of " + MoonshotResponseCreateRequest.TOOL_TYPES + ", got: " + type);
                if (MoonshotResponseCreateRequest.TOOL_TYPE_WEB_SEARCH.equals(type)) {
                    webSearchCount++;
                }
            }
            Assert.isTrue(webSearchCount <= 1, "at most one web_search tool is allowed per request");
        }
        if (request.getInclude() != null) {
            for (String include : request.getInclude()) {
                Assert.isTrue(MoonshotResponseCreateRequest.INCLUDES.contains(include),
                        "include must be one of " + MoonshotResponseCreateRequest.INCLUDES + ", got: " + include);
            }
        }
        if (request.getReasoning() != null && StringUtils.hasText(request.getReasoning().getEffort())) {
            Assert.isTrue(MoonshotResponseCreateRequest.REASONING_EFFORTS.contains(request.getReasoning().getEffort()),
                    "reasoning.effort must be one of " + MoonshotResponseCreateRequest.REASONING_EFFORTS);
        }
        if (request.getText() != null && request.getText().getFormat() != null
                && StringUtils.hasText(request.getText().getFormat().getType())) {
            Assert.isTrue(MoonshotResponseCreateRequest.TEXT_FORMATS.contains(request.getText().getFormat().getType()),
                    "text.format.type must be one of " + MoonshotResponseCreateRequest.TEXT_FORMATS);
            if (request.getText().getFormat().getSchema() == null) {
                throw new IllegalArgumentException("text.format.schema is required for json_schema");
            }
        }
        if (request.getPromptCacheOptions() != null) {
            Assert.isTrue(MoonshotResponseCreateRequest.PROMPT_CACHE_MODE_IMPLICIT.equals(request.getPromptCacheOptions().getMode()),
                    "prompt_cache_options.mode must be implicit");
            Assert.isTrue(request.getPromptCacheOptions().getTtl() == null
                    || MoonshotResponseCreateRequest.PROMPT_CACHE_TTLS.contains(request.getPromptCacheOptions().getTtl()),
                    "prompt_cache_options.ttl must be one of " + MoonshotResponseCreateRequest.PROMPT_CACHE_TTLS);
        }
    }

    private <T> T parse(String raw, Class<T> type, String what) {
        try {
            return objectMapper.readValue(raw, type);
        } catch (Exception e) {
            log.error("Failed to parse Kimi {}: {}", what, raw, e);
            throw new IllegalStateException("Failed to parse Kimi " + what, e);
        }
    }

    private void readSseStream(ClientHttpResponse response, EventStream stream, Consumer<String> onData)
            throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            StringBuilder data = new StringBuilder();
            while (!stream.closed && (line = reader.readLine()) != null) {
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
                if (line.startsWith(SSE_DATA_PREFIX)) {
                    data.append(line.substring(SSE_DATA_PREFIX.length()).trim());
                }
            }
            if (!stream.closed && data.length() > 0) {
                onData.accept(data.toString());
            }
        }
    }

    /**
     * 事件流订阅句柄：可等待连接建立、可等待结束、可主动关闭以释放底层连接。
     */
    public static final class EventStream implements AutoCloseable {

        private volatile Thread thread;

        private final CountDownLatch connected = new CountDownLatch(1);

        private volatile ClientHttpResponse response;

        private volatile boolean closed;

        private EventStream() {
        }

        /**
         * 等待与服务端建立 HTTP 连接（响应头已返回）。
         */
        public boolean awaitConnected(long timeout, TimeUnit unit) throws InterruptedException {
            return connected.await(timeout, unit);
        }

        /**
         * 等待流结束（服务端关闭连接、读到终止事件或出错）。
         */
        public void await() throws InterruptedException {
            Thread current = thread;
            if (current != null) {
                current.join();
            }
        }

        public boolean isClosed() {
            return closed;
        }

        /**
         * 主动关闭：释放底层 HTTP 连接并停止读取；不触发 onError。
         */
        @Override
        public void close() {
            closed = true;
            ClientHttpResponse current = response;
            if (current != null) {
                try {
                    current.close();
                } catch (Exception e) {
                    log.debug("Error closing Kimi response stream", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }
    }
}
