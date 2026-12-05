package com.bytedesk.ai.provider.ollama;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.test.util.ReflectionTestUtils;

import io.micrometer.observation.ObservationRegistry;

/**
 * 验证 Ollama 各构建点均显式注入 ObservationRegistry（规划 2026-11-30 §3.5 路径 A/B/F）。
 * Spring AI 的 OllamaChatModel/OllamaEmbeddingModel Builder 默认 registry 为 NOOP，
 * 若未注入，ChatModel 层 span 不会产生。
 */
class SpringAIOllamaObservationRegistryTest {

    private static ObservationRegistry registryOf(Object model) {
        return (ObservationRegistry) ReflectionTestUtils.getField(model, "observationRegistry");
    }

    @Test
    void defaultChatModelBeanReceivesObservationRegistry() {
        ObservationRegistry registry = ObservationRegistry.create();
        SpringAIOllamaChatConfig config = new SpringAIOllamaChatConfig();
        ReflectionTestUtils.setField(config, "ollamaBaseUrl", "http://localhost:11434");

        OllamaChatModel model = config.bytedeskOllamaChatModel(registry);

        assertSame(registry, registryOf(model));
        assertNotSame(ObservationRegistry.NOOP, registryOf(model));
    }

    @Test
    void embeddingModelBeanReceivesObservationRegistry() {
        ObservationRegistry registry = ObservationRegistry.create();
        SpringAIOllamaEmbeddingConfig config = new SpringAIOllamaEmbeddingConfig();
        ReflectionTestUtils.setField(config, "ollamaBaseUrl", "http://localhost:11434");

        OllamaEmbeddingModel model = config.ollamaEmbeddingModel(registry);

        assertSame(registry, registryOf(model));
        assertNotSame(ObservationRegistry.NOOP, registryOf(model));
    }
}
