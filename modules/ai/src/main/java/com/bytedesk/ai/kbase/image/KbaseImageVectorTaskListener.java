package com.bytedesk.ai.kbase.image;

import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import com.bytedesk.ai.embedding_settings.EmbeddingSettingsRestService;
import com.bytedesk.kbase.llm_file.image.FileImageVectorEntity;
import com.bytedesk.kbase.llm_file.image.FileImageVectorService;
import com.bytedesk.kbase.llm_file.image.ImageVectorTaskCreatedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class KbaseImageVectorTaskListener {

    private final FileImageVectorService taskService;

    private final EmbeddingSettingsRestService settingsService;

    private final KbaseImageVectorIndexService indexService;

    @Async
    @EventListener
    public void onImageVectorTaskCreated(ImageVectorTaskCreatedEvent event) {
        FileImageVectorEntity task = taskService.findByUid(event.taskUid()).orElse(null);
        if (task == null || task.isDeleted()) {
            return;
        }
        var settings = settingsService.findActiveMultimodalSettings()
                .filter(active -> active.getUid().equals(event.settingsUid()))
                .orElse(null);
        if (settings == null) {
            taskService.markError(task.getUid(), "Active multimodal settings changed before indexing");
            return;
        }
        KbaseImageVectorIndexService.Outcome outcome = indexService.index(task.getUid(), settings);
        if (outcome == KbaseImageVectorIndexService.Outcome.FAILED) {
            log.warn("Image vector task failed: taskUid={}", task.getUid());
        }
    }
}
