package com.bytedesk.kbase.llm_file.image;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import com.bytedesk.core.uid.UidUtils;

class FileImageVectorServiceTest {

    private final FileImageVectorRepository repository = mock(FileImageVectorRepository.class);

    private final UidUtils uidUtils = mock(UidUtils.class);

    private final FileImageVectorService service = new FileImageVectorService(repository, uidUtils);

    private final FileImageVectorService.NewTask task =
            new FileImageVectorService.NewTask("up-1", "kb-1", "file-1", "volcengine|vision|1024|ark-v1", "org-1", "u-1");

    @Test
    void findOrCreateCreatesWhenAbsentAndReusesExistingOtherwise() {
        when(repository.findByUploadUidAndKbUidAndSpaceTagAndDeletedFalse("up-1", "kb-1", task.spaceTag()))
                .thenReturn(Optional.empty());
        when(uidUtils.getUid()).thenReturn("task-uid");
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> {
            FileImageVectorEntity saved = invocation.getArgument(0);
            saved.setUid("task-uid");
            return saved;
        });

        FileImageVectorService.FindOrCreateResult created = service.findOrCreate(task);

        assertTrue(created.created());
        assertEquals("task-uid", created.entity().getUid());
        assertEquals(ImageVectorStatusEnum.NEW, created.entity().statusEnum());
        assertEquals("up-1", created.entity().getUploadUid());

        FileImageVectorEntity existing = FileImageVectorEntity.builder().uploadUid("up-1").kbUid("kb-1")
                .spaceTag(task.spaceTag()).status(ImageVectorStatusEnum.SUCCESS.name()).build();
        when(repository.findByUploadUidAndKbUidAndSpaceTagAndDeletedFalse("up-1", "kb-1", task.spaceTag()))
                .thenReturn(Optional.of(existing));

        FileImageVectorService.FindOrCreateResult reused = service.findOrCreate(task);

        assertFalse(reused.created());
        assertEquals(ImageVectorStatusEnum.SUCCESS, reused.entity().statusEnum());
    }

    @Test
    void findOrCreateReadsBackOnUniqueConstraintRace() {
        FileImageVectorEntity winner = FileImageVectorEntity.builder().uploadUid("up-1").kbUid("kb-1")
                .spaceTag(task.spaceTag()).status(ImageVectorStatusEnum.PROCESSING.name()).build();
        when(repository.findByUploadUidAndKbUidAndSpaceTagAndDeletedFalse(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winner));
        when(uidUtils.getUid()).thenReturn("loser-uid");
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_kbase_file_image_vector_space"));

        FileImageVectorService.FindOrCreateResult result = service.findOrCreate(task);

        assertFalse(result.created());
        assertEquals(ImageVectorStatusEnum.PROCESSING, result.entity().statusEnum());
    }

    @Test
    void findOrCreateRejectsIncompleteKey() {
        assertThrows(IllegalArgumentException.class,
                () -> new FileImageVectorService.NewTask("up-1", "kb-1", "f", " ", "org", "u"));
        assertThrows(IllegalArgumentException.class,
                () -> new FileImageVectorService.NewTask("up-1", null, "f", "tag", "org", "u"));
    }

    @Test
    void claimOnlyResetsNewOrErrorTasks() {
        FileImageVectorEntity fresh = taskWithStatus(ImageVectorStatusEnum.NEW);
        when(repository.findByUid("fresh")).thenReturn(Optional.of(fresh));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertTrue(service.claimForProcessing("fresh").isPresent());
        assertEquals(ImageVectorStatusEnum.PROCESSING, fresh.statusEnum());
        assertEquals(null, fresh.getErrorMessage());

        FileImageVectorEntity done = taskWithStatus(ImageVectorStatusEnum.SUCCESS);
        when(repository.findByUid("done")).thenReturn(Optional.of(done));
        assertTrue(service.claimForProcessing("done").isEmpty());
        assertEquals(ImageVectorStatusEnum.SUCCESS, done.statusEnum());

        FileImageVectorEntity cancelled = taskWithStatus(ImageVectorStatusEnum.CANCELLED);
        when(repository.findByUid("cancelled")).thenReturn(Optional.of(cancelled));
        assertTrue(service.claimForProcessing("cancelled").isEmpty());
        assertEquals(ImageVectorStatusEnum.CANCELLED, cancelled.statusEnum());
    }

    @Test
    void markErrorKeepsReasonAndNeverRevivesCancelledTask() {
        FileImageVectorEntity failed = taskWithStatus(ImageVectorStatusEnum.PROCESSING);
        failed.setRetryCount(0);
        when(repository.findByUid("failed")).thenReturn(Optional.of(failed));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.markError("failed", "provider returned HTTP 429");

        assertEquals(ImageVectorStatusEnum.ERROR, failed.statusEnum());
        assertEquals("provider returned HTTP 429", failed.getErrorMessage());
        assertEquals(1, failed.getRetryCount());

        FileImageVectorEntity cancelled = taskWithStatus(ImageVectorStatusEnum.CANCELLED);
        when(repository.findByUid("cancelled")).thenReturn(Optional.of(cancelled));
        service.markError("cancelled", "late failure");
        assertEquals(ImageVectorStatusEnum.CANCELLED, cancelled.statusEnum());
        verify(repository, never()).save(cancelled);
    }

    @Test
    void markSuccessRecordsDocIdAndDimensions() {
        FileImageVectorEntity entity = taskWithStatus(ImageVectorStatusEnum.PROCESSING);
        entity.setErrorMessage("old");
        when(repository.findByUid("t")).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.markSuccess("t", "image_up-1_ark-v1", 1024);

        assertEquals(ImageVectorStatusEnum.SUCCESS, entity.statusEnum());
        assertEquals("image_up-1_ark-v1", entity.getDocId());
        assertEquals(1024, entity.getDimensions());
        assertEquals(null, entity.getErrorMessage());
    }

    @Test
    void markSuccessDoesNotReviveCancelledTask() {
        FileImageVectorEntity entity = taskWithStatus(ImageVectorStatusEnum.CANCELLED);
        when(repository.findByUid("t")).thenReturn(Optional.of(entity));

        assertFalse(service.markSuccess("t", "image_up-1_ark-v1", 1024, "hash", "image/png"));
        assertEquals(ImageVectorStatusEnum.CANCELLED, entity.statusEnum());
        verify(repository, never()).save(entity);
    }

    @Test
    void deletedTaskIsTreatedAsMissing() {
        FileImageVectorEntity deleted = taskWithStatus(ImageVectorStatusEnum.NEW);
        deleted.setDeleted(true);
        when(repository.findByUid("gone")).thenReturn(Optional.of(deleted));

        assertTrue(service.claimForProcessing("gone").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.markError("gone", "x"));
    }

    private FileImageVectorEntity taskWithStatus(ImageVectorStatusEnum status) {
        return FileImageVectorEntity.builder().uploadUid("up-1").kbUid("kb-1").spaceTag("tag").status(status.name()).build();
    }
}
