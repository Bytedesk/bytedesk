/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import lombok.extern.slf4j.Slf4j;

/**
 * 百炼扩展接口共用的 SSE 转发（规划 §3.4.1）。
 *
 * <p>两种上游协议在 SSE 层的差异：</p>
 * <ul>
 * <li><b>DashScope 原生</b>：每条 {@code data:} 为完整 JSON，没有 {@code [DONE]} 哨兵，以 EOF 结束；</li>
 * <li><b>OpenAI 兼容</b>：标准 SSE，最后一条为 {@code data: [DONE]}。</li>
 * </ul>
 *
 * <p>用法：{@code handle = start(...)} 发起请求，{@code handle.awaitConnected(timeout)} 等待上游响应头。
 * 若上游在首字节前返回 4xx/5xx，{@code awaitConnected} 返回 false 且 {@code handle.upstreamError()} 非空，
 * Controller 据此返回正常 HTTP 错误；否则把 {@code handle.emitter()} 交给 Spring MVC 异步写出。
 * 下游断开 / 超时 / 上游出错时自动关闭上游连接。首版不做服务端聚合（规划 D4）。</p>
 */
@Slf4j
public final class AliyunSseSupport {

    private static final String SSE_DATA_PREFIX = "data:";

    private static final String SSE_EVENT_PREFIX = "event:";

    private static final String SSE_ID_PREFIX = "id:";

    private static final String SSE_COMMENT_PREFIX = ":";

    private static final String DONE_SENTINEL = "[DONE]";

    /** 单个 SSE data 事件的最大字节数（防止异常上游撑爆内存）。 */
    private static final long MAX_EVENT_BYTES = 8L * 1024 * 1024;

    /** 等待上游响应头的默认时长。 */
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(30);

    private AliyunSseSupport() {
    }

    /** SSE 协议变体。 */
    public enum Variant {
        DASHSCOPE, OPENAI
    }

    /** 上游在流式响应首字节前返回非 2xx。 */
    public static final class UpstreamStatusException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final HttpStatusCode status;

        private final String body;

        UpstreamStatusException(HttpStatusCode status, String body) {
            super("Upstream returned " + status + " before streaming: " + body);
            this.status = status;
            this.body = body;
        }

        public HttpStatusCode status() {
            return status;
        }

