package com.bytedesk.ai.embedding_settings;

import java.util.Locale;
import java.util.Set;

import org.springframework.util.StringUtils;

public enum EmbeddingModeEnum {
    TEXT,
    MULTIMODAL;

    private static final Set<String> MULTIMODAL_PROVIDERS = Set.of("dashscope", "volcengine");

    public static EmbeddingModeEnum fromSettings(String mode, String provider, String type) {
        if (!StringUtils.hasText(mode)) {
            return TEXT;
        }

        EmbeddingModeEnum resolved;
        try {
            resolved = valueOf(mode.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported embedding mode: " + mode, ex);
        }

        if (resolved == MULTIMODAL) {
            if (!EmbeddingSettingsTypeEnum.KBASE.name().equalsIgnoreCase(type)) {
                throw new IllegalArgumentException("Multimodal embedding is only supported for KBASE settings");
            }
            if (!StringUtils.hasText(provider)
                    || !MULTIMODAL_PROVIDERS.contains(provider.trim().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Multimodal embedding requires DashScope or Volcengine");
            }
        }

        return resolved;
    }
}
