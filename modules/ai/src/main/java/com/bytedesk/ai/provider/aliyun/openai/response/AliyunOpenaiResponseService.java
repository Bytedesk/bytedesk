/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.response;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.bytedesk.core.enums.LevelEnum;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiResponseUrlUtils;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiProviderConnection;

/**
 * 阿里云百炼 OpenAI 兼容 Responses API REST 服务。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-api-via-openai-responses
 * https://docs.bailian.console.aliyun.com/zh/model-studio/retrieve-a-response
 * https://docs.bailian.console.aliyun.com/zh/model-studio/delete-a-response
 * https://docs.bailian.console.aliyun.com/zh/model-studio/list-input-items
 *
 * <p>Spring AI 的 {@code OpenAiResponsesChatModel} 只封装 call / stream，且会补发大量百炼
 * 不处理的 OpenAI 参数；retrieve / delete / input_items 更无对应封装，因此直接通过
 * {@code RestClient} 调用 compatible-mode 端点：</p>
 * <pre>
 * POST   {base-url}/responses                              创建 Response（stream=true 时返回 SSE）
 * GET    {base-url}/responses/{response_id}                检索 Response
 * GET    {base-url}/responses/{response_id}/input_items    获取输入项列表
 * DELETE {base-url}/responses/{response_id}                删除 Response
 * Authorization: Bearer {api-key}
 * </pre>
 *
 * <p>凭据解析：request.providerUid → {@link LlmProviderEntity}（apiKey / baseUrl），缺省回退全局
 * {@code spring.ai.aliyun_openai.api-key} / {@code spring.ai.aliyun_openai.base-url}，解析规则与
 * {@link AliyunOpenaiProviderConnection} 一致（组织级只认自身 Key，仅平台级允许全局回退）。
 * 检索 / 输入项列表 / 删除均要求创建时 {@code store=true}（百炼默认即 true）。</p>
 */
@Slf4j
@Service
public class AliyunOpenaiResponseService {

    private static final String SSE_PING_PREFIX = ":";

    private static final String SSE_DATA_PREFIX = "data:";

    static final String RESPONSES_PATH = "responses";

    static final String INPUT_ITEMS_PATH = "input_items";

    /** 百炼 Session 缓存开关请求头 */
    static final String SESSION_CACHE_HEADER = "x-dashscope-session-cache";

    public static final int INPUT_ITEMS_MIN_LIMIT = 1;

    public static final int INPUT_ITEMS_MAX_LIMIT = 100;

    public static final int INPUT_ITEMS_DEFAULT_LIMIT = 20;

    public static final String ORDER_DESC = "desc";

    public static final String ORDER_ASC = "asc";

    public static final Set<String> ORDERS = Set.of(ORDER_DESC, ORDER_ASC);

    private static final String PLACEHOLDER_KEY = "sk-xxx";

    private final RestClient.Builder restClientBuilder;

    private final AcceptEncodingIdentityRestClientCustomizer acceptEncodingIdentityRestClientCustomizer;

    private final ObjectProvider<LlmProviderRestService> llmProviderRestServiceProvider;

    private final ObjectMapper objectMapper;

    private final String globalApiKey;

    private final String globalBaseUrl;

    public AliyunOpenaiResponseService(
            RestClient.Builder restClientBuilder,
            AcceptEncodingIdentityRestClientCustomizer acceptEncodingIdentityRestClientCustomizer,
            ObjectProvider<LlmProviderRestService> llmProviderRestServiceProvider,
            @Value("${spring.ai.aliyun_openai.api-key:}") String globalApiKey,
            @Value("${spring.ai.aliyun_openai.base-url:}") String globalBaseUrl) {
        this.restClientBuilder = restClientBuilder;
        this.acceptEncodingIdentityRestClientCustomizer = acceptEncodingIdentityRestClientCustomizer;
        this.llmProviderRestServiceProvider = llmProviderRestServiceProvider;
        this.globalApiKey = globalApiKey;
        this.globalBaseUrl = globalBaseUrl;
        this.objectMapper = new ObjectMapper();
    }

