package com.bytedesk.ai.kbase.image;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.bytedesk.ai.embedding.MultimodalEmbeddingModelFactory;
import com.bytedesk.ai.embedding_settings.EmbeddingSettingsRestService;
import com.bytedesk.kbase.llm_file.image.ActiveImageVectorSpaceProvider;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ActiveMultimodalEmbeddingSpaceProvider implements ActiveImageVectorSpaceProvider {

    private final EmbeddingSettingsRestService settingsService;

    private final MultimodalEmbeddingModelFactory modelFactory;

    @Override
    public Optional<ActiveImageVectorSpace> findActiveImageVectorSpace() {
        return settingsService.findActiveMultimodalSettings()
                .map(settings -> new ActiveImageVectorSpace(settings.getUid(),
                        KbaseImageVectorIndexService.spaceTag(modelFactory.create(settings).vectorSpaceId())));
    }
}
