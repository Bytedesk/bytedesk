/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 21:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.openai;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.AbstractOpenAiOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatModel;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.ai.openai.setup.OpenAiSetup;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.event.LlmProviderCreateEvent;
import com.bytedesk.ai.llm_provider.event.LlmProviderUpdateEvent;
import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientAsync;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

/**
 * OpenAI Responses API 模型工厂（与 {@link OpenAiCompatibleModelFactory} 平行）。
 *
 * <p>
 * Spring AI 2.1.0 的 {@code OpenAiResponsesChatModel} 必须持有官方 SDK 的
 * {@code OpenAIClient}/{@code OpenAIClientAsync}，无法复用基于 RestClient 的 Chat Completions 工厂。
 * 本工厂负责：
 * </p>
 * <ol>
 * <li>把供应商连接信息（baseUrl/apiKey）写入 Responses options；</li>
 * <li>按供应商 UID 复用一对 sync/async SDK client —— 本服务每条消息都会按 Robot 配置建动态
 * {@code ChatModel}，若每次 {@code .build()} 都自动建两套 OkHttp client，会造成连接池/线程资源泄漏；
 * client 的连接参数由 {@link OpenAiSetup#setupSyncClient} / {@link OpenAiSetup#setupAsyncClient}
 * 公共方法构建（与 Spring AI 自动配置一致）；</li>
 * <li>在供应商新建/更新（含软删除）时失效对应 client，保证凭据/地址变更后立即生效。</li>
 * </ol>
 *
 * <p>
 * 缓存 key 只用 provider UID，<b>不包含明文 API Key</b>；为防止事件丢失导致旧凭据残留，
 * 另记录连接指纹（baseUrl + apiKey 的哈希），命中时若指纹不一致则重建 client。
 * 首次创建使用 {@link ConcurrentMap#computeIfAbsent} 保证同一 provider 并发只初始化一组 client。
 * </p>
 *
 * <p>
 * <b>安全释放</b>（规划 2026-12-03 §3.3「取消与资源」）：SDK 的 {@code close()} 会
 * {@code executorService.shutdown()} 并清空连接池，若在在途请求进行中关闭会中断其回调。因此
 * {@link ClientPair} 带引用计数：{@link #chatModel} 返回的包装模型在每次 {@code call}/{@code stream}
 * 期间持有引用，失效时若仍有在途请求则延迟到最后一个引用释放再关闭；应用退出时由
 * {@link PreDestroy} 关闭全部（此时在途请求即将随进程终止）。sync 与 async client 由
 * {@code OpenAiSetup} 分别构建、各持独立连接池，须分别关闭。
 * </p>
 *
 * 规划：docs/plans/2026-12-01-openai-responses-api-opt-in-plan.md §3.3；
 * 多厂商 Responses 链路（智谱 / DeepSeek / 方舟 / 百炼）复用本工厂，baseUrl 按 provider 类型归一化，
 * 见 {@link ResponsesApiStyleSupport}。
 *
 * @author bytedesk.com
 */
@Slf4j
@Component
public class OpenAiResponsesModelFactory {

    /**
     * sync + async SDK client 对，带在途请求引用计数。
     *
     * <p>失效与关闭解耦：{@link #invalidate} 只置标记，真正 {@code close()} 发生在标记失效
     * <b>且</b>引用归零时——无论谁先到。这保证供应商更新后新请求立即用新 client，而旧 client
     * 上仍在进行的流式请求不会被中途切断。</p>
     */
    static final class ClientPair {

        private final OpenAIClient sync;

        private final OpenAIClientAsync async;

        private final long fingerprint;

        private final AtomicInteger inFlight = new AtomicInteger();

        private final AtomicBoolean invalidated = new AtomicBoolean();

        private final AtomicBoolean closed = new AtomicBoolean();

        ClientPair(OpenAIClient sync, OpenAIClientAsync async, long fingerprint) {
            this.sync = sync;
            this.async = async;
            this.fingerprint = fingerprint;
        }

        OpenAIClient sync() {
            return sync;
        }

        OpenAIClientAsync async() {
            return async;
        }

        long fingerprint() {
            return fingerprint;
        }

