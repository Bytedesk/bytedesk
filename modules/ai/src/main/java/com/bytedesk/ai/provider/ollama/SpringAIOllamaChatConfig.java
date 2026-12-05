/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-05-31 10:24:39
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-08-21 12:39:58
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.ai.provider.ollama;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.bytedesk.ai.springai.config.ChatClientBuilderFactory;
import io.micrometer.observation.ObservationRegistry;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

/**
 * https://ollama.com/
 * https://www.promptingguide.ai/
 * Ollama Chat Configuration
 */
@Slf4j
@Data
@Configuration
@ConditionalOnProperty(prefix = "spring.ai.ollama.chat", name = "enabled", havingValue = "true", matchIfMissing = false)
public class SpringAIOllamaChatConfig {

    @Value("${spring.ai.ollama.base-url:http://host.docker.internal:11434}")
    private String ollamaBaseUrl;

    @Value("${spring.ai.ollama.chat.model:qwen3:0.6b}")
    private String ollamaChatOptionsModel;

    @Bean("bytedeskOllamaApi")
    OllamaApi bytedeskOllamaApi() {
        return OllamaApi.builder()
                .baseUrl(ollamaBaseUrl)
                .build();
    }

    @Bean("bytedeskOllamaChatOptions")
    OllamaChatOptions bytedeskOllamaChatOptions() {
        return OllamaChatOptions.builder()
                .model(ollamaChatOptionsModel)
                // 使用keepAlive而不是timeout来设置超时
                // .keepAlive("30s") // 使用30秒的超时设置
                // .numKeep(0)  // 不保留历史对话上下文
                // .useNUMA(ollamaChatOptionsNuma) // 使用正确的方法名useNUMA而不是numa
                .build();
    }

    /**
     * 注入 Boot 自动配置的 ObservationRegistry，使 Ollama ChatModel 层产生
     * gen_ai.client.operation observation（含 gen_ai.usage.* token 用量）。
     * ChatClient 层由 {@link ChatClientBuilderFactory} 单独注入 registry，
     * 两层互不自动传播，必须各自显式传入。
     */
    @Bean("bytedeskOllamaChatModel")
    OllamaChatModel bytedeskOllamaChatModel(ObservationRegistry observationRegistry) {
        return OllamaChatModel.builder()
                .ollamaApi(bytedeskOllamaApi())
                .options(bytedeskOllamaChatOptions())
                .observationRegistry(observationRegistry)
                .build();
    }

    @Bean("bytedeskOllamaChatClient")
    ChatClient bytedeskOllamaChatClient(ChatClientBuilderFactory chatClientBuilderFactory,
            @Qualifier("bytedeskOllamaChatModel") OllamaChatModel ollamaChatModel) {
        return chatClientBuilderFactory.builder(ollamaChatModel)
                .defaultOptions(bytedeskOllamaChatOptions().mutate())
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .build();
    }

} 