    /**
     * 全局 API Key 是否已配置（未配置且请求未指定 providerUid 时接口不可用）
     */
    public boolean isAvailable() {
        return isConfiguredKey(globalApiKey);
    }

    /**
     * 指定 provider（或为空时的全局配置）是否可用。
     */
    public boolean isAvailable(String providerUid) {
        return resolveApiKey(resolveProvider(providerUid).orElse(null)) != null;
    }

    /** 当前生效的 Responses 端点（不含 /responses），便于排查 provider / base-url 配置。 */
    public String resolveEndpoint(String providerUid) {
        return resolveBaseUrl(resolveProvider(providerUid).orElse(null));
    }

    // ────────────────────────────── 创建 ──────────────────────────────

    /**
     * 创建一次模型响应（同步，非流式）。
     *
     * @param request 创建请求（model / input 必填）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     */
    public AliyunOpenaiResponse create(AliyunOpenaiResponseCreateRequest request) {
        validate(request);
        Connection connection = requireConnection(request.getProviderUid());
        request.setStream(Boolean.FALSE);

        String raw = connection.restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH).build())
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> applyAuth(headers, connection, request))
                .body(request)
                .retrieve()
                .body(String.class);
        return parse(raw, AliyunOpenaiResponse.class, "create response");
    }

    public AliyunOpenaiResponse create(String input) {
        return create(AliyunOpenaiResponseCreateRequest.builder().input(input).build());
    }

    public AliyunOpenaiResponse create(String model, String input) {
        return create(AliyunOpenaiResponseCreateRequest.builder().model(model).input(input).build());
    }

    /**
     * 创建一次模型响应（流式），逐事件回调。请求体会被强制设置为 {@code stream=true}。
     * 读到终止事件（response.completed / failed / incomplete / cancelled / error）后连接自动关闭。
     *
     * @param request 创建请求（model / input 必填）
     * @param onEvent 每条 SSE 事件解析后的回调
     * @param onError 异常回调（主动 close 不触发）
     */
    public EventStream createStream(
            AliyunOpenaiResponseCreateRequest request,
            Consumer<AliyunOpenaiResponseStreamEvent> onEvent,
            Consumer<Throwable> onError) {
        validate(request);
        Assert.notNull(onEvent, "onEvent must not be null");
        request.setStream(Boolean.TRUE);

        EventStream stream = new EventStream();
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                Connection connection = requireConnection(request.getProviderUid());
                String body = objectMapper.writeValueAsString(request);
                connection.restClient.post()
                        .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH).build())
                        .headers(headers -> {
                            applyAuth(headers, connection, request);
                            headers.set(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE);
                        })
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
                                    throw new IllegalStateException("Response stream failed with status "
                                            + httpResponse.getStatusCode() + ": " + errorBody);
                                }
                            } finally {
                                stream.connected.countDown();
                            }
                            readSseStream(httpResponse, stream, data -> {
                                AliyunOpenaiResponseStreamEvent event = parse(data,
                                        AliyunOpenaiResponseStreamEvent.class, "stream event");
                                if (event.isTerminal()) {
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
                    log.debug("AliyunOpenai response stream closed");
                    return;
                }
                log.error("Error reading AliyunOpenai response stream", e);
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
     * 每条 SSE data 为百炼原始事件 JSON（透传），客户端断开、超时或上游出错时自动关闭上游连接。
     *
     * @param timeoutMillis SseEmitter 超时毫秒数，0 表示不超时
     */
    public SseEmitter createStreamToEmitter(AliyunOpenaiResponseCreateRequest request, long timeoutMillis) {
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

        emitter.onCompletion(() -> {
            clientGone.set(true);
            stream.close();
        });
        emitter.onTimeout(() -> {
            log.warn("AliyunOpenai response SSE connection timed out");
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("AliyunOpenai response SSE connection error", e);
            emitter.complete();
        });
        return emitter;
    }

    /**
     * 创建一次模型响应（流式），在服务端聚合为完整 Response 后返回。
     * 以终止事件携带的 {@code response} 对象为准；若流异常终止则抛出异常。
     */
    public AliyunOpenaiResponse createStreaming(AliyunOpenaiResponseCreateRequest request) {
        validate(request);
        AliyunOpenaiResponse[] holder = new AliyunOpenaiResponse[1];
        Throwable[] failure = new Throwable[1];
        EventStream stream = createStream(request, event -> {
            if (event.getResponse() != null && event.isTerminal()) {
                holder[0] = event.getResponse();
            } else if (AliyunOpenaiResponseStreamEvent.TYPE_ERROR.equals(event.getType())) {
                failure[0] = new IllegalStateException("Response stream error: " + event.getError());
            }
        }, error -> failure[0] = error);
        try {
            stream.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for AliyunOpenai response stream", e);
        }
        if (failure[0] != null) {
            throw failure[0] instanceof RuntimeException runtimeException
                    ? runtimeException
                    : new IllegalStateException("AliyunOpenai response stream failed", failure[0]);
        }
        if (holder[0] == null) {
            throw new IllegalStateException("AliyunOpenai response stream ended without a terminal response event");
        }
        return holder[0];
    }

    // ────────────────────────────── 检索 ──────────────────────────────

    /**
     * 根据 Response ID 获取一个已完成的模型响应（创建时须 store=true）。
     * https://docs.bailian.console.aliyun.com/zh/model-studio/retrieve-a-response
     */
    public AliyunOpenaiResponse retrieve(String responseId, String providerUid) {
        checkResponseId(responseId);
        Connection connection = requireConnection(providerUid);
        String raw = connection.restClient.get()
                .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH, responseId).build())
                .headers(headers -> applyAuth(headers, connection, null))
                .retrieve()
                .body(String.class);
        return parse(raw, AliyunOpenaiResponse.class, "retrieve response");
    }

    // ────────────────────────────── 输入项列表 ──────────────────────────────

    /**
     * 获取生成指定 Response 时所使用的输入项列表（创建时须 store=true）。
     * https://docs.bailian.console.aliyun.com/zh/model-studio/list-input-items
     *
     * @param responseId  创建响应时返回的 id
     * @param providerUid 可选，按 provider 取 apiKey / baseUrl
     * @param order       排序方式 desc（默认）/ asc，可为 null
     * @param limit       单页条数 1~100，默认 20，可为 null
     * @param after       分页游标，取上一页返回的 last_id；首页传 null
     */
    public AliyunOpenaiResponseInputItemList listInputItems(String responseId, String providerUid, String order,
            Integer limit, String after) {
        checkResponseId(responseId);
        if (StringUtils.hasText(order)) {
            Assert.isTrue(ORDERS.contains(order), "order must be one of " + ORDERS);
        }
        if (limit != null) {
            Assert.isTrue(limit >= INPUT_ITEMS_MIN_LIMIT && limit <= INPUT_ITEMS_MAX_LIMIT,
                    "limit must be between " + INPUT_ITEMS_MIN_LIMIT + " and " + INPUT_ITEMS_MAX_LIMIT);
        }
        Connection connection = requireConnection(providerUid);
        String raw = connection.restClient.get()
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
                .headers(headers -> applyAuth(headers, connection, null))
                .retrieve()
                .body(String.class);
        return parse(raw, AliyunOpenaiResponseInputItemList.class, "list input items");
    }

    // ────────────────────────────── 删除 ──────────────────────────────

    /**
     * 根据 Response ID 删除一个已存储的模型响应（创建时须 store=true）。
     * https://docs.bailian.console.aliyun.com/zh/model-studio/delete-a-response
     */
    public AliyunOpenaiResponseDeleted delete(String responseId, String providerUid) {
        checkResponseId(responseId);
        Connection connection = requireConnection(providerUid);
        String raw = connection.restClient.delete()
                .uri(uriBuilder -> uriBuilder.pathSegment(RESPONSES_PATH, responseId).build())
                .headers(headers -> applyAuth(headers, connection, null))
                .retrieve()
                .body(String.class);
        return parse(raw, AliyunOpenaiResponseDeleted.class, "delete response");
    }

    // ────────────────────────────── 连接与凭据 ──────────────────────────────

    /** 一次调用使用的 baseUrl / apiKey / RestClient。 */
    private record Connection(String baseUrl, String apiKey, RestClient restClient) {
    }

    private Connection requireConnection(String providerUid) {
        LlmProviderEntity provider = resolveProvider(providerUid).orElse(null);
        String apiKey = resolveApiKey(provider);
        Assert.hasText(apiKey, () -> "aliyun_openai apiKey is not configured"
                + (StringUtils.hasText(providerUid) ? " for provider " + providerUid
                        : "; set spring.ai.aliyun_openai.api-key"));
        String baseUrl = resolveBaseUrl(provider);
        Assert.hasText(baseUrl, "aliyun_openai base-url is not configured");
        RestClient.Builder builder = restClientBuilder.clone();
        acceptEncodingIdentityRestClientCustomizer.customizeForBaseUrl(builder, baseUrl);
        return new Connection(baseUrl, apiKey, builder
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build());
    }

    private Optional<LlmProviderEntity> resolveProvider(String providerUid) {
        if (!StringUtils.hasText(providerUid)) {
            return Optional.empty();
        }
        LlmProviderRestService llmProviderRestService = llmProviderRestServiceProvider.getIfAvailable();
        if (llmProviderRestService == null) {
            return Optional.empty();
        }
        Optional<LlmProviderEntity> provider = llmProviderRestService.findByUid(providerUid);
        if (provider.isEmpty()) {
            log.warn("AliyunOpenai response: LlmProvider with uid {} not found, fallback to global config", providerUid);
        }
        return provider;
    }

    /**
     * 与 {@link AliyunOpenaiProviderConnection#resolveApiKey} 规则一致：provider 自身 Key 优先；
     * 仅平台级允许回退全局 Key；组织级缺 Key 即阻断。
     */
    private String resolveApiKey(LlmProviderEntity provider) {
        if (provider != null && isConfiguredKey(provider.getApiKey())) {
            return provider.getApiKey();
        }
        if (provider == null || isPlatformLevel(provider)) {
            return isConfiguredKey(globalApiKey) ? globalApiKey : null;
        }
        return null;
    }

    private String resolveBaseUrl(LlmProviderEntity provider) {
        String url = provider != null ? provider.getBaseUrl() : null;
        if (!StringUtils.hasText(url)) {
            url = globalBaseUrl;
        }
        String normalized = AliyunOpenaiResponseUrlUtils.normalizeBaseUrl(url);
        return normalized != null ? normalized : AliyunOpenaiProviderConnection.DEFAULT_BASE_URL;
    }

    private static boolean isPlatformLevel(LlmProviderEntity provider) {
        return provider != null && LevelEnum.PLATFORM.name().equals(provider.getLevel());
    }

    private static boolean isConfiguredKey(String key) {
        return StringUtils.hasText(key) && !PLACEHOLDER_KEY.equalsIgnoreCase(key);
    }

    private void applyAuth(HttpHeaders headers, Connection connection, AliyunOpenaiResponseCreateRequest request) {
        headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + connection.apiKey());
        if (request != null && Boolean.TRUE.equals(request.getSessionCache())) {
            headers.set(SESSION_CACHE_HEADER, "enable");
        }
    }

    // ────────────────────────────── 校验与解析 ──────────────────────────────

    /**
     * 按官方文档约束校验请求参数。
     * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-api-via-openai-responses
     */
    static void validate(AliyunOpenaiResponseCreateRequest request) {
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
                Assert.isTrue(type instanceof String
                        && AliyunOpenaiResponseCreateRequest.INPUT_TYPES.contains(type),
                        "input item type must be one of " + AliyunOpenaiResponseCreateRequest.INPUT_TYPES
                                + ", got: " + type);
            }
        } else {
            throw new IllegalArgumentException("input must be a string or a list of input items");
        }

        if (request.getTemperature() != null) {
            Assert.isTrue(request.getTemperature() >= AliyunOpenaiResponseCreateRequest.TEMPERATURE_MIN
                    && request.getTemperature() < AliyunOpenaiResponseCreateRequest.TEMPERATURE_MAX,
                    "temperature must be between " + AliyunOpenaiResponseCreateRequest.TEMPERATURE_MIN + " and "
                            + AliyunOpenaiResponseCreateRequest.TEMPERATURE_MAX + " (exclusive)");
        }
        if (request.getTopP() != null) {
            Assert.isTrue(request.getTopP() > AliyunOpenaiResponseCreateRequest.TOP_P_MIN
                    && request.getTopP() <= AliyunOpenaiResponseCreateRequest.TOP_P_MAX,
                    "top_p must be between " + AliyunOpenaiResponseCreateRequest.TOP_P_MIN + " (exclusive) and "
                            + AliyunOpenaiResponseCreateRequest.TOP_P_MAX);
        }
        if (request.getMaxOutputTokens() != null) {
            Assert.isTrue(request.getMaxOutputTokens() >= AliyunOpenaiResponseCreateRequest.MAX_OUTPUT_TOKENS_MIN,
                    "max_output_tokens must be at least " + AliyunOpenaiResponseCreateRequest.MAX_OUTPUT_TOKENS_MIN);
        }
        if (request.getToolChoice() instanceof String toolChoice) {
            Assert.isTrue(AliyunOpenaiResponseCreateRequest.TOOL_CHOICES.contains(toolChoice),
                    "tool_choice must be one of " + AliyunOpenaiResponseCreateRequest.TOOL_CHOICES
                            + " or an allowed_tools object, got: " + toolChoice);
        }
        if (request.getTools() != null) {
            for (Map<String, Object> tool : request.getTools()) {
                Assert.notNull(tool, "tools must not contain null");
                Object type = tool.get("type");
                Assert.isTrue(type instanceof String && AliyunOpenaiResponseCreateRequest.TOOL_TYPES.contains(type),
                        "tools type must be one of " + AliyunOpenaiResponseCreateRequest.TOOL_TYPES + ", got: " + type);
            }
        }
        if (request.getReasoning() != null && StringUtils.hasText(request.getReasoning().getEffort())) {
            Assert.isTrue(AliyunOpenaiResponseCreateRequest.REASONING_EFFORTS.contains(request.getReasoning().getEffort()),
                    "reasoning.effort must be one of " + AliyunOpenaiResponseCreateRequest.REASONING_EFFORTS);
        }
        if (request.getText() != null && request.getText().getFormat() != null
                && StringUtils.hasText(request.getText().getFormat().getType())) {
            Assert.isTrue(AliyunOpenaiResponseCreateRequest.TEXT_FORMATS.contains(request.getText().getFormat().getType()),
                    "text.format.type must be one of " + AliyunOpenaiResponseCreateRequest.TEXT_FORMATS);
        }
        if (StringUtils.hasText(request.getPreviousResponseId())
                && StringUtils.hasText(request.getConversation())) {
            throw new IllegalArgumentException("previous_response_id and conversation cannot be used together");
        }
    }

    private static void checkResponseId(String responseId) {
        Assert.hasText(responseId, "response_id must not be blank");
    }

    private <T> T parse(String raw, Class<T> type, String what) {
        try {
            return objectMapper.readValue(raw, type);
        } catch (Exception e) {
            log.error("Failed to parse AliyunOpenai {}: {}", what, raw, e);
            throw new IllegalStateException("Failed to parse AliyunOpenai " + what, e);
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
                    log.debug("Error closing AliyunOpenai response stream", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }
    }
}