        /**
         * 请求开始：增加引用。若 client 已被关闭，或已被标记失效（凭据/地址已变更，不应再发新请求），
         * 则拒绝，由调用方重建。
         */
        boolean acquire() {
            if (closed.get() || invalidated.get()) {
                return false;
            }
            inFlight.incrementAndGet();
            if (closed.get() || invalidated.get()) {
                // 与 invalidate/closeAll 竞争：回退引用并拒绝，由调用方重建 client
                inFlight.decrementAndGet();
                return false;
            }
            return true;
        }

        /** 请求结束（成功/失败/取消）：减少引用；若已失效且归零则关闭。 */
        void release() {
            if (inFlight.decrementAndGet() <= 0 && invalidated.get()) {
                closeQuietly("released after invalidation");
            }
        }

        int inFlight() {
            return inFlight.get();
        }

        boolean isInvalidated() {
            return invalidated.get();
        }

        boolean isClosed() {
            return closed.get();
        }

        /** 标记失效；无在途请求时立即关闭，否则由最后一个 release 关闭。 */
        void invalidate() {
            invalidated.set(true);
            if (inFlight.get() <= 0) {
                closeQuietly("invalidated with no in-flight request");
            }
        }

        /** 无条件关闭（应用退出）；用 closed 标志保证幂等。 */
        void closeAll() {
            closeQuietly("application shutdown");
        }

        private void closeQuietly(String reason) {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            log.info("Closing OpenAI Responses SDK clients ({})", reason);
            try {
                sync.close();
            } catch (Exception e) {
                log.warn("Failed to close sync OpenAI Responses client", e);
            }
            try {
                async.close();
            } catch (Exception e) {
                log.warn("Failed to close async OpenAI Responses client", e);
            }
        }
    }

    private final ConcurrentMap<String, ClientPair> clients = new ConcurrentHashMap<>();

    private final ToolCallingManager toolCallingManager;

    private final ObservationRegistry observationRegistry;

    private final MeterRegistry meterRegistry;

    public OpenAiResponsesModelFactory(
            ObjectProvider<ToolCallingManager> toolCallingManagerProvider,
            ObjectProvider<ObservationRegistry> observationRegistryProvider,
            ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this.toolCallingManager = toolCallingManagerProvider.getIfAvailable(() -> ToolCallingManager.builder().build());
        this.observationRegistry = observationRegistryProvider.getIfAvailable(ObservationRegistry::create);
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
    }

    /**
     * 把供应商连接信息写入 options（仅覆盖非空值）。
     */
    public static OpenAiResponsesChatOptions withConnection(OpenAiResponsesChatOptions options,
            String baseUrl, String apiKey) {
        OpenAiResponsesChatOptions.Builder builder = options.mutate();
        if (baseUrl != null) {
            builder.baseUrl(baseUrl);
        }
        if (apiKey != null) {
            builder.apiKey(apiKey);
        }
        return builder.build();
    }

    /**
     * 组装 Responses ChatModel：options 内已含连接信息与请求级 toolCallbacks/toolContext，
     * client 由供应商 UID 复用。
     *
     * <p>返回的是带引用计数的包装：每次 {@code call}/{@code stream} 期间持有 client 引用，
     * 使供应商失效时不会关闭在途请求正在使用的 client。</p>
     *
     * @param provider 供应商（决定复用哪一组 client）
     * @param options  已写入连接信息的 Responses options
     * @return Responses ChatModel
     * @throws IllegalStateException client 在请求前已被关闭（极端竞争），调用方应重试一次
     */
    public ChatModel chatModel(LlmProviderEntity provider, OpenAiResponsesChatOptions options) {
        ClientPair pair = clientPair(provider);
        ChatModel delegate = OpenAiResponsesChatModel.builder()
                .openAiClient(pair.sync())
                .openAiClientAsync(pair.async())
                .options(options)
                .toolCallingManager(toolCallingManager)
                .observationRegistry(observationRegistry)
                .meterRegistry(meterRegistry)
                .build();
        return new RefCountedChatModel(delegate, pair, provider.getUid(), clients);
    }

    /**
     * 引用计数包装：每次实际 {@code call}/{@code stream} 期间持有 client 引用（请求前后各
     * acquire/release 一次，二者严格配对）。流式用 {@code Flux.defer} 在<b>订阅时</b> acquire
     * （而非组装时），并用 {@code doFinally} 覆盖正常完成、错误与取消三种终止。
     *
     * <p>若请求前 client 已被关闭（失效与归零发生在 acquire 之前的极端竞争），抛
     * {@link IllegalStateException} 并移除旧条目，由调用方按统一错误链路处理；下一次请求重建。</p>
     */
    static final class RefCountedChatModel implements ChatModel {

