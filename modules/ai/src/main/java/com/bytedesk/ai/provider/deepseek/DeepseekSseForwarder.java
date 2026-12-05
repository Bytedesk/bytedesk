/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek SSE 透传骨架，供 Responses / Messages 等流式接口共用。
 *
 * <p>
 * 与 zhipuai 的 {@code readSseStream} 不同，DeepSeek 的事件带有语义化的 {@code event:} 名称
 * （如 {@code response.output_text.delta}、{@code message_start}），且 Messages 流中可能出现
 * <b>无名</b> {@code data:{"error":...}} 帧，因此这里<b>原样转发</b>每一行（{@code event:} / {@code data:}），
 * 不做解析重组；仅按调用方给的终止事件名决定何时关闭上游连接。
 * </p>
 * <ul>
 * <li>保活注释行（以 {@code :} 开头）与空行：丢弃，不转发；</li>
 * <li>读到终止事件后主动关闭上游，避免等待服务端 FIN；</li>
 * <li>客户端断开 / 超时 / 出错时关闭上游连接；</li>
 * <li>上游在终止事件前关闭连接视为不完整，以 {@code onError} 通知。
 * </ul>
 */
@Slf4j
public final class DeepseekSseForwarder {

    private static final String SSE_EVENT_PREFIX = "event:";

    private static final String SSE_DATA_PREFIX = "data:";

    private static final String SSE_COMMENT_PREFIX = ":";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private DeepseekSseForwarder() {
    }

    /**
     * 流句柄：可等待连接建立、可等待结束、可主动关闭以释放底层连接。
     */
    public static final class EventStream implements AutoCloseable {

        private volatile Thread thread;

        private final CountDownLatch connected = new CountDownLatch(1);

        private volatile ClientHttpResponse response;

        private volatile boolean closed;

        private final AtomicBoolean terminal = new AtomicBoolean(false);

        private EventStream() {
        }

        public boolean awaitConnected(long timeout, TimeUnit unit) throws InterruptedException {
            return connected.await(timeout, unit);
        }

        public void await() throws InterruptedException {
            Thread current = thread;
            if (current != null) {
                current.join();
            }
        }

        /** 是否已读到终止事件 */
        public boolean isTerminal() {
            return terminal.get();
        }

        public boolean isClosed() {
            return closed;
        }

