package com.bytedesk.ai.provider.zhipuai.zrag;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiZragUrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 问答 Agent 流式对话（基址 {@code /api/zrag}）
 * https://docs.bigmodel.cn/api-reference/agent-api/问答-agent-对话（流式）
 *
 * <p>
 * 基于 ReAct 推理引擎的 SSE 接口；直连 HTTP（{@code RestClient}），不使用 z-ai-sdk。
 * base-url 从 {@code spring.ai.zhipuai.base-url} 推导，经 {@link ZhipuaiZragUrlUtils#normalizeBaseUrl}
 * 规范化为形如 {@code https://open.bigmodel.cn/api/zrag/}；api-key 复用 {@code spring.ai.zhipuai.api-key}。
 * </p>
 * <pre>
 * POST {base-url}/agent/chat        SSE；续聊时传 Header X-Session-Id
 * Authorization: Bearer {api-key}
 * </pre>
 */
@Slf4j
@Service
public class ZhipuaiZragService {

    static final String CHAT_PATH = "agent/chat";

    static final String SESSION_HEADER = "X-Session-Id";

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    @Getter
    private final String baseUrl;

    public ZhipuaiZragService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.objectMapper = new ObjectMapper();
        this.baseUrl = ZhipuaiZragUrlUtils.normalizeBaseUrl(baseUrl);
        this.restClient = restClientBuilder.clone()
                .baseUrl(this.baseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                .build();
    }

    /** 是否已配置 API Key（未配置时接口不可用，不会抛出异常） */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    /**
     * 问答 Agent 流式对话。
     *
     * @param request         请求（messages / retrieval.know_ids 必填）
     * @param sessionHeaderId 续聊时的会话 ID（Header {@code X-Session-Id}），首次对话传 null
     * @param onEvent         每条 SSE 事件（已解析为 {@link ZhipuaiZragChatEvent}）
     * @param onError         异常回调（主动 close 不触发；{@code type=error} 事件也会回调）
     * @param onComplete      正常结束（读到 done）回调，可为 null
     * @return 流句柄，含上游返回的会话 ID，可主动关闭以释放上游连接
     */
    public EventStream chatStream(
            ZhipuaiZragChatRequest request,
            String sessionHeaderId,
            Consumer<ZhipuaiZragChatEvent> onEvent,
            Consumer<Throwable> onError,
            Runnable onComplete) {
        validate(request);
        Assert.notNull(onEvent, "onEvent must not be null");

        EventStream stream = new EventStream();
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                requireAvailable();
                String body = objectMapper.writeValueAsString(request);
                restClient.post()
                        .uri(uriBuilder -> uriBuilder.pathSegment(CHAT_PATH.split("/")).build())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                        .header(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .header(SESSION_HEADER, StringUtils.hasText(sessionHeaderId) ? sessionHeaderId : "")
                        .body(body)
                        .exchange((httpRequest, httpResponse) -> {
                            stream.response = httpResponse;
                            stream.sessionId = httpResponse.getHeaders().getFirst(SESSION_HEADER);
                            if (stream.closed) {
                                httpResponse.close();
                                stream.connected.countDown();
                                return null;
                            }
                            if (httpResponse.getStatusCode().isError()) {
                                String errorBody = new String(httpResponse.getBody().readAllBytes(),
                                        StandardCharsets.UTF_8);
                                stream.failureMessage = "ZhipuAI zrag stream failed with status "
                                        + httpResponse.getStatusCode() + ": " + errorBody;
                                httpResponse.close();
                                stream.connected.countDown();
                                throw new IllegalStateException(stream.failureMessage);
                            }
                            stream.connected.countDown();
                            readSse(httpResponse, stream, data -> {
                                ZhipuaiZragChatEvent event = parse(data);
                                if (ZhipuaiZragChatEvent.TYPE_DONE.equals(event.type())) {
                                    stream.messageId = event.messageId();
                                }
                                onEvent.accept(event);
                                if (event.isTerminal()) {
                                    stream.close();
                                }
                            });
                            if (!stream.closed && onComplete != null) {
                                onComplete.run();
                            }
                            return null;
                        });
            } catch (Exception e) {
                if (stream.closed) {
                    log.debug("ZhipuAI zrag stream closed");
                    return;
                }
                log.error("Error reading ZhipuAI zrag stream", e);
                stream.failureMessage = e.getMessage() != null ? e.getMessage() : e.toString();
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
     * 问答 Agent 流式对话并转发为 Spring {@link SseEmitter}。每条 SSE data 为智谱原始事件 JSON（透传）。
     * 本方法会先同步等待上游响应头（最多 {@value #CONNECT_TIMEOUT_SECONDS} 秒），以便把上游返回的
     * {@code X-Session-Id} 透传给客户端续聊；若上游在握手阶段失败，直接抛出异常而不会返回半开的流。
     * 客户端断开、超时或上游出错时自动关闭上游连接。
     *
     * @param request         请求（messages / retrieval.know_ids 必填）
     * @param sessionHeaderId 续聊时的会话 ID，首次对话传 null
     * @param timeoutMillis   SseEmitter 超时毫秒数，0 表示不超时
     * @return 携带 {@code X-Session-Id}（若有）与 SseEmitter 的结果
     */
    public EmitterResult chatStreamToEmitter(ZhipuaiZragChatRequest request, String sessionHeaderId, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        AtomicBoolean clientGone = new AtomicBoolean(false);

        EventStream stream = chatStream(
                request,
                sessionHeaderId,
                event -> {
                    if (clientGone.get()) {
                        return;
                    }
                    try {
                        emitter.send(SseEmitter.event().data(event));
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
                },
                emitter::complete);

        // 等上游响应头返回后才能把 X-Session-Id 透传给客户端
        try {
            if (!stream.awaitConnected(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                stream.close();
                throw new IllegalStateException("Timed out connecting to ZhipuAI zrag upstream");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            stream.close();
            throw new IllegalStateException("Interrupted while connecting to ZhipuAI zrag upstream", e);
        }
        if (StringUtils.hasText(stream.getFailureMessage())) {
            throw new IllegalStateException(stream.getFailureMessage());
        }

        emitter.onCompletion(() -> {
            clientGone.set(true);
            stream.close();
        });
        emitter.onTimeout(() -> {
            log.warn("ZhipuAI zrag SSE connection timed out");
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("ZhipuAI zrag SSE connection error", e);
            emitter.complete();
        });
        return new EmitterResult(emitter, stream.getSessionId());
    }

    /** {@link #chatStreamToEmitter} 的返回值：SseEmitter + 上游会话 ID（可能为 null） */
    public record EmitterResult(SseEmitter emitter, String sessionId) {
    }

    /** 等待上游响应头的最长时间（秒） */
    static final long CONNECT_TIMEOUT_SECONDS = 30;

    /**
     * 问答 Agent 流式对话，在服务端聚合所有 {@code answer} 事件文本后返回。
     * 若流异常终止（error 事件 / 连接失败）则抛出异常。
     */
    public Result chatStreaming(ZhipuaiZragChatRequest request, String sessionHeaderId) {
        StringBuilder text = new StringBuilder();
        AtomicReference<String> sessionId = new AtomicReference<>();
        Throwable[] failure = new Throwable[1];
        EventStream stream = chatStream(request, sessionHeaderId,
                event -> {
                    if (ZhipuaiZragChatEvent.TYPE_ANSWER.equals(event.type()) && event.dataAsText() != null) {
                        text.append(event.dataAsText());
                    }
                    if (ZhipuaiZragChatEvent.TYPE_SESSION_CREATED.equals(event.type())) {
                        sessionId.set(event.sessionId());
                    }
                    if (event.isError()) {
                        Object data = event.data();
                        failure[0] = new IllegalStateException("ZhipuAI zrag stream error: " + data);
                    }
                },
                error -> failure[0] = error,
                null);
        try {
            stream.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for ZhipuAI zrag stream", e);
        }
        if (failure[0] != null) {
            throw failure[0] instanceof RuntimeException runtimeException
                    ? runtimeException
                    : new IllegalStateException("ZhipuAI zrag stream failed", failure[0]);
        }
        String resolvedSessionId = sessionId.get() != null ? sessionId.get() : stream.getSessionId();
        return new Result(text.toString(), resolvedSessionId, stream.getMessageId());
    }

    /** 聚合结果：回答文本 + 会话 ID（续聊用）+ 消息 ID */
    public record Result(String text, String sessionId, String messageId) {
    }

    // ────────────────────────────── 校验 / 工具 ──────────────────────────────

    static void validate(ZhipuaiZragChatRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.notEmpty(request.messages(), "messages must not be empty");
        for (ZhipuaiZragChatRequest.Message message : request.messages()) {
            Assert.notNull(message, "messages must not contain null");
            Assert.hasText(message.role(), "messages[].role must not be blank");
            Assert.notNull(message.content(), "messages[].content must not be null");
            if (message.content() instanceof String text) {
                Assert.hasText(text, "messages[].content must not be blank");
            } else if (message.content() instanceof List<?> parts) {
                Assert.notEmpty(parts, "messages[].content must not be empty");
                for (Object part : parts) {
                    Assert.isTrue(part instanceof Map<?, ?> || part instanceof ZhipuaiZragChatRequest.ContentPart,
                            "messages[].content items must be JSON objects");
                }
            } else {
                throw new IllegalArgumentException("messages[].content must be a string or a list of content parts");
            }
        }
        if (StringUtils.hasText(request.model())) {
            Assert.isTrue(request.model().trim().equals(request.model()), "model must not have surrounding whitespace");
        }
        if (request.temperature() != null) {
            Assert.isTrue(request.temperature() >= 0 && request.temperature() <= 1,
                    "temperature must be between 0 and 1");
        }
        if (request.maxSteps() != null) {
            Assert.isTrue(request.maxSteps() >= 1, "max_steps must be at least 1");
        }
        Assert.notNull(request.retrieval(), "retrieval must not be null");
        Assert.notEmpty(request.retrieval().knowIds(), "retrieval.know_ids must not be empty");
        Assert.isTrue(request.retrieval().knowIds().stream().allMatch(StringUtils::hasText),
                "retrieval.know_ids must not contain blank IDs");
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
    }

    private ZhipuaiZragChatEvent parse(String json) {
        try {
            ZhipuaiZragChatEvent event = objectMapper.readValue(json, ZhipuaiZragChatEvent.class);
            if (event.type() == null) {
                throw new IllegalStateException("ZhipuAI zrag event is missing type: " + json);
            }
            return event;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse ZhipuAI zrag event: " + json, e);
        }
    }

    private void readSse(ClientHttpResponse response, EventStream stream, Consumer<String> onData) throws IOException {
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
                onData.accept(data.toString());
            }
        }
    }

    /** 事件流订阅句柄：可等待连接建立、可等待结束、可主动关闭以释放底层连接。 */
    public static final class EventStream implements AutoCloseable {

        private volatile Thread thread;

        private final CountDownLatch connected = new CountDownLatch(1);

        private volatile ClientHttpResponse response;

        private volatile boolean closed;

        /** 上游响应头中的 X-Session-Id（若有） */
        private volatile String sessionId;

        /** done 事件携带的 messageId */
        private volatile String messageId;

        /** 握手或读取阶段失败的原因（供同步等待方判断） */
        private volatile String failureMessage;

        private EventStream() {
        }

        /** 等待与服务端建立 HTTP 连接（响应头已返回）。 */
        public boolean awaitConnected(long timeout, TimeUnit unit) throws InterruptedException {
            return connected.await(timeout, unit);
        }

        /** 等待流结束（读到 done / error 或连接出错）。 */
        public void await() throws InterruptedException {
            Thread current = thread;
            if (current != null) {
                current.join();
            }
        }

        public boolean isClosed() {
            return closed;
        }

        public String getSessionId() {
            return sessionId;
        }

        public String getMessageId() {
            return messageId;
        }

        public String getFailureMessage() {
            return failureMessage;
        }

        /** 主动关闭：释放底层 HTTP 连接并停止读取；不触发 onError。 */
        @Override
        public void close() {
            closed = true;
            ClientHttpResponse current = response;
            if (current != null) {
                try {
                    current.close();
                } catch (Exception e) {
                    log.debug("Error closing ZhipuAI zrag stream", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null && currentThread != Thread.currentThread()) {
                currentThread.interrupt();
            }
        }
    }
}
