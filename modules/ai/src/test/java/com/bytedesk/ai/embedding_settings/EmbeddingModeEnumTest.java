package com.bytedesk.ai.embedding_settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class EmbeddingModeEnumTest {

    @Test
    void missingModeDefaultsToText() {
        assertEquals(EmbeddingModeEnum.TEXT, EmbeddingModeEnum.fromSettings(null, "dashscope", "KBASE"));
    }

    @Test
    void multimodalModeAllowsSupportedProvidersForKbase() {
        assertEquals(EmbeddingModeEnum.MULTIMODAL,
                EmbeddingModeEnum.fromSettings("MULTIMODAL", "dashscope", "KBASE"));
        assertEquals(EmbeddingModeEnum.MULTIMODAL,
                EmbeddingModeEnum.fromSettings("MULTIMODAL", "volcengine", "KBASE"));
    }

    @Test
    void multimodalModeRejectsUnsupportedProvidersAndScopes() {
        assertThrows(IllegalArgumentException.class,
                () -> EmbeddingModeEnum.fromSettings("MULTIMODAL", "openai", "KBASE"));
        assertThrows(IllegalArgumentException.class,
                () -> EmbeddingModeEnum.fromSettings("MULTIMODAL", "dashscope", "ORGANIZATION"));
    }
}