        @Override
        public void close() {
            closed = true;
            ClientHttpResponse current = response;
            if (current != null) {
                try {
                    current.close();
                } catch (Exception e) {
                    log.debug("Error closing DeepSeek response stream", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }
    }

    /**
     * 单条 SSE 事件（已按空行切分）。
     */
    @Getter
    public static final class SseEvent {

        private final String name;

        private final String data;

        public SseEvent(String name, String data) {
            this.name = name;
            this.data = data;
        }

        /** 是否为 Messages 流中可能出现的无名错误帧 */
        public boolean isUnnamedError() {
            if (name != null || data == null || !data.trim().startsWith("{")) {
                return false;
            }
            try {
                return MAPPER.readTree(data).has("error");
            } catch (Exception e) {
                return false;
            }
        }
    }

    /**
     * 流终止判定：按事件名或 data 中的 type 判断。
     */
    @FunctionalInterface
    public interface TerminalPredicate {

        /** 正常终止（上游完成响应，emitter 应 complete） */
        boolean isTerminal(SseEvent event);

        /**
         * 异常终止：上游以错误帧结束（如 Messages 的无名 {@code data:{"error":...}}），
         * emitter 应 completeWithError 而非静默完成。默认无异常终止。
         */
        default boolean isTerminalError(SseEvent event) {
            return false;
        }

        /** 按正常终止事件名判定 */
        static TerminalPredicate named(java.util.Set<String> names) {
            return event -> {
                String type = event.getName() != null ? event.getName() : typeOf(event.getData());
                return type != null && names.contains(type);
            };
        }

        /** 正常终止事件名 + 异常终止谓词 */
        static TerminalPredicate named(java.util.Set<String> names, java.util.function.Predicate<SseEvent> error) {
            return new TerminalPredicate() {
                @Override
                public boolean isTerminal(SseEvent event) {
                    String type = event.getName() != null ? event.getName() : typeOf(event.getData());
                    return type != null && names.contains(type);
                }

                @Override
                public boolean isTerminalError(SseEvent event) {
                    return error.test(event);
                }
            };
        }
    }

    /**
     * 以虚拟线程发起流式请求，逐事件回调。请求体由调用方传入的 {@code body} 给出（应为 JSON 字符串）。
     *
     * @param restClient    已配置鉴权的客户端
     * @param path          请求路径
     * @param body          JSON 请求体（应已包含 {@code "stream":true}）
     * @param extraHeaders  额外请求头，可 null
     * @param terminal      终止事件判定
     * @param onEvent       每条事件回调（透传原始 event 名与 data）
     * @param onError       异常回调（主动 close 不触发）
     * @return 流句柄
     */
    public static EventStream open(
            RestClient restClient,
            String path,
            String body,
            java.util.Map<String, String> extraHeaders,
            TerminalPredicate terminal,
            Consumer<SseEvent> onEvent,
            Consumer<Throwable> onError) {
        return open(restClient, path, body, extraHeaders, terminal, onEvent, onError, null, null);
    }

    /**
     * 同 {@link #open(RestClient, String, String, java.util.Map, TerminalPredicate, Consumer, Consumer)}，
     * 额外接收 {@code onTerminal}：读到终止事件、上游已关闭后回调（用于 {@link SseEmitter#complete()}）。
     */
    public static EventStream open(
            RestClient restClient,
            String path,
            String body,
            java.util.Map<String, String> extraHeaders,
            TerminalPredicate terminal,
            Consumer<SseEvent> onEvent,
            Consumer<Throwable> onError,
            Runnable onTerminal,
            Consumer<Throwable> onTerminalError) {

        EventStream stream = new EventStream();
        AtomicReference<Throwable> terminalError = new AtomicReference<>();
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                var request = restClient.post()
                        .uri(path)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .accept(org.springframework.http.MediaType.TEXT_EVENT_STREAM)
                        .body(body);
                if (extraHeaders != null) {
                    for (var entry : extraHeaders.entrySet()) {
                        request = request.header(entry.getKey(), entry.getValue());
                    }
                }
                request.exchange((httpRequest, httpResponse) -> {
                    stream.response = httpResponse;
                    try {
                        if (stream.closed) {
                            httpResponse.close();
                            return null;
                        }
                        if (httpResponse.getStatusCode().isError()) {
                            String errorBody = new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                            throw DeepseekRestClientFactory.toApiException(
                                    httpResponse.getStatusCode().value(), errorBody);
                        }
                        readSse(httpResponse, stream, terminal, onEvent, terminalError);
                    } finally {
                        stream.connected.countDown();
                    }
                    return null;
                });
                if (stream.terminal.get()) {
                    Throwable err = terminalError.get();
                    if (err != null) {
                        log.warn("DeepSeek SSE stream ended with an error frame: {}", err.getMessage());
                        if (onTerminalError != null) {
                            onTerminalError.accept(err);
                        } else if (onError != null) {
                            onError.accept(err);
                        }
                    } else if (onTerminal != null) {
                        onTerminal.run();
                    }
                }
            } catch (Exception e) {
                if (stream.closed) {
                    log.debug("DeepSeek SSE stream closed");
                    return;
                }
                log.error("Error reading DeepSeek SSE stream", e);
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
     * 把上游事件流转发为 Spring {@link SseEmitter}，便于浏览器 / 前端直接消费。
     * 每条事件以 {@code SseEmitter.event().name(event).data(data)} 写出，保留原始事件名；
     * 无名事件（如 Messages 的 {@code data:{"error":...}} 超时帧）仅写 data。
     * 客户端断开、超时或上游出错时自动关闭上游连接。
     *
     * @param timeoutMillis SseEmitter 超时毫秒数，0 表示不超时
     * @param onError       可选，上游出错时的附加回调（如记录日志）；emitter 本身已 completeWithError
     */
    public static SseEmitter toEmitter(
            RestClient restClient,
            String path,
            String body,
            java.util.Map<String, String> extraHeaders,
            TerminalPredicate terminal,
            long timeoutMillis,
            Consumer<Throwable> onError) {

        SseEmitter emitter = new SseEmitter(timeoutMillis);
        AtomicBoolean clientGone = new AtomicBoolean(false);

        EventStream stream = open(restClient, path, body, extraHeaders, terminal,
                event -> {
                    if (clientGone.get()) {
                        return;
                    }
                    try {
                        var builder = SseEmitter.event();
                        if (event.getName() != null) {
                            builder.name(event.getName());
                        }
                        emitter.send(builder.data(event.getData()));
                    } catch (IOException | IllegalStateException e) {
                        clientGone.set(true);
                        emitter.complete();
                    }
                },
                error -> {
                    if (onError != null) {
                        onError.accept(error);
                    }
                    if (clientGone.get()) {
                        emitter.complete();
                    } else {
                        emitter.completeWithError(error);
                    }
                },
                // 读到终止事件且上游已关闭：正常完成 emitter，避免客户端连接悬挂
                () -> {
                    if (!clientGone.get()) {
                        emitter.complete();
                    }
                },
                // 上游以错误帧结束（如 Messages 的无名 error 帧）：以错误完成，而非静默成功
                error -> {
                    if (onError != null) {
                        onError.accept(error);
                    }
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
            log.warn("DeepSeek SSE connection timed out");
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("DeepSeek SSE connection error", e);
            emitter.complete();
        });
        return emitter;
    }

    private static void readSse(ClientHttpResponse response, EventStream stream,
            TerminalPredicate terminal, Consumer<SseEvent> onEvent,
            AtomicReference<Throwable> terminalError) throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            String eventName = null;
            StringBuilder data = new StringBuilder();
            while (!stream.closed && (line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (data.length() > 0 || eventName != null) {
                        SseEvent event = new SseEvent(eventName, data.toString());
                        onEvent.accept(event);
                        if (terminal.isTerminalError(event)) {
                            terminalError.set(new DeepseekApiException(500, extractErrorMessage(event.getData()),
                                    "upstream_error", null));
                            stream.terminal.set(true);
                            stream.close();
                            return;
                        }
                        if (terminal.isTerminal(event)) {
                            stream.terminal.set(true);
                            stream.close();
                            return;
                        }
                    }
                    eventName = null;
                    data.setLength(0);
                    continue;
                }
                if (line.startsWith(SSE_COMMENT_PREFIX)) {
                    continue;
                }
                if (line.startsWith(SSE_EVENT_PREFIX)) {
                    eventName = line.substring(SSE_EVENT_PREFIX.length()).trim();
                } else if (line.startsWith(SSE_DATA_PREFIX)) {
                    data.append(line.substring(SSE_DATA_PREFIX.length()).trim());
                }
            }
            // 上游在终止事件前关闭：不完整
            if (!stream.closed && !stream.terminal.get()) {
                SseEvent last = new SseEvent(eventName, data.toString());
                if (data.length() > 0) {
                    onEvent.accept(last);
                    if (terminal.isTerminalError(last)) {
                        terminalError.set(new DeepseekApiException(500, extractErrorMessage(last.getData()),
                                "upstream_error", null));
                        stream.terminal.set(true);
                        return;
                    }
                    if (terminal.isTerminal(last)) {
                        stream.terminal.set(true);
                        return;
                    }
                }
                throw new IOException("Upstream closed before terminal event");
            }
        }
    }

    /** 从 Messages 的无名错误帧 {@code {"error":{"message":...}}} 提取 message */
    public static String extractErrorMessage(String data) {
        if (data == null || data.isBlank()) {
            return "Upstream ended the stream with an error frame";
        }
        try {
            JsonNode node = MAPPER.readTree(data);
            JsonNode message = node.path("error").path("message");
            return message.isMissingNode() || message.isNull() ? data : message.asText();
        } catch (Exception e) {
            return data;
        }
    }

    private static String typeOf(String data) {
        if (data == null || data.isBlank()) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(data);
            return node.hasNonNull("type") ? node.get("type").asText() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