        public String body() {
            return body;
        }
    }

    /**
     * 流句柄：持有 emitter 与上游响应，可等待连接建立、可主动关闭。
     */
    public static final class StreamHandle implements AutoCloseable {

        private final SseEmitter emitter;

        private final AtomicBoolean clientGone = new AtomicBoolean(false);

        private final CountDownLatch connected = new CountDownLatch(1);

        private volatile Thread thread;

        private volatile ClientHttpResponse response;

        private volatile boolean closed;

        private volatile Exception upstreamError;

        private volatile Consumer<String> observer;

        private final CountDownLatch finished = new CountDownLatch(1);

        private volatile boolean completedNormally;

        private StreamHandle(long timeoutMillis) {
            this.emitter = new SseEmitter(timeoutMillis);
        }

        public SseEmitter emitter() {
            return emitter;
        }

        /**
         * 观察每个转发给客户端的 SSE 事件（形如 {@code data:...}），仅用于测试与诊断，不影响转发。
         */
        public StreamHandle observe(Consumer<String> observer) {
            this.observer = observer;
            return this;
        }

        /** 等待流结束（正常 EOF / [DONE] / 错误 / 关闭）。 */
        public boolean awaitFinished(Duration timeout) throws InterruptedException {
            return finished.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }

        /** 流是否以正常方式结束（读到 EOF 或终止哨兵）。 */
        public boolean isCompletedNormally() {
            return completedNormally;
        }

        /**
         * 等待上游响应头。返回 false 表示上游在首字节前出错（见 {@link #upstreamError()}）。
         */
        public boolean awaitConnected(Duration timeout) throws InterruptedException {
            return connected.await(timeout.toMillis(), TimeUnit.MILLISECONDS) && upstreamError == null;
        }

        /** 上游首字节前的错误（连接被拒绝、4xx/5xx），为空表示流正常建立。 */
        public Exception upstreamError() {
            return upstreamError;
        }

        @Override
        public void close() {
            closed = true;
            finished.countDown();
            ClientHttpResponse current = response;
            if (current != null) {
                try {
                    current.close();
                } catch (Exception e) {
                    log.debug("Error closing Aliyun SSE stream", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }
    }

    /**
     * 发起流式请求。调用方应随后 {@link StreamHandle#awaitConnected(Duration)}。
     *
     * @param restClient    已配置鉴权的 RestClient（baseUrl 已规范化）
     * @param path          资源路径（相对 baseUrl），"/a/b" 与 "a/b" 均可
     * @param body          已序列化的 JSON 请求体
     * @param variant       协议变体
     * @param extraHeaders  额外请求头（可空）
     * @param timeoutMillis SseEmitter 超时毫秒，0 表示不超时
     */
    public static StreamHandle start(
            RestClient restClient,
            String path,
            String body,
            Variant variant,
            HttpHeaders extraHeaders,
            long timeoutMillis) {
        return start(restClient, path, body, variant, extraHeaders, timeoutMillis, null);
    }

    /**
     * 同上，但可预先注册事件观察者（避免与读取线程竞态；用于测试与诊断）。
     */
    public static StreamHandle start(
            RestClient restClient,
            String path,
            String body,
            Variant variant,
            HttpHeaders extraHeaders,
            long timeoutMillis,
            Consumer<String> observer) {
        StreamHandle handle = new StreamHandle(timeoutMillis);
        handle.observer = observer;
        SseEmitter emitter = handle.emitter;

        Thread thread = Thread.startVirtualThread(() -> {
            try {
                restClient.post()
                        .uri(uriBuilder -> uriBuilder.pathSegment(splitPath(path)).build())
                        .headers(headers -> {
                            headers.set(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE);
                            if (extraHeaders != null) {
                                headers.addAll(extraHeaders);
                            }
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .exchange((httpRequest, httpResponse) -> {
                            handle.response = httpResponse;
                            try {
                                if (handle.closed) {
                                    httpResponse.close();
                                    return null;
                                }
                                if (httpResponse.getStatusCode().isError()) {
                                    String errorBody = readErrorBody(httpResponse);
                                    handle.upstreamError = new UpstreamStatusException(httpResponse.getStatusCode(), errorBody);
                                    httpResponse.close();
                                    return null;
                                }
                            } finally {
                                handle.connected.countDown();
                            }
                            readAndForward(httpResponse, variant, handle);
                            return null;
                        });
            } catch (Exception e) {
                handle.upstreamError = e;
                handle.connected.countDown();
                if (handle.closed || handle.clientGone.get()) {
                    log.debug("Aliyun SSE stream closed before connect");
                    return;
                }
                log.error("Error reading Aliyun SSE stream", e);
                completeWithError(handle, e);
            }
        });
        handle.thread = thread;

        emitter.onCompletion(() -> {
            handle.clientGone.set(true);
            handle.close();
        });
        emitter.onTimeout(() -> {
            log.warn("Aliyun SSE connection timed out");
            handle.clientGone.set(true);
            handle.close();
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("Aliyun SSE connection error", e);
            handle.clientGone.set(true);
            handle.close();
        });
        return handle;
    }

    /** 等待上游响应头，使用默认超时。 */
    public static boolean awaitConnected(StreamHandle handle) {
        try {
            return handle.awaitConnected(DEFAULT_CONNECT_TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            handle.close();
            return false;
        }
    }

    // ==================== 内部实现 ====================

    private static String[] splitPath(String path) {
        String trimmed = path.startsWith("/") ? path.substring(1) : path;
        return trimmed.split("/");
    }

    private static String readErrorBody(ClientHttpResponse response) {
        try {
            return new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "<unreadable>";
        }
    }

    private static void completeWithError(StreamHandle handle, Throwable error) {
        handle.finished.countDown();
        if (handle.clientGone.get()) {
            handle.emitter.complete();
            return;
        }
        try {
            String message = error.getMessage() == null ? "upstream error" : error.getMessage();
            handle.emitter.send(SseEmitter.event().name("error").data(message));
        } catch (IOException | IllegalStateException e) {
            log.debug("Failed to send SSE error event", e);
        }
        handle.emitter.complete();
    }

    /**
     * 逐行读取上游 SSE，按事件边界（空行）切分，每个事件以一条 {@code data} 透传；{@code event:} 字段
     * 原样保留。读到 {@code [DONE]}（OpenAI 变体）或 EOF 时结束并 complete emitter。
     */
    private static void readAndForward(ClientHttpResponse response, Variant variant, StreamHandle handle) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            SseEvent pending = null;
            while (!handle.closed && (line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (pending != null) {
                        boolean terminal = forward(pending, variant, handle);
                        pending = null;
                        if (terminal) {
                            return;
                        }
                    }
                    continue;
                }
                if (line.startsWith(SSE_COMMENT_PREFIX)) {
                    continue;
                }
                if (line.startsWith(SSE_DATA_PREFIX)) {
                    String data = line.substring(SSE_DATA_PREFIX.length());
                    if (data.startsWith(" ")) {
                        data = data.substring(1);
                    }
                    pending = pending == null ? new SseEvent() : pending;
                    if (pending.dataLength() > 0) {
                        pending.appendData("\n");
                    }
                    pending.appendData(data);
                    if (pending.dataLength() > MAX_EVENT_BYTES) {
                        throw new IOException("SSE event exceeds " + MAX_EVENT_BYTES + " bytes");
                    }
                    continue;
                }
                if (line.startsWith(SSE_EVENT_PREFIX)) {
                    pending = pending == null ? new SseEvent() : pending;
                    pending.event = line.substring(SSE_EVENT_PREFIX.length()).trim();
                    continue;
                }
                if (line.startsWith(SSE_ID_PREFIX)) {
                    pending = pending == null ? new SseEvent() : pending;
                    pending.id = line.substring(SSE_ID_PREFIX.length()).trim();
                    continue;
                }
            }
            if (!handle.closed && pending != null) {
                forward(pending, variant, handle);
            }
            if (!handle.closed && !handle.clientGone.get()) {
                handle.completedNormally = true;
                handle.emitter.complete();
            }
            handle.finished.countDown();
        } catch (IOException e) {
            if (handle.closed || handle.clientGone.get()) {
                log.debug("Aliyun SSE stream closed during read");
                return;
            }
            log.warn("Aliyun SSE stream read failed", e);
            completeWithError(handle, e);
        }
    }

    /** 转发一个事件；返回 true 表示该事件为终止哨兵，调用方应停止读取。 */
    private static boolean forward(SseEvent event, Variant variant, StreamHandle handle) throws IOException {
        if (handle.clientGone.get()) {
            return true;
        }
        String data = event.data();
        if (variant == Variant.OPENAI && DONE_SENTINEL.equals(data.trim())) {
            notifyObserver(handle, DONE_SENTINEL);
            handle.emitter.send(SseEmitter.event().data(DONE_SENTINEL));
            handle.completedNormally = true;
            handle.emitter.complete();
            handle.finished.countDown();
            return true;
        }
        SseEmitter.SseEventBuilder builder = SseEmitter.event();
        if (StringUtils.hasText(event.event)) {
            builder.name(event.event);
        }
        if (StringUtils.hasText(event.id)) {
            builder.id(event.id);
        }
        builder.data(data);
        notifyObserver(handle, data);
        handle.emitter.send(builder);
        return false;
    }

    private static void notifyObserver(StreamHandle handle, String data) {
        Consumer<String> observer = handle.observer;
        if (observer != null) {
            try {
                observer.accept(data);
            } catch (RuntimeException e) {
                log.debug("SSE observer failed", e);
            }
        }
    }

    private static final class SseEvent {

        private String event;

        private String id;

        private final StringBuilder data = new StringBuilder();

        void appendData(String value) {
            data.append(value);
        }

        int dataLength() {
            return data.length();
        }

        String data() {
            return data.toString();
        }
    }
}
