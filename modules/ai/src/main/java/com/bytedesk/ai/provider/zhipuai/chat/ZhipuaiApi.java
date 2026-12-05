/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.chat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

/**
 * 智谱 对话补全 HTTP 客户端（替代 z-ai-sdk {@code ZhipuAiClient.chat()}）。
 *
 * <p>
 * 规划 2026-12-02 P0：z-ai-sdk 的模型与官方 REST 契约不一致且 SDK 将被逐步替代删除，
 * 这里按 {@code moonshot/api/MoonshotApi} 的模式直接用 {@code RestClient} 调用开放平台：
 * </p>
 * <pre>
 * POST {base-url}/chat/completions          同步 / 流式（SSE，data: [DONE] 结尾）
 * POST {base-url}/async/chat/completions    异步创建 → {id, task_status}
 * GET  {base-url}/async-result/{id}         查询异步结果（task_status: PROCESSING/SUCCESS/FAIL）
 * Authorization: Bearer {api-key}
 * </pre>
 * base-url 经 {@link ZhipuaiUrlUtils#normalizeBaseUrl} 规范化为形如
 * {@code https://open.bigmodel.cn/api/paas/v4/}。
 * </p>
 * <p>
 * 不是 Spring Bean：由 {@code ZhipuaiConfig} / {@code ZhipuaiService} 按 provider 的 baseUrl / apiKey
 * 动态构建（与 {@code SpringAIDeepseekService} 构建 {@code DeepSeekApi} 同模式）。
 * </p>
 */
@Slf4j
public class ZhipuaiApi {

    public static final String DEFAULT_BASE_URL = "https://open.bigmodel.cn/api/paas/v4";

    static final String CHAT_COMPLETIONS_PATH = "/chat/completions";

    static final String ASYNC_CHAT_COMPLETIONS_PATH = "/async/chat/completions";

    static final String ASYNC_RESULT_PATH = "/async-result/{id}";

    static final String SSE_DONE = "[DONE]";

