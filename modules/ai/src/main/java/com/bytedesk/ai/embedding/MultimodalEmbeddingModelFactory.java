/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-18 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the License.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.embedding;

import java.util.Locale;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.embedding_settings.EmbeddingModeEnum;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsEntity;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashScopeMultimodalEmbeddingModel;
import com.bytedesk.ai.provider.volcengine.embedding.ArkEmbeddingService;
import com.bytedesk.ai.provider.volcengine.embedding.ArkMultimodalEmbeddingModel;
import com.bytedesk.core.llm.LlmProviderConstants;

import lombok.RequiredArgsConstructor;

/**
 * 按一条 MULTIMODAL {@link EmbeddingSettingsEntity} 构建对应的 {@link MultimodalEmbeddingModel}。
 *
 * <p>只供可信内部调用：不暴露任何 HTTP 接口。配置未显式填写 model / apiKey / baseUrl 时，沿用文本配置
 * 相同的 {@code spring.ai.<provider>.*} 回退规则。配置未启用、已删除或维度无效时失败关闭。</p>
 */
@Component
@RequiredArgsConstructor
public class MultimodalEmbeddingModelFactory {

    private final RestClient.Builder restClientBuilder;

    private final Environment environment;

    public MultimodalEmbeddingModel create(EmbeddingSettingsEntity settings) {
        if (settings == null || settings.isDeleted() || !Boolean.TRUE.equals(settings.getEnabled())) {
            throw new IllegalStateException("Multimodal embedding settings are not enabled");
        }
        EmbeddingModeEnum mode = EmbeddingModeEnum.fromSettings(
                settings.getEmbeddingMode(), settings.getProvider(), settings.getType());
        if (mode != EmbeddingModeEnum.MULTIMODAL) {
            throw new IllegalStateException("Multimodal embedding settings are required");
        }
        String provider = settings.getProvider().trim().toLowerCase(Locale.ROOT);
        int dimensions = resolveDimensions(settings);
        String apiKey = resolveApiKey(settings, provider);
        String baseUrl = resolveBaseUrl(settings, provider);
        String model = resolveModel(settings, provider);

        if (LlmProviderConstants.DASHSCOPE.equals(provider)) {
            return new DashScopeMultimodalEmbeddingModel(baseUrl, apiKey, model, dimensions, restClientBuilder);
        }
        if (LlmProviderConstants.VOLCENGINE.equals(provider)) {
            return new ArkMultimodalEmbeddingModel(baseUrl, apiKey, model, dimensions, restClientBuilder);
        }
        throw new IllegalStateException("Unsupported multimodal embedding provider: " + provider);
    }

    private int resolveDimensions(EmbeddingSettingsEntity settings) {
        Integer dimensions = settings.getDimensions();
        if (dimensions == null || dimensions <= 0) {
            throw new IllegalStateException("Multimodal embedding settings must declare positive dimensions");
        }
        return dimensions;
    }

    private String resolveModel(EmbeddingSettingsEntity settings, String provider) {
        if (StringUtils.hasText(settings.getModel())) {
            return settings.getModel().trim();
        }
        String model = environment.getProperty("spring.ai." + provider + ".embedding.options.model");
        if (!StringUtils.hasText(model)) {
            throw new IllegalStateException("Multimodal embedding settings must declare a model");
        }
        return model.trim();
    }

    private String resolveApiKey(EmbeddingSettingsEntity settings, String provider) {
        if (StringUtils.hasText(settings.getApiKey())) {
            return settings.getApiKey().trim();
        }
        String apiKey = environment.getProperty("spring.ai." + provider + ".embedding.api-key");
        if (!StringUtils.hasText(apiKey)) {
            apiKey = environment.getProperty("spring.ai." + provider + ".api-key");
        }
        if (!StringUtils.hasText(apiKey)) {
            throw new IllegalStateException("Multimodal embedding API key is not configured");
        }
        return apiKey.trim();
    }

    private String resolveBaseUrl(EmbeddingSettingsEntity settings, String provider) {
        if (StringUtils.hasText(settings.getBaseUrl())) {
            return settings.getBaseUrl().trim();
        }
        String baseUrl = environment.getProperty("spring.ai." + provider + ".base-url");
        if (LlmProviderConstants.DASHSCOPE.equals(provider)) {
            return baseUrl != null ? baseUrl : DashScopeBaseUrlSupport.DEFAULT_BASE_URL;
        }
        return StringUtils.hasText(baseUrl) ? baseUrl : ArkEmbeddingService.DEFAULT_BASE_URL;
    }
}
