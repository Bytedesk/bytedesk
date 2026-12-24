package com.bytedesk.ai.evaluation.dataset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.bytedesk.core.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.uid.UidUtils;

@ExtendWith(MockitoExtension.class)
class EvalDatasetServiceTest {

    @Mock
    private EvalDatasetRepository datasetRepository;

    @Mock
    private EvalDatasetVersionRepository versionRepository;

    @Mock
    private AuthService authService;

    @Mock
    private UidUtils uidUtils;

    private EvalDatasetService service;

    @BeforeEach
    void setUp() {
        service = new EvalDatasetService(datasetRepository, versionRepository, authService, uidUtils,
                new ObjectMapper());
    }

    @Test
    void createUsesAuthenticatedOrganizationAndCreatesDraftVersion() {
        UserEntity user = org.mockito.Mockito.mock(UserEntity.class);
        when(user.getUid()).thenReturn("user-1");
        when(user.getOrgUid()).thenReturn("org-current");
        when(authService.requireUser()).thenReturn(user);
        when(uidUtils.getUid()).thenReturn("dataset-1", "version-1");
        when(datasetRepository.save(any(EvalDatasetEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(versionRepository.save(any(EvalDatasetVersionEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvalDatasetRequest request = EvalDatasetRequest.builder()
                .name("客服回归集")
                .orgUid("org-attacker")
                .build();

        EvalDatasetDetailResponse response = service.create(request);

        ArgumentCaptor<EvalDatasetEntity> datasetCaptor = ArgumentCaptor.forClass(EvalDatasetEntity.class);
        ArgumentCaptor<EvalDatasetVersionEntity> versionCaptor = ArgumentCaptor.forClass(EvalDatasetVersionEntity.class);
        verify(datasetRepository).save(datasetCaptor.capture());
        verify(versionRepository).save(versionCaptor.capture());
        assertEquals("org-current", datasetCaptor.getValue().getOrgUid());
        assertEquals("user-1", datasetCaptor.getValue().getUserUid());
        assertEquals("org-current", versionCaptor.getValue().getOrgUid());
        assertEquals(1, versionCaptor.getValue().getVersionNumber());
        assertEquals(EvalDatasetVersionStatusEnum.DRAFT.name(), versionCaptor.getValue().getStatus());
        assertEquals("[]", versionCaptor.getValue().getTasksJson());
        assertEquals("version-1", response.getLatestVersion().getUid());
    }

    @Test
    void taskUpdatesRejectDuplicateIds() {
        useAuthenticatedOrganization();
        EvalDatasetVersionEntity version = EvalDatasetVersionEntity.builder()
                .uid("version-1")
                .datasetUid("dataset-1")
                .versionNumber(1)
                .status(EvalDatasetVersionStatusEnum.DRAFT.name())
                .tasksJson("[]")
                .build();
        version.setOrgUid("org-current");
        when(versionRepository.lockByUidAndOrgUidAndNotDeleted("version-1", "org-current"))
                .thenReturn(Optional.of(version));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(EvalDatasetEntity.builder()
                        .uid("dataset-1")
                        .orgUid("org-current")
                        .name("客服回归集")
                        .build()));

        EvalDatasetRequest request = EvalDatasetRequest.builder()
                .versionUid("version-1")
                .tasksJson("[{\"id\":\"same\"},{\"id\":\"same\"}]")
                .build();

        ApiException exception = assertThrows(ApiException.class, () -> service.updateTasks(request));
        assertEquals("EVAL_TASK_ID_DUPLICATE", exception.code());
    }

    @Test
    void publishedDatasetVersionCannotBeEdited() {
        useAuthenticatedOrganization();
        EvalDatasetVersionEntity version = EvalDatasetVersionEntity.builder()
                .uid("version-1")
                .datasetUid("dataset-1")
                .versionNumber(1)
                .status(EvalDatasetVersionStatusEnum.PUBLISHED.name())
                .tasksJson("[{\"id\":\"task-1\"}]")
                .build();
        version.setOrgUid("org-current");
        when(versionRepository.lockByUidAndOrgUidAndNotDeleted("version-1", "org-current"))
                .thenReturn(Optional.of(version));

        EvalDatasetRequest request = EvalDatasetRequest.builder()
                .versionUid("version-1")
                .tasksJson("[{\"id\":\"task-2\"}]")
                .build();

        ApiException exception = assertThrows(ApiException.class, () -> service.updateTasks(request));
        assertEquals("EVAL_VERSION_IMMUTABLE", exception.code());
    }

    @Test
    void newDraftCopiesLatestPublishedTasksAndIncrementsVersion() {
        UserEntity user = org.mockito.Mockito.mock(UserEntity.class);
        when(user.getUid()).thenReturn("user-1");
        when(user.getOrgUid()).thenReturn("org-current");
        when(authService.requireUser()).thenReturn(user);
        EvalDatasetEntity dataset = EvalDatasetEntity.builder()
                .uid("dataset-1")
                .orgUid("org-current")
                .name("客服回归集")
                .build();
        EvalDatasetVersionEntity published = EvalDatasetVersionEntity.builder()
                .uid("version-1")
                .datasetUid("dataset-1")
                .versionNumber(3)
                .status(EvalDatasetVersionStatusEnum.PUBLISHED.name())
                .tasksJson("[{\"id\":\"task-1\"}]")
                .taskCount(1)
                .build();
        when(datasetRepository.lockByUidAndOrgUidAndNotDeleted("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset));
        when(versionRepository.findByDatasetUidAndOrgUidAndDeletedFalseOrderByVersionNumberDesc(
                "dataset-1", "org-current")).thenReturn(List.of(published));
        when(uidUtils.getUid()).thenReturn("version-4");
        when(versionRepository.save(any(EvalDatasetVersionEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvalDatasetDetailResponse response = service.createVersion(
                EvalDatasetRequest.builder().datasetUid("dataset-1").build());

        ArgumentCaptor<EvalDatasetVersionEntity> versionCaptor = ArgumentCaptor.forClass(EvalDatasetVersionEntity.class);
        verify(versionRepository).save(versionCaptor.capture());
        assertEquals(4, versionCaptor.getValue().getVersionNumber());
        assertEquals(EvalDatasetVersionStatusEnum.DRAFT.name(), versionCaptor.getValue().getStatus());
        assertEquals(published.getTasksJson(), versionCaptor.getValue().getTasksJson());
        assertEquals("version-4", response.getLatestVersion().getUid());
    }

    @Test
    void deletingDatasetSoftDeletesItsVersions() {
        useAuthenticatedOrganization();
        EvalDatasetEntity dataset = EvalDatasetEntity.builder()
                .uid("dataset-1")
                .orgUid("org-current")
                .name("客服回归集")
                .build();
        EvalDatasetVersionEntity version = EvalDatasetVersionEntity.builder()
                .uid("version-1")
                .datasetUid("dataset-1")
                .versionNumber(1)
                .status(EvalDatasetVersionStatusEnum.DRAFT.name())
                .tasksJson("[]")
                .build();
        when(datasetRepository.lockByUidAndOrgUidAndNotDeleted("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset));
        when(versionRepository.findByDatasetUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(List.of(version));

        service.delete(EvalDatasetRequest.builder().uid("dataset-1").build());

        assertTrue(dataset.isDeleted());
        assertTrue(version.isDeleted());
        verify(versionRepository).saveAll(List.of(version));
    }

    private void useAuthenticatedOrganization() {
        UserEntity user = org.mockito.Mockito.mock(UserEntity.class);
        when(user.getOrgUid()).thenReturn("org-current");
        when(authService.requireUser()).thenReturn(user);
    }
}