        private final ChatModel delegate;

        private final ClientPair pair;

        private final String providerUid;

        private final ConcurrentMap<String, ClientPair> owner;

        RefCountedChatModel(ChatModel delegate, ClientPair pair, String providerUid,
                ConcurrentMap<String, ClientPair> owner) {
            this.delegate = delegate;
            this.pair = pair;
            this.providerUid = providerUid;
            this.owner = owner;
        }

        ChatModel delegate() {
            return delegate;
        }

        ClientPair pairRef() {
            return pair;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            ensureUsable();
            try {
                return delegate.call(prompt);
            } finally {
                pair.release();
            }
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            // 组装阶段不触碰 client：ChatClient 可能在未订阅前就丢弃 Flux
            return Flux.defer(() -> {
                ensureUsable();
                return delegate.stream(prompt).doFinally(signal -> pair.release());
            });
        }

        @Override
        public ChatOptions getOptions() {
            return delegate.getOptions();
        }

        private void ensureUsable() {
            if (!pair.acquire()) {
                owner.remove(providerUid, pair);
                throw new IllegalStateException("OpenAI Responses client for provider " + providerUid
                        + " was closed before use; the next request will rebuild it");
            }
        }
    }

    /**
     * 获取（或创建）供应商对应的 sync/async client 对。
     *
     * <p>
     * 连接参数取自 provider 实体而非请求级 options，使 client 与请求无关、可跨消息复用。
     * 先做一次无锁读命中（指纹一致直接返回），未命中再走 {@code computeIfAbsent}，保证同一 provider
     * 并发首次创建只初始化一组 client。指纹不一致（事件丢失导致旧条目残留）时先移除再重建。
     * </p>
     */
    ClientPair clientPair(LlmProviderEntity provider) {
        Objects.requireNonNull(provider, "provider must not be null");
        String uid = provider.getUid();
        long fingerprint = fingerprint(provider);
        ClientPair cached = clients.get(uid);
        if (cached != null && cached.fingerprint() == fingerprint && cached.sync() != null) {
            return cached;
        }
        if (cached != null) {
            // 事件失效遗漏的兜底：凭据/地址已变，丢弃旧 client 后重建
            clients.remove(uid, cached);
        }
        return clients.computeIfAbsent(uid, key -> buildClientPair(provider, fingerprint));
    }

    /**
     * computeIfAbsent 内部：仅在该 UID 无有效条目时构建（computeIfAbsent 已保证原子性）。
     */
    private ClientPair buildClientPair(LlmProviderEntity provider, long fingerprint) {
        ClientPair existing = clients.get(provider.getUid());
        if (existing != null && existing.fingerprint() == fingerprint && existing.sync() != null) {
            return existing;
        }
        String baseUrl = resolveClientBaseUrl(provider.getType(), provider.getBaseUrl());
        String apiKey = provider.getApiKey();
        log.info("Creating OpenAI Responses SDK clients for provider {} ({})", provider.getUid(), provider.getType());
        OpenAIClient sync = OpenAiSetup.setupSyncClient(
                baseUrl, apiKey, null, null, null, null,
                false, false, null,
                AbstractOpenAiOptions.DEFAULT_TIMEOUT, 3, null, Map.of(),
                observationRegistry, meterRegistry, List.of());
        OpenAIClientAsync async = OpenAiSetup.setupAsyncClient(
                baseUrl, apiKey, null, null, null, null,
                false, false, null,
                AbstractOpenAiOptions.DEFAULT_TIMEOUT, 3, null, Map.of(),
                observationRegistry, meterRegistry, List.of());
        // OpenAI 兼容端点（如火山方舟）的终态 output_text 可能省略必填的 annotations，
        // 而 Spring AI 2.1.0 的 ResponsesItemMapper 会无条件读取它。装饰 responses() 服务在
        // 终态到达 Spring AI 之前补齐，避免每段增量正常但终态抛 OpenAIInvalidDataException、
        // 用量与 finishReason 全部丢失。close()/其他服务不受影响。
        return new ClientPair(
                ResponsesNormalizationClientDecorator.decorate(sync),
                ResponsesNormalizationClientDecorator.decorate(async), fingerprint);
    }