    /**
     * 4xx 为非瞬态（不重试），其它为瞬态（可重试）。
     * Spring AI 侧常量类型为 {@code ResponseErrorHandler}，与 {@code RestClient} 的函数式签名不兼容，故内联。
     */
    private static final RestClient.ResponseSpec.ErrorHandler RESPONSE_ERROR_HANDLER = (request, response) -> {
        org.springframework.http.HttpStatusCode statusCode = response.getStatusCode();
        if (!statusCode.isError()) {
            return;
        }
        String body = org.springframework.util.StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8);
        String message = "%s - %s".formatted(statusCode.value(), body);
        if (statusCode.is4xxClientError()) {
            throw new org.springframework.ai.retry.NonTransientAiException(message);
        }
        throw new org.springframework.ai.retry.TransientAiException(message);
    };

    private final RestClient restClient;

    private final ObjectMapper objectMapper;

    private final Consumer<Thread> cancelRequest;

    @Getter
    private final String baseUrl;

    private ZhipuaiApi(String baseUrl, String apiKey, RestClient.Builder restClientBuilder, ObjectMapper mapper,
            Consumer<Thread> cancelRequest) {
        this.baseUrl = ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl);
        this.objectMapper = mapper;
        this.cancelRequest = cancelRequest;
        this.restClient = restClientBuilder.clone()
                .baseUrl(this.baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultStatusHandler(status -> status != null && status.isError(), RESPONSE_ERROR_HANDLER)
                .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * 同步对话补全。请求中 {@code stream} 须为 false / 缺省。
     */
    public ZhipuaiChatCompletion chatCompletion(ZhipuaiChatCompletionRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.isTrue(!Boolean.TRUE.equals(request.stream()), "Request must set stream to false");
        return requireSuccess(restClient.post()
                .uri(CHAT_COMPLETIONS_PATH)
                .body(request)
                .retrieve()
                .body(ZhipuaiChatCompletion.class));
    }

    /**
     * 流式对话补全。请求中 {@code stream} 须为 true；逐片回调，读到 {@code data: [DONE]} 结束。
     *
     * @param request 请求
     * @param onChunk 每个流式分片
     * @param onError 异常回调
     * @return 流句柄，可主动关闭以释放上游连接
     */
    public ChatStream chatCompletionStream(ZhipuaiChatCompletionRequest request,
            Consumer<ZhipuaiChatCompletion> onChunk, Consumer<Throwable> onError) {
        return chatCompletionStream(request, onChunk, onError, null);
    }

    /**
     * 同上，额外接收 {@code onComplete}：读到 {@code [DONE]} / 上游正常关闭后回调。
     */
    public ChatStream chatCompletionStream(ZhipuaiChatCompletionRequest request,
            Consumer<ZhipuaiChatCompletion> onChunk, Consumer<Throwable> onError, Runnable onComplete) {
        Assert.notNull(request, "request must not be null");
        Assert.isTrue(Boolean.TRUE.equals(request.stream()), "Request must set stream to true");
        Assert.notNull(onChunk, "onChunk must not be null");
        ChatStream stream = new ChatStream(cancelRequest);
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                String body = objectMapper.writeValueAsString(request);
                restClient.post()
                        .uri(CHAT_COMPLETIONS_PATH)
                        .header(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                        .body(body)
                        .exchange((httpRequest, httpResponse) -> {
                            stream.setResponse(httpResponse);
                            try {
                                if (stream.closed) {
                                    return null;
                                }
                                if (httpResponse.getStatusCode().isError()) {
                                    String errorBody = new String(httpResponse.getBody().readAllBytes(),
                                            StandardCharsets.UTF_8);
                                    throw new IllegalStateException("ZhipuAI stream failed with status "
                                            + httpResponse.getStatusCode() + ": " + errorBody);
                                }
                                readSse(httpResponse, stream, data -> {
                                    ZhipuaiChatCompletion chunk = readValue(data, ZhipuaiChatCompletion.class,
                                            "stream chunk");
                                    onChunk.accept(requireSuccess(chunk));
                                });
                                if (!stream.closed && onComplete != null) {
                                    onComplete.run();
                                }
                            } finally {
                                stream.connected.countDown();
                            }
                            return null;
                        });
            } catch (Exception e) {
                if (stream.closed) {
                    log.debug("ZhipuAI stream closed");
                    return;
                }
                log.error("Error reading ZhipuAI stream", e);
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
     * 流式对话补全，以 {@code Flux<String>} 返回每个分片的文本 / 推理内容（兼容旧 {@code chatStream} 用法）。
     */
    public Flux<String> chatCompletionStreamFlux(ZhipuaiChatCompletionRequest request) {
        return Flux.create(sink -> {
            ChatStream stream = chatCompletionStream(request,
                    chunk -> {
                        String text = chunk.firstText();
                        String reasoning = firstReasoning(chunk);
                        if (text != null && !text.isEmpty()) {
                            sink.next(text);
                        } else if (reasoning != null && !reasoning.isEmpty()) {
                            sink.next(reasoning);
                        }
                    },
                    sink::error,
                    sink::complete);
            sink.onCancel(stream::close);
            sink.onDispose(() -> {
                if (!stream.isClosed()) {
                    stream.close();
                }
            });
        });
    }

    /**
     * 创建异步对话补全任务。
     */
    public ZhipuaiChatCompletion createAsyncChatCompletion(ZhipuaiChatCompletionRequest request) {
        Assert.notNull(request, "request must not be null");
        return requireSuccess(restClient.post()
                .uri(ASYNC_CHAT_COMPLETIONS_PATH)
                .body(request)
                .retrieve()
                .body(ZhipuaiChatCompletion.class));
    }

    /**
     * 查询异步结果。{@code task_status} 为 {@code PROCESSING / SUCCESS / FAIL}。
     */
    public ZhipuaiChatCompletion retrieveAsyncResult(String taskId) {
        Assert.hasText(taskId, "taskId must not be blank");
        return requireSuccess(restClient.get()
                .uri(ASYNC_RESULT_PATH, taskId)
                .retrieve()
                .body(ZhipuaiChatCompletion.class));
    }

    private static ZhipuaiChatCompletion requireSuccess(ZhipuaiChatCompletion response) {
        if (response == null) {
            throw new IllegalStateException("ZhipuAI returned an empty response");
        }
        if (response.isError()) {
            throw new IllegalStateException("ZhipuAI returned an error: " + response.error().describe());
        }
        return response;
    }

    /**
     * 流句柄。
     */
    public static final class ChatStream implements AutoCloseable {

        private volatile Thread thread;

        private volatile ClientHttpResponse response;

        private volatile boolean closed;

        private final Consumer<Thread> cancelRequest;

        private final java.util.concurrent.CountDownLatch connected = new java.util.concurrent.CountDownLatch(1);

        private ChatStream(Consumer<Thread> cancelRequest) {
            this.cancelRequest = cancelRequest;
        }

        public boolean awaitConnected(long timeout, java.util.concurrent.TimeUnit unit) throws InterruptedException {
            return connected.await(timeout, unit);
        }

        public boolean isClosed() {
            return closed;
        }

        public void await() throws InterruptedException {
            Thread current = thread;
            if (current != null) {
                current.join();
            }
        }

        private synchronized void setResponse(ClientHttpResponse response) {
            this.response = response;
            connected.countDown();
            if (closed) {
                response.close();
            }
        }

        @Override
        public void close() {
            ClientHttpResponse current;
            Thread currentThread;
            synchronized (this) {
                closed = true;
                current = response;
                currentThread = thread;
            }
            if (currentThread != null && currentThread != Thread.currentThread()) {
                currentThread.interrupt();
                cancelRequest.accept(currentThread);
            }
            if (current != null) {
                try {
                    current.close();
                } catch (Exception e) {
                    log.debug("Error closing ZhipuAI stream", e);
                }
            }
        }
    }

    private static String firstReasoning(ZhipuaiChatCompletion chunk) {
        if (chunk.choices() == null || chunk.choices().isEmpty()) {
            return null;
        }
        ZhipuaiChatCompletion.Choice choice = chunk.choices().get(0);
        if (choice.delta() != null && choice.delta().reasoningContent() != null) {
            return choice.delta().reasoningContent();
        }
        if (choice.message() != null && choice.message().reasoningContent() != null) {
            return choice.message().reasoningContent();
        }
        return null;
    }

    private void readSse(ClientHttpResponse response, ChatStream stream, Consumer<String> onData) throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            StringBuilder data = new StringBuilder();
            while (!stream.closed && (line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (data.length() > 0) {
                        if (SSE_DONE.contentEquals(data)) {
                            return;
                        }
                        onData.accept(data.toString());
                        data.setLength(0);
                    }
                    continue;
                }
                if (line.startsWith(":")) {
                    continue;
                }
                if (line.startsWith("data:")) {
                    String payload = line.substring("data:".length());
                    if (payload.startsWith(" ")) {
                        payload = payload.substring(1);
                    }
                    if (data.length() > 0) {
                        data.append('\n');
                    }
                    data.append(payload);
                }
            }
            if (!stream.closed && data.length() > 0) {
                if (SSE_DONE.contentEquals(data)) {
                    return;
                }
                onData.accept(data.toString());
            }
            if (!stream.closed) {
                throw new IOException("ZhipuAI stream ended before [DONE]");
            }
        }
    }

    private <T> T readValue(String json, Class<T> type, String what) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse ZhipuAI " + what + ": " + json, e);
        }
    }

    public static class Builder {

        private String baseUrl = DEFAULT_BASE_URL;

        private String apiKey;

        private RestClient.Builder restClientBuilder = RestClient.builder();

        private ObjectMapper objectMapper = new ObjectMapper();

        private Consumer<Thread> cancelRequest = thread -> { };

        public Builder baseUrl(String baseUrl) {
            Assert.hasText(baseUrl, "baseUrl cannot be null or empty");
            this.baseUrl = baseUrl;
            return this;
        }

        public Builder apiKey(String apiKey) {
            Assert.notNull(apiKey, "apiKey cannot be null");
            this.apiKey = apiKey;
            return this;
        }

        public Builder restClientBuilder(RestClient.Builder restClientBuilder) {
            Assert.notNull(restClientBuilder, "restClientBuilder cannot be null");
            this.restClientBuilder = restClientBuilder;
            return this;
        }

        public Builder objectMapper(ObjectMapper objectMapper) {
            Assert.notNull(objectMapper, "objectMapper cannot be null");
            this.objectMapper = objectMapper;
            return this;
        }

        public Builder cancelRequest(Consumer<Thread> cancelRequest) {
            Assert.notNull(cancelRequest, "cancelRequest cannot be null");
            this.cancelRequest = cancelRequest;
            return this;
        }

        public ZhipuaiApi build() {
            Assert.hasText(apiKey, "apiKey cannot be empty");
            return new ZhipuaiApi(baseUrl, apiKey, restClientBuilder, objectMapper, cancelRequest);
        }
    }
}
