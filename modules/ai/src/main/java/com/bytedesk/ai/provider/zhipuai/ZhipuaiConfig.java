package com.bytedesk.ai.provider.zhipuai;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiApi;
import com.bytedesk.ai.provider.zhipuai.chat.ZhipuaiChatModel;
import com.bytedesk.ai.provider.zhipuai.embedding.ZhipuaiEmbeddingApi;
import com.bytedesk.ai.provider.zhipuai.embedding.ZhipuaiEmbeddingModel;
import com.bytedesk.ai.springai.config.ChatClientBuilderFactory;
import com.bytedesk.core.llm.LlmProviderConstants;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱AI统一配置类。
 *
 * <p>
 * 2026-12-02（规划 P0 SDK 替代）：移除 z-ai-sdk {@code ZhipuAiClient} Bean，
 * 改为用 {@code RestClient} 直连开放平台，Bean 名与契约保持不变：
 * </p>
 * <ol>
 * <li><b>zhipuaiApi</b> — {@link ZhipuaiApi}，对话补全 / 异步 / 流式的 HTTP 客户端（新增，供 ChatModel 与 Service 共用）</li>
 * <li><b>bytedeskZhipuaiChatModel</b> — 基于 {@link ZhipuaiApi} 的 Spring AI {@code ChatModel} 适配</li>
 * <li><b>bytedeskZhipuaiChatClient</b> — 基于上述 ChatModel 的 {@code ChatClient}</li>
 * <li><b>zhiPuAiEmbeddingModel</b> — 基于 {@link ZhipuaiEmbeddingApi} 的 Spring AI {@code EmbeddingModel} 适配</li>
 * </ol>
 */
@Slf4j
@Data
@Configuration
public class ZhipuaiConfig {

    // ────────────────────────────── 连接配置 ──────────────────────────────

    @Value("${spring.ai.zhipuai.base-url:}")
    private String baseUrl;

    @Value("${spring.ai.zhipuai.api-key:}")
    private String apiKey;

    @Value("${spring.ai.zhipuai.chat.options.model:glm-4.5-flash}")
    private String model;

    @Value("${spring.ai.zhipuai.chat.options.temperature:0.7}")
    private double temperature;

    @Value("${spring.ai.zhipuai.chat.options.top-p:0.9}")
    private double topP;

    @Value("${spring.ai.zhipuai.chat.options.max-tokens:4096}")
    private int maxTokens;

    @Value("${spring.ai.zhipuai.request-timeout:0}")
    private int requestTimeout;

    @Value("${spring.ai.zhipuai.connection-timeout:30}")
    private int connectionTimeout;

    @Value("${spring.ai.zhipuai.read-timeout:10}")
    private int readTimeout;

    @Value("${spring.ai.zhipuai.write-timeout:10}")
    private int writeTimeout;

    @Value("${spring.ai.zhipuai.max-idle-connections:8}")
    private int maxIdleConnections;

    @Value("${spring.ai.zhipuai.keep-alive-duration:1}")
    private int keepAliveDuration;

    // ──────────────────────── HTTP 客户端 Bean（RestClient 直连）
    // ──────────────────────────

    /**
     * 对话补全 HTTP 客户端。api-key 为空时返回 null，上层 Bean 据此禁用（不阻塞启动）。
     */
    @Bean("zhipuaiApi")
    @ConditionalOnProperty(prefix = "spring.ai.zhipuai.chat", name = "enabled", havingValue = "true", matchIfMissing = false)
    public ZhipuaiApi zhipuaiApi(ZhipuaiHttpClientFactory httpClientFactory) {
        if (!StringUtils.hasText(apiKey)) {
            log.warn("Zhipuai API key is not configured");
            return null;
        }
        String normalized = com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl);
        return ZhipuaiApi.builder()
                .baseUrl(normalized)
                .apiKey(apiKey)
                .restClientBuilder(httpClientFactory.builder(normalized))
                .cancelRequest(httpClientFactory::cancel)
                .build();
    }

    // ──────────────────── Spring AI ChatModel/ChatClient 适配 Bean
    // ─────────────────────────

    @Bean("bytedeskZhipuaiChatModel")
    @ConditionalOnProperty(prefix = "spring.ai.zhipuai.chat", name = "enabled", havingValue = "true", matchIfMissing = false)
    ZhipuaiChatModel bytedeskZhipuaiChatModel(
            @org.springframework.beans.factory.annotation.Qualifier("zhipuaiApi") ObjectProvider<ZhipuaiApi> apiProvider,
            ObjectProvider<io.micrometer.observation.ObservationRegistry> observationRegistryProvider) {
        ZhipuaiApi api = apiProvider.getIfAvailable();
        if (api == null) {
            return null;
        }
        ChatOptions options = ChatOptions.builder()
                .model(model)
                .temperature(temperature)
                .topP(topP)
                .maxTokens(maxTokens)
                .build();
        // 注入统一 ObservationRegistry，产生 gen_ai_client_operation_seconds 等指标
        io.micrometer.observation.ObservationRegistry observationRegistry = observationRegistryProvider.getIfAvailable();
        if (observationRegistry != null) {
            return new ZhipuaiChatModel(api, options, observationRegistry);
        }
        return new ZhipuaiChatModel(api, options);
    }

    @Bean("bytedeskZhipuaiChatClient")
    @ConditionalOnProperty(prefix = "spring.ai.zhipuai.chat", name = "enabled", havingValue = "true", matchIfMissing = false)
    ChatClient bytedeskZhipuaiChatClient(
            ObjectProvider<ZhipuaiChatModel> chatModelProvider,
            ChatClientBuilderFactory chatClientBuilderFactory) {
        ZhipuaiChatModel chatModel = chatModelProvider.getIfAvailable();
        if (chatModel == null) {
            return null;
        }
        return chatClientBuilderFactory.builder(chatModel).build();
    }

    // ─────────────────── Spring AI EmbeddingModel 适配 Bean
    // ─────────────────────────

    @Bean("zhiPuAiEmbeddingModel")
    @ConditionalOnProperty(name = "spring.ai.model.embedding", havingValue = LlmProviderConstants.ZHIPUAI, matchIfMissing = false)
    @ConditionalOnProperty(prefix = "spring.ai.zhipuai.embedding", name = "enabled", havingValue = "true", matchIfMissing = false)
    EmbeddingModel zhiPuAiEmbeddingModel(
            ZhipuaiHttpClientFactory httpClientFactory,
            Environment environment) {
        if (!StringUtils.hasText(apiKey)) {
            log.warn("Zhipuai API key is not configured; embedding model will be unavailable");
            return null;
        }
        String normalized = com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl);
        ZhipuaiEmbeddingApi api = ZhipuaiEmbeddingApi.builder()
                .baseUrl(normalized)
                .apiKey(apiKey)
                .restClientBuilder(httpClientFactory.builder(normalized))
                .build();
        String embeddingModel = environment.getProperty("spring.ai.zhipuai.embedding.options.model", "embedding-2");
        Integer dimensions = environment.getProperty("spring.ai.zhipuai.embedding.options.dimensions", Integer.class);
        return new ZhipuaiEmbeddingModel(api, embeddingModel, dimensions);
    }
}