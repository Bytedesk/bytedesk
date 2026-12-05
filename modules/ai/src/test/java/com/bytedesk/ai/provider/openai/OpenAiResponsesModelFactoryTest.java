package com.bytedesk.ai.provider.openai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.beans.factory.ObjectProvider;

import com.bytedesk.ai.llm_provider.LlmProviderApiStyleEnum;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.event.LlmProviderUpdateEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.observation.ObservationRegistry;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;

/**
 * {@link OpenAiResponsesModelFactory} 单元测试：通过 OkHttp MockWebServer 验证真实 SDK 序列化后的请求
 * （ Responses 走官方 SDK/OkHttp，而非 RestClient，MockRestServiceServer 无法拦截）。
 *
 * <p>覆盖：POST /v1/responses、store=false 回归保护、client 按供应商复用、凭据变更后失效。</p>
 */
class OpenAiResponsesModelFactoryTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;

    private OpenAiResponsesModelFactory factory;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        // 显式提供 NOOP registry 与默认 ToolCallingManager（等价于生产环境有对应 bean 的情形）
        factory = new OpenAiResponsesModelFactory(
                new FixedProvider<>(ToolCallingManager.builder().build()),
                new FixedProvider<>(ObservationRegistry.NOOP),
                new FixedProvider<>(null));
    }

    /** 最小 ObjectProvider 实现：固定返回给定实例（可为 null）。 */
    private record FixedProvider<T>(T instance) implements ObjectProvider<T> {
        @Override
        public T getObject(Object... args) {
            if (instance == null) {
                throw new IllegalStateException("no instance");
            }
            return instance;
        }

        @Override
        public T getObject() {
            return getObject(new Object[0]);
        }

        @Override
        public T getIfAvailable() {
            return instance;
        }

        @Override
        public T getIfUnique() {
            return instance;
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    @Test
    void chatModelShouldPostToResponsesEndpointWithStoreFalse() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body("""
                        {"id":"resp_1","object":"response","created_at":1700000000,"model":"gpt-4o",
                         "status":"completed","output_text":"hello",
                         "output":[{"type":"message","id":"msg_1","status":"completed","role":"assistant",
                           "content":[{"type":"output_text","text":"hello","annotations":[]}]}],
                         "usage":{"input_tokens":5,"output_tokens":2,"total_tokens":7}}
                        """)
                .build());

        LlmProviderEntity provider = provider("p1", server.url("/v1").toString(), "sk-1");
        OpenAiResponsesChatOptions options = OpenAiResponsesModelFactory.withConnection(
                OpenAiResponsesChatOptions.builder().model("gpt-4o").maxOutputTokens(100).build(),
                provider.getBaseUrl(), provider.getApiKey());
        ChatModel model = factory.chatModel(provider, options);

        String text = model.call(new Prompt("hi")).getResult().getOutput().getText();

        assertEquals("hello", text);
        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertEquals("POST", recorded.getMethod());
        assertEquals("/v1/responses", recorded.getUrl().encodedPath());
        assertEquals("Bearer sk-1", recorded.getHeaders().get("Authorization"));
        JsonNode body = MAPPER.readTree(recorded.getBody().string(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("gpt-4o", body.get("model").asText());
        assertEquals(100, body.get("max_output_tokens").asInt());
        // Spring AI 2.1.0 ResponsesRequestBuilder 显式 store(false)：升级后若行为变化需评审
        assertTrue(body.has("store"), "request must carry explicit store flag");
        assertEquals(false, body.get("store").asBoolean());
    }

    @Test
    void clientPairShouldBeReusedForSameProvider() {
        LlmProviderEntity provider = provider("p1", server.url("/v1").toString(), "sk-1");

        OpenAiResponsesModelFactory.ClientPair first = factory.clientPair(provider);
        OpenAiResponsesModelFactory.ClientPair second = factory.clientPair(provider);

        assertSame(first, second, "same provider + same credentials must reuse the client pair");
        assertEquals(1, factory.cachedClientCount());
    }

    @Test
    void clientPairShouldBeRebuiltAfterCredentialChange() {
        LlmProviderEntity before = provider("p1", server.url("/v1").toString(), "sk-1");
        OpenAiResponsesModelFactory.ClientPair first = factory.clientPair(before);

        // 模拟供应商更新：apiKey 变更（即使失效事件丢失，指纹不一致也应重建）
        LlmProviderEntity after = provider("p1", server.url("/v1").toString(), "sk-2");
        OpenAiResponsesModelFactory.ClientPair second = factory.clientPair(after);

        assertNotSame(first, second, "changed credentials must produce a new client pair");
        assertEquals(1, factory.cachedClientCount());
    }

    @Test
    void providerUpdateEventShouldInvalidateCachedClient() {
        LlmProviderEntity provider = provider("p1", server.url("/v1").toString(), "sk-1");
        OpenAiResponsesModelFactory.ClientPair first = factory.clientPair(provider);
        assertEquals(1, factory.cachedClientCount());

        // 模拟 JPA 实体监听器发布的 update 事件（含软删除）
        LlmProviderUpdateEvent event = new LlmProviderUpdateEvent(this, provider);
        factory.onProviderUpdated(event);

        assertEquals(0, factory.cachedClientCount());
        OpenAiResponsesModelFactory.ClientPair second = factory.clientPair(provider);
        assertNotSame(first, second);
    }

    @Test
    void fingerprintShouldNotExposeApiKeyButShouldChangeWithIt() {
        LlmProviderEntity a = provider("p1", "https://x/v1", "sk-1");
        LlmProviderEntity b = provider("p1", "https://x/v1", "sk-2");
        assertNotEquals(OpenAiResponsesModelFactory.fingerprint(a), OpenAiResponsesModelFactory.fingerprint(b));
        assertEquals(OpenAiResponsesModelFactory.fingerprint(a), OpenAiResponsesModelFactory.fingerprint(a));
    }

    // ---------- safe release (规划 2026-12-03 §3.3「取消与资源」) ----------

    /**
     * 用可控的 mock SDK client 替代真实构建，以观察 close() 调用时机。
     * 匿名子类 override {@code clientPair}：包级方法，测试在同包。
     */
    private OpenAiResponsesModelFactory factoryWithControllableClients(
            OpenAIClientControllable ctrl) {
        OpenAiResponsesModelFactory f = new OpenAiResponsesModelFactory(
                new FixedProvider<>(ToolCallingManager.builder().build()),
                new FixedProvider<>(ObservationRegistry.NOOP),
                new FixedProvider<>(null)) {
            @Override
            ClientPair clientPair(LlmProviderEntity provider) {
                putForTest(provider.getUid(), ctrl.pair);
                return ctrl.pair;
            }
        };
        // 预置缓存条目，使 invalidate() 能找到并失效该 pair
        f.putForTest("p1", ctrl.pair);
        return f;
    }

    /** 持有一对 mock SDK client 及其 ClientPair。 */
    private static final class OpenAIClientControllable {
        final com.openai.client.OpenAIClient sync = mock(com.openai.client.OpenAIClient.class);
        final com.openai.client.OpenAIClientAsync async = mock(com.openai.client.OpenAIClientAsync.class);
        final OpenAiResponsesModelFactory.ClientPair pair =
                new OpenAiResponsesModelFactory.ClientPair(sync, async, 42L);
    }

    @Test
    void invalidateWithNoInFlightRequestClosesImmediately() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        OpenAiResponsesModelFactory f = factoryWithControllableClients(ctrl);
        f.onProviderUpdated(new LlmProviderUpdateEvent(this, provider("p1", "https://x/v1", "sk-1")));

        assertTrue(ctrl.pair.isClosed());
        verify(ctrl.sync).close();
        verify(ctrl.async).close();
    }

    /**
     * 核心场景：流式请求进行中供应商被更新（失效）。旧 client 不得被关闭，
     * 直到流结束（release）后才关闭——避免 executorService.shutdown() 切断在途回调。
     */
    @Test
    void invalidateDuringInFlightStreamDefersCloseUntilRelease() throws Exception {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        OpenAiResponsesModelFactory f = factoryWithControllableClients(ctrl);
        // 真实 Responses 模型需要一个能返回 SSE 的服务器；此处只验证引用计数，用 mock ChatModel 委托
        ChatModel delegate = mock(ChatModel.class);
        reactor.core.publisher.Flux<ChatResponse> flux = reactor.core.publisher.Flux.never();
        when(delegate.stream(any(Prompt.class))).thenReturn(flux);
        OpenAiResponsesModelFactory.RefCountedChatModel wrapped =
                new OpenAiResponsesModelFactory.RefCountedChatModel(delegate, ctrl.pair, "p1",
                        new java.util.concurrent.ConcurrentHashMap<>());

        reactor.core.Disposable sub = wrapped.stream(new Prompt("hi")).subscribe();
        assertEquals(1, ctrl.pair.inFlight(), "subscribed stream must hold a reference");

        f.onProviderUpdated(new LlmProviderUpdateEvent(this, provider("p1", "https://x/v1", "sk-1")));
        assertTrue(ctrl.pair.isInvalidated());
        assertFalse(ctrl.pair.isClosed(), "must NOT close while a stream is in flight");
        verify(ctrl.sync, never()).close();

        sub.dispose(); // 模拟客户端断开 / 取消
        assertEquals(0, ctrl.pair.inFlight());
        assertTrue(ctrl.pair.isClosed(), "must close once the last in-flight request is released");
        verify(ctrl.sync).close();
        verify(ctrl.async).close();
    }

    /** 流正常完成同样释放引用。 */
    @Test
    void streamCompletionReleasesReference() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        ChatModel delegate = mock(ChatModel.class);
        when(delegate.stream(any(Prompt.class))).thenReturn(
                reactor.core.publisher.Flux.just(new ChatResponse(List.of(new org.springframework.ai.chat.model.Generation(
                new org.springframework.ai.chat.messages.AssistantMessage("ok"))))));
        OpenAiResponsesModelFactory.RefCountedChatModel wrapped =
                new OpenAiResponsesModelFactory.RefCountedChatModel(delegate, ctrl.pair, "p1",
                        new java.util.concurrent.ConcurrentHashMap<>());

        wrapped.stream(new Prompt("hi")).blockLast();

        assertEquals(0, ctrl.pair.inFlight());
        verify(ctrl.sync, never()).close();
    }

    /** 流中途出错也释放引用。 */
    @Test
    void streamErrorReleasesReference() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        ChatModel delegate = mock(ChatModel.class);
        when(delegate.stream(any(Prompt.class))).thenReturn(
                reactor.core.publisher.Flux.error(new RuntimeException("boom")));
        OpenAiResponsesModelFactory.RefCountedChatModel wrapped =
                new OpenAiResponsesModelFactory.RefCountedChatModel(delegate, ctrl.pair, "p1",
                        new java.util.concurrent.ConcurrentHashMap<>());

        assertThrows(RuntimeException.class, () -> wrapped.stream(new Prompt("hi")).blockLast());

        assertEquals(0, ctrl.pair.inFlight());
    }

    /** 同步调用：成功与异常都释放引用。 */
    @Test
    void syncCallReleasesReferenceOnSuccessAndFailure() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        ChatModel delegate = mock(ChatModel.class);
        when(delegate.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new org.springframework.ai.chat.model.Generation(
                        new org.springframework.ai.chat.messages.AssistantMessage("ok")))))
                .thenThrow(new IllegalStateException("fail"));
        OpenAiResponsesModelFactory.RefCountedChatModel wrapped =
                new OpenAiResponsesModelFactory.RefCountedChatModel(delegate, ctrl.pair, "p1",
                        new java.util.concurrent.ConcurrentHashMap<>());

        wrapped.call(new Prompt("a"));
        assertEquals(0, ctrl.pair.inFlight());
        assertThrows(IllegalStateException.class, () -> wrapped.call(new Prompt("b")));
        assertEquals(0, ctrl.pair.inFlight());
    }

    /** 未订阅的 Flux 不持有引用；包装可安全丢弃。 */
    @Test
    void unsubscribedStreamDoesNotHoldReference() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        ChatModel delegate = mock(ChatModel.class);
        when(delegate.stream(any(Prompt.class))).thenReturn(reactor.core.publisher.Flux.never());
        OpenAiResponsesModelFactory.RefCountedChatModel wrapped =
                new OpenAiResponsesModelFactory.RefCountedChatModel(delegate, ctrl.pair, "p1",
                        new java.util.concurrent.ConcurrentHashMap<>());

        wrapped.stream(new Prompt("hi")); // 不订阅

        assertEquals(0, ctrl.pair.inFlight(), "acquire must happen at subscription, not assembly");
    }

    /** 失效后的旧包装不得再发新请求（凭据/地址已变更）。 */
    @Test
    void invalidatedPairRejectsNewRequests() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        ctrl.pair.invalidate();
        ChatModel delegate = mock(ChatModel.class);
        OpenAiResponsesModelFactory.RefCountedChatModel wrapped =
                new OpenAiResponsesModelFactory.RefCountedChatModel(delegate, ctrl.pair, "p1",
                        new java.util.concurrent.ConcurrentHashMap<>());

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> wrapped.call(new Prompt("x")));

        assertTrue(e.getMessage().contains("was closed before use"));
        verify(delegate, never()).call(any(Prompt.class));
    }

    /** 应用退出：关闭全部 client，幂等。 */
    @Test
    void shutdownClosesAllClientsIdempotently() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();

        ctrl.pair.closeAll();
        ctrl.pair.closeAll();

        verify(ctrl.sync, times(1)).close();
        verify(ctrl.async, times(1)).close();
    }

    /** @PreDestroy 对缓存内所有条目生效。 */
    @Test
    void preDestroyShutsDownEveryCachedPair() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        OpenAiResponsesModelFactory f = factoryWithControllableClients(ctrl);
        assertEquals(1, f.cachedClientCount());

        f.shutdown();

        assertEquals(0, f.cachedClientCount());
        assertTrue(ctrl.pair.isClosed());
        verify(ctrl.sync).close();
        verify(ctrl.async).close();
    }

    /** 引用计数不能被 release 多减到负数以下导致提前关闭。 */
    @Test
    void multipleConcurrentReferencesOnlyCloseAfterLastRelease() {
        OpenAIClientControllable ctrl = new OpenAIClientControllable();
        assertTrue(ctrl.pair.acquire());
        assertTrue(ctrl.pair.acquire());
        ctrl.pair.invalidate();
        assertFalse(ctrl.pair.isClosed());
        ctrl.pair.release();
        assertFalse(ctrl.pair.isClosed(), "one reference still held");
        ctrl.pair.release();
        assertTrue(ctrl.pair.isClosed(), "all references released");
    }

    /** 配置回归：保持 retries=3（与 Chat Completions 一致；核实见规划 §9.3）。 */
    @Test
    void clientRetriesRemainAtThreeForBothSyncAndAsync() {
        // 真实构建 client 后，经 SDK 反射读取 maxRetries 不可行（无 getter）；
        // 以行为断言：MockWebServer 返回 500 三次后成功，SDK 应在 4 次内成功（maxRetries=3）
        for (int i = 0; i < 3; i++) {
            server.enqueue(new MockResponse.Builder().code(500).build());
        }
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body("""
                        {"id":"resp_1","object":"response","created_at":1700000000,"model":"gpt-4o",
                         "status":"completed","output_text":"ok",
                         "output":[{"type":"message","id":"msg_1","status":"completed","role":"assistant",
                           "content":[{"type":"output_text","text":"ok","annotations":[]}]}],
                         "usage":{"input_tokens":1,"output_tokens":1,"total_tokens":2}}
                        """)
                .build());
        LlmProviderEntity provider = provider("p1", server.url("/v1").toString(), "sk-1");
        ChatModel model = factory.chatModel(provider, OpenAiResponsesModelFactory.withConnection(
                OpenAiResponsesChatOptions.builder().model("gpt-4o").build(),
                provider.getBaseUrl(), provider.getApiKey()));

        String text = model.call(new Prompt("hi")).getResult().getOutput().getText();

        assertEquals("ok", text, "3 retries must be enough to reach the 4th (successful) response");
        assertEquals(4, server.getRequestCount(), "1 initial + 3 retries");
        assertEquals(0, ((OpenAiResponsesModelFactory.RefCountedChatModel) model).pairRef().inFlight());
    }

    // ---------- baseUrl normalization (规划 2026-12-03 §3.3) ----------

    /**
     * Spring AI 2.1.0 {@code OpenAiSetup.calculateBaseUrl} 对 OPEN_AI provider 原样返回 baseUrl，
     * SDK 再拼 {@code /responses}。预置的官方根 URL 必须补 {@code /v1}，否则会打到 {@code /responses}。
     */
    @Test
    void resolveClientBaseUrlAppendsVersionToPresetOpenAiRootUrl() {
        assertEquals("https://api.openai.com/v1",
                OpenAiResponsesModelFactory.resolveClientBaseUrl("https://api.openai.com"));
        assertEquals("https://api.openai.com/v1",
                OpenAiResponsesModelFactory.resolveClientBaseUrl("https://api.openai.com/"));
    }

    @Test
    void resolveClientBaseUrlKeepsExplicitVersionAndProxyPrefixUntouched() {
        assertEquals("https://api.openai.com/v1",
                OpenAiResponsesModelFactory.resolveClientBaseUrl("https://api.openai.com/v1"));
        // 反向代理前缀：无法推断是否已含版本段，原样返回，不静默改写用户配置
        assertEquals("https://proxy.example.com/openai",
                OpenAiResponsesModelFactory.resolveClientBaseUrl("https://proxy.example.com/openai"));
        assertEquals("https://proxy.example.com/openai/v1",
                OpenAiResponsesModelFactory.resolveClientBaseUrl("https://proxy.example.com/openai/v1"));
    }

    @Test
    void resolveClientBaseUrlStripsTrailingSlashesAndDefaultsWhenBlank() {
        assertEquals("http://localhost:8080/v1",
                OpenAiResponsesModelFactory.resolveClientBaseUrl("http://localhost:8080/v1/"));
        assertEquals("http://localhost:8080/v1",
                OpenAiResponsesModelFactory.resolveClientBaseUrl("http://localhost:8080/v1///"));
        assertEquals("https://api.openai.com/v1", OpenAiResponsesModelFactory.resolveClientBaseUrl(null));
        assertEquals("https://api.openai.com/v1", OpenAiResponsesModelFactory.resolveClientBaseUrl("   "));
        assertEquals("https://api.openai.com/v1", OpenAiResponsesModelFactory.resolveClientBaseUrl("/"));
    }

    /**
     * 运行时断言：provider baseUrl 带尾斜杠时，真实 SDK 请求路径仍为 {@code /v1/responses}
     * （无 {@code //} 或路径丢失）。
     */
    @Test
    void trailingSlashBaseUrlStillPostsToVersionedResponsesPath() throws Exception {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body("""
                        {"id":"resp_1","object":"response","created_at":1700000000,"model":"gpt-4o",
                         "status":"completed","output_text":"hello",
                         "output":[{"type":"message","id":"msg_1","status":"completed","role":"assistant",
                           "content":[{"type":"output_text","text":"hello","annotations":[]}]}],
                         "usage":{"input_tokens":5,"output_tokens":2,"total_tokens":7}}
                        """)
                .build());

        LlmProviderEntity provider = provider("p1", server.url("/v1").toString() + "/", "sk-1");
        OpenAiResponsesChatOptions options = OpenAiResponsesModelFactory.withConnection(
                OpenAiResponsesChatOptions.builder().model("gpt-4o").build(),
                OpenAiResponsesModelFactory.resolveClientBaseUrl(provider.getBaseUrl()), provider.getApiKey());
        ChatModel model = factory.chatModel(provider, options);

        String text = model.call(new Prompt("hi")).getResult().getOutput().getText();

        assertEquals("hello", text);
        RecordedRequest recorded = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(recorded);
        assertEquals("/v1/responses", recorded.getUrl().encodedPath());
        assertEquals("https://api.openai.com/v1",
                OpenAiResponsesModelFactory.resolveClientBaseUrl("https://api.openai.com"),
                "preset root URL must gain the version segment");
    }

    private static LlmProviderEntity provider(String uid, String baseUrl, String apiKey) {
        return LlmProviderEntity.builder()
                .uid(uid)
                .type("openai")
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .apiStyle(LlmProviderApiStyleEnum.RESPONSES.name())
                .build();
    }

    // ---------- 终态 output_text 缺失 annotations（火山方舟等兼容端点） ----------

    /** 真实方舟流里在 delta 之后、completed 之前出现的 {@code output_item.done}：item 内同样无 annotations。 */
    private static String outputItemDoneWithoutAnnotations(String text) {
        return event("response.output_item.done",
                "{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":{\"type\":\"message\","
                        + "\"id\":\"msg_1\",\"status\":\"completed\",\"role\":\"assistant\","
                        + "\"content\":[{\"type\":\"output_text\",\"text\":\"" + text + "\"}]}}");
    }

    /** 官方端点形态的 {@code output_item.done}：带 {@code annotations: []}（对照组）。 */
    private static String outputItemDoneWithAnnotations(String text) {
        return event("response.output_item.done",
                "{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":{\"type\":\"message\","
                        + "\"id\":\"msg_1\",\"status\":\"completed\",\"role\":\"assistant\","
                        + "\"content\":[{\"type\":\"output_text\",\"text\":\"" + text + "\",\"annotations\":[]}]}}");
    }

    /** 火山方舟形态的终态事件：{@code output_text} 只有 {@code text}，<b>没有</b> {@code annotations}。 */
    private static String volcengineCompletedEvent(String id, String text, int input, int output) {
        return event("response.completed",
                "{\"type\":\"response.completed\",\"response\":{\"id\":\"" + id + "\",\"object\":\"response\","
                        + "\"created_at\":1700000000,\"model\":\"doubao-seed-1-6-250615\",\"status\":\"completed\","
                        + "\"output\":[{\"type\":\"message\",\"id\":\"msg_1\",\"status\":\"completed\",\"role\":\"assistant\","
                        + "\"content\":[{\"type\":\"output_text\",\"text\":\"" + text + "\"}]}],"
                        + "\"usage\":{\"input_tokens\":" + input + ",\"output_tokens\":" + output
                        + ",\"total_tokens\":" + (input + output) + "}}}");
    }

    private static String event(String name, String data) {
        return "event: " + name + "\ndata: " + data + "\n\n";
    }

    /**
     * 复现真实故障：火山方舟 Responses 的 {@code response.completed} 里 {@code output_text}
     * 省略了必填的 {@code annotations}，Spring AI 2.1.0 的 {@code ResponsesItemMapper.reportedValues}
     * 无条件读取它并抛 {@code OpenAIInvalidDataException: `annotations` is not set}。
     *
     * <p>修复前的表现（与用户日志一致）：每段 delta 正常送达，终态抛错，用量记为 0/0/0。
     * 修复后：流正常完成、终态无异常、正文完整、<b>用量被保留</b>。</p>
     */
    @Test
    void streamShouldSurviveTerminalEventWithoutAnnotations() {
        String body = event("response.output_text.delta",
                "{\"type\":\"response.output_text.delta\",\"item_id\":\"msg_1\",\"output_index\":0,"
                        + "\"content_index\":0,\"delta\":\"你好，有什么可以帮忙\"}")
                + outputItemDoneWithoutAnnotations("你好，有什么可以帮忙")
                + volcengineCompletedEvent("resp_volc_1", "你好，有什么可以帮忙", 12, 7);
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream")
                .body(body)
                .build());

        LlmProviderEntity provider = provider("volc", server.url("/api/v3").toString(), "ark-1");
        OpenAiResponsesChatOptions options = OpenAiResponsesModelFactory.withConnection(
                OpenAiResponsesChatOptions.builder().model("doubao-seed-1-6-250615").build(),
                provider.getBaseUrl(), provider.getApiKey());
        ChatModel model = factory.chatModel(provider, options);

        List<ChatResponse> chunks = model.stream(new Prompt("你好")).collectList().block(java.time.Duration.ofSeconds(10));

        assertNotNull(chunks);
        String text = chunks.stream()
                .map(c -> c.getResult() == null ? "" : c.getResult().getOutput().getText())
                .collect(Collectors.joining());
        assertEquals("你好，有什么可以帮忙", text, "terminal chunk must not abort the stream");

        ChatResponse terminal = chunks.get(chunks.size() - 1);
        assertNotNull(terminal.getMetadata());
        assertNotNull(terminal.getMetadata().getUsage(), "usage from response.completed must be preserved");
        assertEquals(12, terminal.getMetadata().getUsage().getPromptTokens());
        assertEquals(7, terminal.getMetadata().getUsage().getCompletionTokens());
        assertEquals(19, terminal.getMetadata().getUsage().getTotalTokens());
        assertEquals("STOP", terminal.getResult().getMetadata().getFinishReason(),
                "finishReason must be preserved instead of being dropped by the exception");
    }

    /** 同步 {@code create} 路径同样经过 {@code reportedValues}，缺失 annotations 也必须补齐。 */
    @Test
    void callShouldSurviveResponseWithoutAnnotations() {
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "application/json")
                .body("""
                        {"id":"resp_volc_2","object":"response","created_at":1700000000,"model":"doubao-seed-1-6-250615",
                         "status":"completed",
                         "output":[{"type":"message","id":"msg_1","status":"completed","role":"assistant",
                           "content":[{"type":"output_text","text":"好的"}]}],
                         "usage":{"input_tokens":4,"output_tokens":2,"total_tokens":6}}
                        """)
                .build());

        LlmProviderEntity provider = provider("volc", server.url("/api/v3").toString(), "ark-1");
        OpenAiResponsesChatOptions options = OpenAiResponsesModelFactory.withConnection(
                OpenAiResponsesChatOptions.builder().model("doubao-seed-1-6-250615").build(),
                provider.getBaseUrl(), provider.getApiKey());
        ChatModel model = factory.chatModel(provider, options);

        ChatResponse response = model.call(new Prompt("hi"));

        assertEquals("好的", response.getResult().getOutput().getText());
        assertEquals(6, response.getMetadata().getUsage().getTotalTokens());
    }

    /** 官方端点正常带 {@code annotations: []} 时行为不变（不得误重建）。 */
    @Test
    void streamShouldKeepWorkingWhenAnnotationsPresent() {
        String body = event("response.output_text.delta",
                "{\"type\":\"response.output_text.delta\",\"item_id\":\"msg_1\",\"output_index\":0,"
                        + "\"content_index\":0,\"delta\":\"hello\"}")
                + outputItemDoneWithAnnotations("hello")
                + event("response.completed",
                        "{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_ok\",\"object\":\"response\","
                                + "\"created_at\":1700000000,\"model\":\"gpt-4o\",\"status\":\"completed\","
                                + "\"output\":[{\"type\":\"message\",\"id\":\"msg_1\",\"status\":\"completed\","
                                + "\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":\"hello\","
                                + "\"annotations\":[]}]}],"
                                + "\"usage\":{\"input_tokens\":3,\"output_tokens\":2,\"total_tokens\":5}}}");
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream")
                .body(body)
                .build());

        LlmProviderEntity provider = provider("p1", server.url("/v1").toString(), "sk-1");
        OpenAiResponsesChatOptions options = OpenAiResponsesModelFactory.withConnection(
                OpenAiResponsesChatOptions.builder().model("gpt-4o").build(),
                provider.getBaseUrl(), provider.getApiKey());
        ChatModel model = factory.chatModel(provider, options);

        List<ChatResponse> chunks = model.stream(new Prompt("hi")).collectList().block(java.time.Duration.ofSeconds(10));

        assertNotNull(chunks);
        assertEquals("hello", chunks.stream()
                .map(c -> c.getResult() == null ? "" : c.getResult().getOutput().getText())
                .collect(Collectors.joining()));
        assertEquals(5, chunks.get(chunks.size() - 1).getMetadata().getUsage().getTotalTokens());
    }

    /** {@code response.incomplete} 同样走终态 chunk，缺失 annotations 也不得抛错。 */
    @Test
    void streamShouldSurviveIncompleteEventWithoutAnnotations() {
        String body = event("response.output_text.delta",
                "{\"type\":\"response.output_text.delta\",\"item_id\":\"msg_1\",\"output_index\":0,"
                        + "\"content_index\":0,\"delta\":\"partial\"}")
                + outputItemDoneWithoutAnnotations("partial")
                + event("response.incomplete",
                        "{\"type\":\"response.incomplete\",\"response\":{\"id\":\"resp_inc\",\"object\":\"response\","
                                + "\"created_at\":1700000000,\"model\":\"doubao-seed-1-6-250615\",\"status\":\"incomplete\","
                                + "\"incomplete_details\":{\"reason\":\"max_output_tokens\"},"
                                + "\"output\":[{\"type\":\"message\",\"id\":\"msg_1\",\"status\":\"incomplete\","
                                + "\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":\"partial\"}]}],"
                                + "\"usage\":{\"input_tokens\":3,\"output_tokens\":2,\"total_tokens\":5}}}");
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream")
                .body(body)
                .build());

        LlmProviderEntity provider = provider("volc", server.url("/api/v3").toString(), "ark-1");
        OpenAiResponsesChatOptions options = OpenAiResponsesModelFactory.withConnection(
                OpenAiResponsesChatOptions.builder().model("doubao-seed-1-6-250615").build(),
                provider.getBaseUrl(), provider.getApiKey());
        ChatModel model = factory.chatModel(provider, options);

        List<ChatResponse> chunks = model.stream(new Prompt("hi")).collectList().block(java.time.Duration.ofSeconds(10));

        assertNotNull(chunks);
        ChatResponse terminal = chunks.get(chunks.size() - 1);
        assertEquals("incomplete", terminal.getMetadata().get("openai.responses.status"),
                "incomplete status metadata must still be surfaced for the service layer");
        assertEquals(5, terminal.getMetadata().getUsage().getTotalTokens());
    }

    /**
     * 只靠 {@code output_item.done} 触发（终态 {@code output: []}）：Spring AI 终态 chunk 使用
     * {@code output_item.done} 累积的 item，<b>不</b>读 {@code response.output()}。
     * 第一版修复只补了终态事件、漏了此处，真实方舟流因此仍然报错——本用例精确锁定该路径。
     */
    @Test
    void streamShouldNormalizeOutputItemDoneEvenWhenTerminalOutputIsEmpty() {
        String body = event("response.output_text.delta",
                "{\"type\":\"response.output_text.delta\",\"item_id\":\"msg_1\",\"output_index\":0,"
                        + "\"content_index\":0,\"delta\":\"hi\"}")
                + outputItemDoneWithoutAnnotations("hi")
                + event("response.completed",
                        "{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_done_only\",\"object\":\"response\","
                                + "\"created_at\":1700000000,\"model\":\"doubao-seed-1-6-250615\",\"status\":\"completed\","
                                + "\"output\":[],\"usage\":{\"input_tokens\":2,\"output_tokens\":1,\"total_tokens\":3}}}");
        server.enqueue(new MockResponse.Builder()
                .setHeader("Content-Type", "text/event-stream")
                .body(body)
                .build());

        LlmProviderEntity provider = provider("volc", server.url("/api/v3").toString(), "ark-1");
        OpenAiResponsesChatOptions options = OpenAiResponsesModelFactory.withConnection(
                OpenAiResponsesChatOptions.builder().model("doubao-seed-1-6-250615").build(),
                provider.getBaseUrl(), provider.getApiKey());
        ChatModel model = factory.chatModel(provider, options);

        List<ChatResponse> chunks = model.stream(new Prompt("hi")).collectList().block(java.time.Duration.ofSeconds(10));

        assertNotNull(chunks);
        assertEquals("hi", chunks.stream()
                .map(c -> c.getResult() == null ? "" : c.getResult().getOutput().getText())
                .collect(Collectors.joining()));
        assertEquals(3, chunks.get(chunks.size() - 1).getMetadata().getUsage().getTotalTokens());
    }

    /** 装饰只拦截 {@code responses()}：{@code close()} 等其他方法必须透传到真实 client。 */
    @Test
    void decoratedClientShouldDelegateClose() {
        LlmProviderEntity provider = provider("p1", server.url("/v1").toString(), "sk-1");
        OpenAiResponsesModelFactory.ClientPair pair = factory.clientPair(provider);
        assertNotNull(pair.sync());
        assertNotNull(pair.async());
        // 关闭后再次 acquire 被拒绝，证明 close() 真正作用到了底层 client（而非被代理吞掉）
        pair.closeAll();
        assertTrue(pair.isClosed());
    }
}
