package com.bytedesk.ai.embedding_settings;

import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

class EmbeddingSettingsRestServiceTest {

    @Test
    void responseDoesNotExposeConfiguredApiKey() {
        EmbeddingSettingsRestService service = new EmbeddingSettingsRestService(
                null, new ModelMapper(), null, null, null, null, null, null, null, null);
        EmbeddingSettingsEntity entity = EmbeddingSettingsEntity.builder()
                .apiKey("secret")
                .build();

        assertNull(service.convertToResponse(entity).getApiKey());
    }
}
