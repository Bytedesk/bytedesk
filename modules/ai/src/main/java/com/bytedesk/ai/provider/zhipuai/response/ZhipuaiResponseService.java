/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.response;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 Response API REST 服务
 * https://docs.bigmodel.cn/api-reference/response/创建-response
 * https://docs.bigmodel.cn/api-reference/response/查询-response
 * https://docs.bigmodel.cn/api-reference/response/查询输入项列表
 * https://docs.bigmodel.cn/api-reference/response/删除-response
 * https://docs.bigmodel.cn/cn/guide/develop/responses/introduction
 *
 * <p>
 * Response API 是独立于对话补全的协议，基址为 {@code https://open.bigmodel.cn/api/v1}
 * （不是 {@code /api/paas/v4}）。z-ai-sdk（0.3.5）未提供 Response API 封装，
 * 因此直接通过 {@code RestClient} 调用开放平台：
 * </p>
 * <pre>
 * POST   {base-url}/responses                         创建 Response（stream=true 时返回 SSE）
 * GET    {base-url}/responses/{response_id}           查询 Response
 * GET    {base-url}/responses/{response_id}/input_items  查询输入项列表
 * DELETE {base-url}/responses/{response_id}           删除 Response
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * base-url 取 {@code spring.ai.zhipuai.response.base-url}，经
 * {@link ZhipuaiResponseUrlUtils#normalizeBaseUrl} 规范化；api-key 复用
 * {@code spring.ai.zhipuai.api-key}。查询 / 列举输入项 / 删除均要求创建时 {@code store=true}。
 * </p>
 */
@Slf4j
@Service
public class ZhipuaiResponseService {

    private static final String SSE_PING_PREFIX = ":";

    private static final String SSE_DATA_PREFIX = "data:";

    /** 创建 / 查询 / 删除 Response 的路径段 */
    static final String RESPONSES_PATH = "responses";

    /** 输入项列表的路径段 */
    static final String INPUT_ITEMS_PATH = "input_items";

    /** input_items 单页条数范围 */
    public static final int INPUT_ITEMS_MIN_LIMIT = 1;
    public static final int INPUT_ITEMS_MAX_LIMIT = 100;
    public static final int INPUT_ITEMS_DEFAULT_LIMIT = 20;

    /** input_items 排序方式 */
    public static final String ORDER_DESC = "desc";
    public static final String ORDER_ASC = "asc";
    public static final Set<String> ORDERS = Set.of(ORDER_DESC, ORDER_ASC);

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ZhipuaiResponseService(
            RestClient.Builder restClientBuilder,
            AcceptEncodingIdentityRestClientCustomizer acceptEncodingIdentityRestClientCustomizer,
            @Value("${spring.ai.zhipuai.response.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.objectMapper = new ObjectMapper();
        String normalizedBaseUrl = ZhipuaiResponseUrlUtils.normalizeBaseUrl(baseUrl);
        acceptEncodingIdentityRestClientCustomizer.customizeForBaseUrl(restClientBuilder, normalizedBaseUrl);
        this.restClient = restClientBuilder
                .baseUrl(normalizedBaseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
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
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiResponse create(ZhipuaiResponseCreateRequest request) {
        validate(request);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
        // 同步接口强制 stream=false，避免拿到 SSE 事件流
        request.setStream(Boolean.FALSE);

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH).build())
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(String.class);
        return parse(raw, ZhipuaiResponse.class, "create response");
    }

    /**
     * 便捷重载：使用默认模型，纯文本输入。
     */
    public ZhipuaiResponse create(String input) {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setInputText(input);
        return create(request);
    }

    /**
     * 便捷重载：指定模型与纯文本输入。
     */
    public ZhipuaiResponse create(String model, String input) {
        ZhipuaiResponseCreateRequest request = new ZhipuaiResponseCreateRequest();
        request.setModel(model);
        request.setInputText(input);
        return create(request);
    }

    /**
     * 创建一次模型响应（流式），逐事件回调。请求体会被强制设置为 {@code stream=true}。
     * 流结束以 {@code response.completed / failed / incomplete / error} 事件为准，官方不发送
     * {@code data: [DONE]}；读到终止事件后连接自动关闭。
     *
     * @param request 创建请求（model / input 必填）
     * @param onEvent 每条 SSE 事件解析后的回调（已解析为 {@link ZhipuaiResponseStreamEvent}）
     * @param onError 异常回调（主动 close 不触发）
     * @return 事件流句柄，可用于等待连接 / 等待结束 / 主动关闭
     */
    public EventStream createStream(
            ZhipuaiResponseCreateRequest request,
            Consumer<ZhipuaiResponseStreamEvent> onEvent,
            Consumer<Throwable> onError) {
        validate(request);
        Assert.notNull(onEvent, "onEvent must not be null");
        request.setStream(Boolean.TRUE);

        EventStream stream = new EventStream();
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                if (!isAvailable()) {
                    throw new IllegalStateException("Zhipuai api key is not configured");
                }
                String body = objectMapper.writeValueAsString(request);
                restClient.post()
                        .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH).build())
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
                                    String errorBody = new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                                    throw new IllegalStateException("Response stream failed with status "
                                            + httpResponse.getStatusCode() + ": " + errorBody);
                                }
                            } finally {
                                stream.connected.countDown();
                            }
                            readSseStream(httpResponse, stream, data -> {
                                ZhipuaiResponseStreamEvent event = parse(data, ZhipuaiResponseStreamEvent.class, "stream event");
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
                    log.debug("Zhipuai response stream closed");
                    return;
                }
                log.error("Error reading Zhipuai response stream", e);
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
     * 每条 SSE data 为智谱原始事件 JSON（透传），客户端断开、超时或上游出错时自动关闭上游连接。
     *
     * @param request      创建请求（model / input 必填）
     * @param timeoutMillis SseEmitter 超时毫秒数，0 表示不超时
     */
    public SseEmitter createStreamToEmitter(ZhipuaiResponseCreateRequest request, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        AtomicBoolean clientGone = new AtomicBoolean(false);

        EventStream stream = createStream(
                request,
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
                });

        Runnable shutdown = () -> {
            clientGone.set(true);
            stream.close();
        };
        emitter.onCompletion(shutdown);
        emitter.onTimeout(() -> {
            log.warn("Zhipuai response SSE connection timed out");
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("Zhipuai response SSE connection error", e);
            emitter.complete();
        });
        return emitter;
    }

    /**
     * 创建一次模型响应（流式），在服务端聚合为完整 Response 后返回。
     * 以 {@code response.completed / failed / incomplete} 事件携带的 {@code response} 对象为准；
     * 若流异常终止（如 error 事件）则抛出异常。
     *
     * @param request 创建请求（model / input 必填）
     * @return 完整的 Response 对象
     */
    public ZhipuaiResponse createStreaming(ZhipuaiResponseCreateRequest request) {
        validate(request);
        ZhipuaiResponse[] holder = new ZhipuaiResponse[1];
        Throwable[] failure = new Throwable[1];
        EventStream stream = createStream(request, event -> {
            if (event.getResponse() != null && event.isTerminal()) {
                holder[0] = event.getResponse();
            } else if (ZhipuaiResponseStreamEvent.TYPE_ERROR.equals(event.getType())) {
                failure[0] = new IllegalStateException("Response stream error: " + event.getError());
            }
        }, error -> failure[0] = error);
        try {
            stream.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Zhipuai response stream", e);
        }
        if (failure[0] != null) {
            throw failure[0] instanceof RuntimeException runtimeException
                    ? runtimeException
                    : new IllegalStateException("Zhipuai response stream failed", failure[0]);
        }
        if (holder[0] == null) {
            throw new IllegalStateException("Zhipuai response stream ended without a terminal response event");
        }
        return holder[0];
    }

    // ────────────────────────────── 查询 ──────────────────────────────

    /**
     * 按 id 检索已保存的 Response（创建时须 store=true）。
     *
     * @param responseId 创建响应时返回的 id
     */
    public ZhipuaiResponse retrieve(String responseId) {
        checkResponseId(responseId);
        String raw = restClient.get()
                .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH, responseId).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(String.class);
        return parse(raw, ZhipuaiResponse.class, "retrieve response");
    }

    // ────────────────────────────── 输入项列表 ──────────────────────────────

    /**
     * 分页列出某次 Response 的输入项（创建时须 store=true）。
     *
     * @param responseId 创建响应时返回的 id
     * @param order      排序方式 desc（默认）/ asc，可为 null
     * @param limit      单页条数 1~100，默认 20，可为 null
     * @param after      分页游标，取上一页返回的 last_id；首页传 null
     */
    public ZhipuaiResponseInputItemList listInputItems(String responseId, String order, Integer limit, String after) {
        checkResponseId(responseId);
        if (StringUtils.hasText(order)) {
            Assert.isTrue(ORDERS.contains(order), "order must be one of " + ORDERS);
        }
        if (limit != null) {
            Assert.isTrue(limit >= INPUT_ITEMS_MIN_LIMIT && limit <= INPUT_ITEMS_MAX_LIMIT,
                    "limit must be between " + INPUT_ITEMS_MIN_LIMIT + " and " + INPUT_ITEMS_MAX_LIMIT);
        }
        String raw = restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.pathSegment(RESPONSES_PATH, responseId, INPUT_ITEMS_PATH);
                    if (StringUtils.hasText(order)) {
                        builder.queryParam("order", order);
                    }
                    if (limit != null) {
                        builder.queryParam("limit", limit);
                    }
                    if (StringUtils.hasText(after)) {
                        builder.queryParam("after", after);
                    }
                    return builder.build();
                })
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(String.class);
        return parse(raw, ZhipuaiResponseInputItemList.class, "list input items");
    }

    // ────────────────────────────── 删除 ──────────────────────────────

    /**
     * 删除已保存的 Response（创建时须 store=true）。
     *
     * @param responseId 创建响应时返回的 id
     */
    public ZhipuaiResponseDeleted delete(String responseId) {
        checkResponseId(responseId);
        String raw = restClient.delete()
                .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH, responseId).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(String.class);
        return parse(raw, ZhipuaiResponseDeleted.class, "delete response");
    }

    // ────────────────────────────── 校验与解析 ──────────────────────────────

    /**
     * 按官方文档约束校验请求参数。
     * https://docs.bigmodel.cn/api-reference/response/创建-response
     */
    static void validate(ZhipuaiResponseCreateRequest request) {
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
                Assert.isTrue(type instanceof String && ZhipuaiResponseCreateRequest.INPUT_TYPES.contains(type),
                        "input item type must be one of " + ZhipuaiResponseCreateRequest.INPUT_TYPES + ", got: " + type);
            }
        } else {
            throw new IllegalArgumentException("input must be a string or a list of input items");
        }

        if (request.getTemperature() != null) {
            Assert.isTrue(request.getTemperature() >= ZhipuaiResponseCreateRequest.TEMPERATURE_MIN
                    && request.getTemperature() <= ZhipuaiResponseCreateRequest.TEMPERATURE_MAX,
                    "temperature must be between " + ZhipuaiResponseCreateRequest.TEMPERATURE_MIN + " and "
                            + ZhipuaiResponseCreateRequest.TEMPERATURE_MAX);
        }
        if (request.getTopP() != null) {
            Assert.isTrue(request.getTopP() >= ZhipuaiResponseCreateRequest.TOP_P_MIN
                    && request.getTopP() <= ZhipuaiResponseCreateRequest.TOP_P_MAX,
                    "top_p must be between " + ZhipuaiResponseCreateRequest.TOP_P_MIN + " and "
                            + ZhipuaiResponseCreateRequest.TOP_P_MAX);
        }
        if (request.getTemperature() != null && request.getTopP() != null) {
            throw new IllegalArgumentException("do not adjust temperature and top_p at the same time");
        }
        if (request.getMaxOutputTokens() != null) {
            Assert.isTrue(request.getMaxOutputTokens() >= 1
                    && request.getMaxOutputTokens() <= ZhipuaiResponseCreateRequest.MAX_OUTPUT_TOKENS_LIMIT,
                    "max_output_tokens must be between 1 and " + ZhipuaiResponseCreateRequest.MAX_OUTPUT_TOKENS_LIMIT);
        }
        if (StringUtils.hasText(request.getToolChoice())) {
            Assert.isTrue(ZhipuaiResponseCreateRequest.TOOL_CHOICES.contains(request.getToolChoice()),
                    "tool_choice must be one of " + ZhipuaiResponseCreateRequest.TOOL_CHOICES);
        }
        if (request.getTools() != null) {
            for (Map<String, Object> tool : request.getTools()) {
                Assert.notNull(tool, "tools must not contain null");
                Object type = tool.get("type");
                Assert.isTrue(type instanceof String && ZhipuaiResponseCreateRequest.TOOL_TYPES.contains(type),
                        "tools type must be one of " + ZhipuaiResponseCreateRequest.TOOL_TYPES + ", got: " + type);
            }
        }
        if (request.getReasoning() != null && StringUtils.hasText(request.getReasoning().getEffort())) {
            Assert.isTrue(ZhipuaiResponseCreateRequest.REASONING_EFFORTS.contains(request.getReasoning().getEffort()),
                    "reasoning.effort must be one of " + ZhipuaiResponseCreateRequest.REASONING_EFFORTS);
        }
        if (request.getText() != null && request.getText().getFormat() != null
                && StringUtils.hasText(request.getText().getFormat().getType())) {
            Assert.isTrue(ZhipuaiResponseCreateRequest.TEXT_FORMATS.contains(request.getText().getFormat().getType()),
                    "text.format.type must be one of " + ZhipuaiResponseCreateRequest.TEXT_FORMATS);
        }
        if (StringUtils.hasText(request.getPreviousResponseId()) && !Boolean.TRUE.equals(request.getStore())) {
            throw new IllegalArgumentException("previous_response_id requires store=true");
        }
    }

    private static void checkResponseId(String responseId) {
        Assert.hasText(responseId, "response_id must not be blank");
    }

    private <T> T parse(String raw, Class<T> type, String what) {
        try {
            return objectMapper.readValue(raw, type);
        } catch (Exception e) {
            log.error("Failed to parse Zhipuai {}: {}", what, raw, e);
            throw new IllegalStateException("Failed to parse Zhipuai " + what, e);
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
                    log.debug("Error closing Zhipuai response stream", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }
    }
}
