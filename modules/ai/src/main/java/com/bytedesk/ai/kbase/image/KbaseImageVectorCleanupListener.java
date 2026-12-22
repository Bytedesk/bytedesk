package com.bytedesk.ai.kbase.image;

import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.embedding_settings.EmbeddingSettingsRestService;
import com.bytedesk.kbase.llm_file.FileEntity;
import com.bytedesk.kbase.llm_file.event.FileDeleteEvent;
import com.bytedesk.kbase.llm_file.event.FileUpdateEvent;
import com.bytedesk.kbase.llm_file.image.FileImageVectorService;
import com.bytedesk.kbase.kbase.event.KbaseDeleteEvent;
import com.bytedesk.core.upload.event.UploadUpdateEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class KbaseImageVectorCleanupListener {

    private final FileImageVectorService taskService;

    private final EmbeddingSettingsRestService settingsService;

    private final KbaseImageVectorIndexService indexService;

    @Async
    @EventListener
    public void onFileDeleted(FileDeleteEvent event) {
        cleanup(event.getFile());
    }

    @Async
    @EventListener
    public void onFileUpdated(FileUpdateEvent event) {
        FileEntity file = event.getFile();
        if (file != null && !Boolean.TRUE.equals(file.getEnabled())) {
            cleanup(file);
        }
    }

    @Async
    @EventListener
    public void onKbaseDeleted(KbaseDeleteEvent event) {
        if (event.getKbase() == null || !StringUtils.hasText(event.getKbase().getUid())) {
            return;
        }
        String kbUid = event.getKbase().getUid();
        try {
            taskService.cancelAllByKbUid(kbUid);
            settingsService.findActiveMultimodalSettings()
                    .ifPresent(settings -> indexService.deleteVectorsForKb(kbUid, settings));
        } catch (RuntimeException e) {
            log.error("Failed to clean image vectors for knowledge base: kbUid={}, errorType={}",
                    kbUid, e.getClass().getSimpleName(), e);
        }
    }

    @Async
    @EventListener
    public void onUploadUpdated(UploadUpdateEvent event) {
        var upload = event.getUpload();
        if (upload == null || !upload.isDeleted() || !StringUtils.hasText(upload.getUid())
                || !StringUtils.hasText(upload.getKbUid())) {
            return;
        }
        cleanup(upload.getUid(), upload.getKbUid());
    }

    private void cleanup(FileEntity file) {
        if (file == null || file.getUpload() == null || file.getKbase() == null) {
            return;
        }
        String uploadUid = file.getUpload().getUid();
        String kbUid = file.getKbase().getUid();
        if (!StringUtils.hasText(uploadUid) || !StringUtils.hasText(kbUid)) {
            return;
        }
        cleanup(uploadUid, kbUid);
    }

    private void cleanup(String uploadUid, String kbUid) {
        try {
            taskService.cancelAll(uploadUid, kbUid);
            settingsService.findActiveMultimodalSettings()
                    .ifPresent(settings -> indexService.deleteVectors(uploadUid, kbUid, settings));
        } catch (RuntimeException e) {
            log.error("Failed to clean image vectors: uploadUid={}, kbUid={}, errorType={}",
                    uploadUid, kbUid, e.getClass().getSimpleName(), e);
        }
    }
}
