package com.bytedesk.ai.provider.zhipuai.agent;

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

import com.bytedesk.ai.provider.zhipuai.ZhipuaiApiV1UrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 智能体 API（Agent API，基址 {@code /api/v1}）
 * https://docs.bigmodel.cn/api-reference/agent-api/智能体对话
 *
 * <p>
 * 直连 HTTP（{@code RestClient}），不使用 z-ai-sdk。base-url 从 {@code spring.ai.zhipuai.base-url}
 * 推导 scheme + host + port，经 {@link ZhipuaiApiV1UrlUtils#normalizeBaseUrl} 规范化为形如
 * {@code https://open.bigmodel.cn/api/v1/}；api-key 复用 {@code spring.ai.zhipuai.api-key}。
 * </p>
 * <pre>
 * POST {base-url}/agents                 智能体对话（同步 / 流式 SSE）
 * POST {base-url}/agents/conversation    对话历史（仅 slides_glm_agent）
 * POST {base-url}/agents/async-result    异步结果查询
 * Authorization: Bearer {api-key}
 * </pre>
 */
@Slf4j
@Service
public class ZhipuaiAgentService {

    static final String AGENTS_PATH = "agents";

    static final String CONVERSATION_PATH = "agents/conversation";

    static final String ASYNC_RESULT_PATH = "agents/async-result";

    /** SSE 结束标记（部分 Agent 流式以 {@code [DONE]} 收尾；未出现时以上游关闭为准） */
    static final String SSE_DONE = "[DONE]";

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    @Getter
    private final String baseUrl;

    public ZhipuaiAgentService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.objectMapper = new ObjectMapper();
        this.baseUrl = ZhipuaiApiV1UrlUtils.normalizeBaseUrl(baseUrl);
        this.restClient = restClientBuilder.clone()
                .baseUrl(this.baseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /** 是否已配置 API Key（未配置时接口不可用，不会抛出异常） */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    // ────────────────────────────── 智能体对话 ──────────────────────────────

    /**
     * 智能体对话（同步，非流式）。
     *
     * @param request 请求（agent_id / messages 必填）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key 或上游返回错误
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiAgentChatResponse chat(ZhipuaiAgentChatRequest request) {
        validateChat(request);
        requireAvailable();
        ZhipuaiAgentChatResponse response = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(AGENTS_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(ZhipuaiAgentChatResponse.class);
        requireSuccess(response, "agent chat");
        return response;
    }

    /**
     * 智能体对话（流式，SSE）。逐片回调，读到 {@code [DONE]} 或上游关闭后回调 {@code onComplete}。
     *
     * @param request     请求（agent_id / messages 必填；stream 会被强制设为 true）
     * @param onChunk     每个流式分片（已解析为 {@link ZhipuaiAgentChatResponse}）
     * @param onError     异常回调（主动 close 不触发）
     * @param onComplete  正常结束回调，可为 null
     * @return 流句柄，可主动关闭以释放上游连接
     */
    public EventStream chatStream(
            ZhipuaiAgentChatRequest request,
            Consumer<ZhipuaiAgentChatResponse> onChunk,
            Consumer<Throwable> onError,
            Runnable onComplete) {
        validateChat(request);
        Assert.notNull(onChunk, "onChunk must not be null");
        ZhipuaiAgentChatRequest streaming = new ZhipuaiAgentChatRequest(request.agentId(), request.messages(),
                request.customVariables(), Boolean.TRUE, request.requestId(), request.userId());

        EventStream stream = new EventStream();
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                requireAvailable();
                String body = objectMapper.writeValueAsString(streaming);
                restClient.post()
                        .uri(uriBuilder -> uriBuilder.pathSegment(AGENTS_PATH).build())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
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
                                    String errorBody = new String(httpResponse.getBody().readAllBytes(),
                                            StandardCharsets.UTF_8);
                                    throw new IllegalStateException("ZhipuAI agent stream failed with status "
                                            + httpResponse.getStatusCode() + ": " + errorBody);
                                }
                            } finally {
                                stream.connected.countDown();
                            }
                            readSse(httpResponse, stream, data -> onChunk.accept(parse(data, "agent stream chunk")));
                            if (!stream.closed && onComplete != null) {
                                onComplete.run();
                            }
                            return null;
                        });
            } catch (Exception e) {
                if (stream.closed) {
                    log.debug("ZhipuAI agent stream closed");
                    return;
                }
                log.error("Error reading ZhipuAI agent stream", e);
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
     * 智能体对话（流式）并转发为 Spring {@link SseEmitter}，便于浏览器 / 前端直接消费。
     * 每条 SSE data 为智谱原始分片 JSON（透传）。客户端断开、超时或上游出错时自动关闭上游连接。
     *
     * @param request       请求（agent_id / messages 必填）
     * @param timeoutMillis SseEmitter 超时毫秒数，0 表示不超时
     */
    public SseEmitter chatStreamToEmitter(ZhipuaiAgentChatRequest request, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        AtomicBoolean clientGone = new AtomicBoolean(false);

        EventStream stream = chatStream(
                request,
                chunk -> {
                    if (clientGone.get()) {
                        return;
                    }
                    try {
                        emitter.send(SseEmitter.event().data(chunk));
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

        emitter.onCompletion(() -> {
            clientGone.set(true);
            stream.close();
        });
        emitter.onTimeout(() -> {
            log.warn("ZhipuAI agent SSE connection timed out");
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("ZhipuAI agent SSE connection error", e);
            emitter.complete();
        });
        return emitter;
    }

    /**
     * 智能体对话（流式），在服务端聚合所有分片的文本后返回。
     * 若流异常终止则抛出异常。
     */
    public String chatStreaming(ZhipuaiAgentChatRequest request) {
        StringBuilder text = new StringBuilder();
        Throwable[] failure = new Throwable[1];
        EventStream stream = chatStream(request,
                chunk -> text.append(chunk.firstText()),
                error -> failure[0] = error,
                null);
        await(stream);
        if (failure[0] != null) {
            throw failure[0] instanceof RuntimeException runtimeException
                    ? runtimeException
                    : new IllegalStateException("ZhipuAI agent stream failed", failure[0]);
        }
        return text.toString();
    }

    // ────────────────────────────── 对话历史 / 异步结果 ──────────────────────────────

    /** 查询对话历史（官方当前仅支持 {@code slides_glm_agent}） */
    public ZhipuaiAgentHistoryResponse history(ZhipuaiAgentHistoryRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.agentId(), "agent_id must not be blank");
        Assert.hasText(request.conversationId(), "conversation_id must not be blank");
        requireAvailable();
        ZhipuaiAgentHistoryResponse response = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(CONVERSATION_PATH.split("/")).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(ZhipuaiAgentHistoryResponse.class);
        if (response != null && response.isError()) {
            throw new IllegalStateException("ZhipuAI agent history failed: " + response.error().describe());
        }
        return response;
    }

    /** 查询异步任务结果（status: success / failed / pending） */
    public ZhipuaiAgentAsyncResultResponse asyncResult(ZhipuaiAgentAsyncResultRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.asyncId(), "async_id must not be blank");
        Assert.hasText(request.agentId(), "agent_id must not be blank");
        requireAvailable();
        ZhipuaiAgentAsyncResultResponse response = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(ASYNC_RESULT_PATH.split("/")).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(ZhipuaiAgentAsyncResultResponse.class);
        if (response != null && response.isError()) {
            throw new IllegalStateException("ZhipuAI agent async result failed: "
                    + (response.error() != null ? response.error().describe() : "status=failed"));
        }
        return response;
    }

    // ────────────────────────────── 校验 / 工具 ──────────────────────────────

    static void validateChat(ZhipuaiAgentChatRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.agentId(), "agent_id must not be blank");
        Assert.notEmpty(request.messages(), "messages must not be empty");
        for (ZhipuaiAgentChatRequest.Message message : request.messages()) {
            Assert.notNull(message, "messages must not contain null");
            Assert.hasText(message.role(), "messages[].role must not be blank");
            Assert.notNull(message.content(), "messages[].content must not be null");
            if (message.content() instanceof String text) {
                Assert.hasText(text, "messages[].content must not be blank");
            } else if (message.content() instanceof List<?> parts) {
                Assert.notEmpty(parts, "messages[].content must not be empty");
                for (Object part : parts) {
                    Assert.isTrue(part instanceof Map<?, ?> || part instanceof ZhipuaiAgentChatRequest.ContentPart,
                            "messages[].content items must be JSON objects");
                }
            } else if (!(message.content() instanceof Map<?, ?>)) {
                throw new IllegalArgumentException(
                        "messages[].content must be a string, a content part, or a list of content parts");
            }
        }
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
    }

    private void requireSuccess(ZhipuaiAgentChatResponse response, String what) {
        if (response == null) {
            throw new IllegalStateException("ZhipuAI " + what + " returned an empty response");
        }
        if (response.isError()) {
            throw new IllegalStateException("ZhipuAI " + what + " failed: " + response.error().describe());
        }
    }

    private ZhipuaiAgentChatResponse parse(String json, String what) {
        ZhipuaiAgentChatResponse chunk;
        try {
            chunk = objectMapper.readValue(json, ZhipuaiAgentChatResponse.class);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse ZhipuAI " + what + ": " + json, e);
        }
        requireSuccess(chunk, what);
        return chunk;
    }

    private void readSse(ClientHttpResponse response, EventStream stream, Consumer<String> onData) throws IOException {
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
            if (!stream.closed && data.length() > 0 && !SSE_DONE.contentEquals(data)) {
                onData.accept(data.toString());
            }
        }
    }

    private static void await(EventStream stream) {
        try {
            stream.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for ZhipuAI agent stream", e);
        }
    }

    /** 事件流订阅句柄：可等待连接建立、可等待结束、可主动关闭以释放底层连接。 */
    public static final class EventStream implements AutoCloseable {

        private volatile Thread thread;

        private final CountDownLatch connected = new CountDownLatch(1);

        private volatile ClientHttpResponse response;

        private volatile boolean closed;

        private EventStream() {
        }

        /** 等待与服务端建立 HTTP 连接（响应头已返回）。 */
        public boolean awaitConnected(long timeout, TimeUnit unit) throws InterruptedException {
            return connected.await(timeout, unit);
        }

        /** 等待流结束（服务端关闭连接、读到 [DONE] 或出错）。 */
        public void await() throws InterruptedException {
            Thread current = thread;
            if (current != null) {
                current.join();
            }
        }

        public boolean isClosed() {
            return closed;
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
                    log.debug("Error closing ZhipuAI agent stream", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null && currentThread != Thread.currentThread()) {
                currentThread.interrupt();
            }
        }
    }
}
