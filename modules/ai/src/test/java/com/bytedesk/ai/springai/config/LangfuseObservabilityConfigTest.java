package com.bytedesk.ai.springai.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.bytedesk.ai.springai.observability.LangfuseContentObservationFilter;

import io.micrometer.observation.ObservationRegistry;

class LangfuseObservabilityConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(LangfuseObservabilityConfig.class, RegistryConfig.class)
            .withPropertyValues("bytedesk.langfuse.enabled=false", "bytedesk.langfuse.content-enabled=false");

    @Test
    void contentFilterNotRegisteredByDefault() {
        runner.run(context -> assertThat(context).doesNotHaveBean(LangfuseContentObservationFilter.class));
    }

    @Test
    void contentFilterNotRegisteredWhenOnlyEnabled() {
        runner.withPropertyValues("bytedesk.langfuse.enabled=true")
                .run(context -> assertThat(context).doesNotHaveBean(LangfuseContentObservationFilter.class));
    }

    @Test
    void contentFilterNotRegisteredWhenOnlyContentEnabled() {
        runner.withPropertyValues("bytedesk.langfuse.content-enabled=true")
                .run(context -> assertThat(context).doesNotHaveBean(LangfuseContentObservationFilter.class));
    }

    @Test
    void contentFilterRegisteredWhenBothEnabled() {
        runner.withPropertyValues("bytedesk.langfuse.enabled=true", "bytedesk.langfuse.content-enabled=true")
                .run(context -> assertThat(context).hasSingleBean(LangfuseContentObservationFilter.class));
    }

    @Test
    void contentFilterCoexistsWithExistingObservationConfigWithoutCircularDependency() {
        // 与生产装配一致：现有 ObservationConfig（ObservedAspect + 指标 handler + convention）
        // 与 Langfuse 配置同时加载，验证无循环依赖（ObservationConfig 已明示该风险）。
        new ApplicationContextRunner()
                .withUserConfiguration(ObservationConfig.class, LangfuseObservabilityConfig.class, RegistryAndMetricsConfig.class)
                .withPropertyValues("bytedesk.langfuse.enabled=true", "bytedesk.langfuse.content-enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(LangfuseContentObservationFilter.class);
                    assertThat(context).hasSingleBean(
                            com.bytedesk.ai.springai.observability.BytedeskAiMetricsObservationHandler.class);
                    assertThat(context).hasSingleBean(io.micrometer.observation.aop.ObservedAspect.class);
                });
    }

    @Configuration
    static class RegistryAndMetricsConfig {
        @Bean
        io.micrometer.observation.ObservationRegistry observationRegistry() {
            return io.micrometer.observation.ObservationRegistry.create();
        }

        @Bean
        io.micrometer.core.instrument.simple.SimpleMeterRegistry meterRegistry() {
            return new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
        }

        @Bean
        com.bytedesk.core.config.metrics.BytedeskMetrics bytedeskMetrics(
                io.micrometer.core.instrument.simple.SimpleMeterRegistry registry) {
            return new com.bytedesk.core.config.metrics.BytedeskMetrics(registry);
        }
    }

    @Configuration
    static class RegistryConfig {
        @Bean
        ObservationRegistry observationRegistry() {
            return ObservationRegistry.create();
        }
    }
}