    /**
     * 连接指纹：baseUrl + apiKey 的哈希，<b>不保存明文 key</b>。
     */
    static long fingerprint(LlmProviderEntity provider) {
        return Objects.hash(provider.getBaseUrl(), provider.getApiKey());
    }

    /** OpenAI 官方 API 根 URL（{@code providers.json} 预置的 openai.baseUrl，不含版本段）。 */
    static final String OPENAI_API_ROOT = ResponsesApiStyleSupport.OPENAI_API_ROOT;

    /** Spring AI 2.1.0 {@code OpenAiSetup.calculateBaseUrl} 对 OPEN_AI provider 在 baseUrl 为空时使用的默认值。 */
    static final String DEFAULT_BASE_URL = ResponsesApiStyleSupport.DEFAULT_OPENAI_BASE_URL;

    /**
     * 解析用于构建 SDK client 的 baseUrl（规划 2026-12-03 §3.3「baseUrl」）。
     *
     * <p>按 provider 类型归一化版本段（智谱 {@code /api/v1}、DeepSeek 根路径、方舟 {@code /api/v3}、
     * 百炼 {@code /api/v2}、OpenAI {@code /v1}），详见 {@link ResponsesApiStyleSupport#resolveResponsesBaseUrl}。</p>
     *
     * <p>本方法只影响 client 构建使用的地址，<b>不修改</b> provider 实体或已保存的 URL。</p>
     */
    static String resolveClientBaseUrl(String providerType, String baseUrl) {
        return ResponsesApiStyleSupport.resolveResponsesBaseUrl(providerType, baseUrl);
    }

    /**
     * OpenAI / OpenAI 兼容端点的 baseUrl 归一化（去尾斜杠、官方根 URL 补 {@code /v1}）。
     * 供未携带 provider 类型的调用方与测试使用。
     */
    static String resolveClientBaseUrl(String baseUrl) {
        return ResponsesApiStyleSupport.resolveOpenAiResponsesBaseUrl(baseUrl);
    }

    /**
     * 供应商新建时失效（下一次请求重新建 client）。
     */
    @EventListener
    public void onProviderCreated(LlmProviderCreateEvent event) {
        invalidate(event.getLlmProvider());
    }

    /**
     * 供应商更新时失效（含软删除：deleteByUid 走 save → 触发 update）。
     * 地址/API Key 变更后立即生效，避免旧凭据持续使用。
     */
    @EventListener
    public void onProviderUpdated(LlmProviderUpdateEvent event) {
        // 上游字段名为 lmProvider（历史拼写），保持一致
        invalidate(event.getLmProvider());
    }

    private void invalidate(LlmProviderEntity provider) {
        if (provider == null || provider.getUid() == null) {
            return;
        }
        ClientPair removed = clients.remove(provider.getUid());
        if (removed != null) {
            log.info("Invalidated OpenAI Responses SDK clients for provider {} (in-flight: {})",
                    provider.getUid(), removed.inFlight());
            // 有在途请求时延迟到最后一个 release 再关闭，避免切断正在进行的流
            removed.invalidate();
        }
    }

    /**
     * 应用退出：关闭全部 client。此时在途请求即将随进程终止，无需等待引用归零。
     */
    @PreDestroy
    void shutdown() {
        for (ClientPair pair : clients.values()) {
            pair.closeAll();
        }
        clients.clear();
        log.info("OpenAI Responses SDK clients shut down");
    }

    /**
     * 当前缓存的 client 组数（供测试/监控）。
     */
    int cachedClientCount() {
        return clients.size();
    }

    /** 直接写入缓存条目（仅供测试注入可控 client）。 */
    void putForTest(String uid, ClientPair pair) {
        clients.put(uid, pair);
    }

    /**
     * 清空缓存并关闭全部 client（仅供测试）。
     */
    void clearCache() {
        for (ClientPair pair : clients.values()) {
            pair.closeAll();
        }
        clients.clear();
    }

    /**
     * 默认 timeout（供测试断言）。
     */
    static Duration defaultTimeout() {
        return AbstractOpenAiOptions.DEFAULT_TIMEOUT;
    }
}
