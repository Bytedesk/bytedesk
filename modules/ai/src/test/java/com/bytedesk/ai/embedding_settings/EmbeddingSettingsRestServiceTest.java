package com.bytedesk.ai.embedding_settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

import com.bytedesk.core.constant.BytedeskConsts;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.permission.PermissionService;
import com.bytedesk.core.rbac.user.UserEntity;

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

    @Test
    void activationSelectsOneMultimodalConfigWithoutChangingTextDefault() {
        EmbeddingSettingsRepository repository = mock(EmbeddingSettingsRepository.class);
        AuthService authService = mock(AuthService.class);
        UserEntity user = mock(UserEntity.class);
        when(authService.getUser()).thenReturn(user);
        when(user.isSuperUser()).thenReturn(true);
        EmbeddingSettingsEntity textDefault = settings("text", "bytedesk_vs_index", EmbeddingModeEnum.TEXT);
        EmbeddingSettingsEntity previous = settings("mm-old", "old-mm-index", EmbeddingModeEnum.MULTIMODAL);
        previous.setMultimodalActive(true);
        EmbeddingSettingsEntity selected = settings("mm-new", "new-mm-index", EmbeddingModeEnum.MULTIMODAL);
        List<EmbeddingSettingsEntity> candidates = List.of(previous, selected);
        when(repository.lockMultimodalSettings(LevelEnum.PLATFORM.name(), EmbeddingSettingsTypeEnum.KBASE.name(),
                EmbeddingModeEnum.MULTIMODAL.name())).thenReturn(candidates);
        when(repository.findFirstByLevelAndTypeAndDefaultSettingsTrueAndEnabledTrueAndDeletedFalse(
                LevelEnum.PLATFORM.name(), EmbeddingSettingsTypeEnum.KBASE.name())).thenReturn(Optional.of(textDefault));
        when(repository.saveAll(candidates)).thenReturn(candidates);
        EmbeddingSettingsRestService service = service(repository, authService);

        service.setMultimodalActive("mm-new", true);

        assertEquals(false, previous.getMultimodalActive());
        assertEquals(true, selected.getMultimodalActive());
        assertEquals(true, textDefault.getDefaultSettings());
    }

    @Test
    void activationRejectsSharingTextVectorIndex() {
        EmbeddingSettingsRepository repository = mock(EmbeddingSettingsRepository.class);
        AuthService authService = mock(AuthService.class);
        UserEntity user = mock(UserEntity.class);
        when(authService.getUser()).thenReturn(user);
        when(user.isSuperUser()).thenReturn(true);
        EmbeddingSettingsEntity textDefault = settings("text", "shared-index", EmbeddingModeEnum.TEXT);
        EmbeddingSettingsEntity candidate = settings("mm", "shared-index", EmbeddingModeEnum.MULTIMODAL);
        when(repository.lockMultimodalSettings(LevelEnum.PLATFORM.name(), EmbeddingSettingsTypeEnum.KBASE.name(),
                EmbeddingModeEnum.MULTIMODAL.name())).thenReturn(List.of(candidate));
        when(repository.findFirstByLevelAndTypeAndDefaultSettingsTrueAndEnabledTrueAndDeletedFalse(
                LevelEnum.PLATFORM.name(), EmbeddingSettingsTypeEnum.KBASE.name())).thenReturn(Optional.of(textDefault));

        assertThrows(IllegalArgumentException.class,
                () -> service(repository, authService).setMultimodalActive("mm", true));
    }

    private EmbeddingSettingsRestService service(EmbeddingSettingsRepository repository, AuthService authService) {
        return new EmbeddingSettingsRestService(
                repository, new ModelMapper(), null, null, null, null, null, authService,
                mock(PermissionService.class), null);
    }

    private EmbeddingSettingsEntity settings(String uid, String indexName, EmbeddingModeEnum mode) {
        EmbeddingSettingsEntity entity = EmbeddingSettingsEntity.builder()
                .uid(uid)
                .level(LevelEnum.PLATFORM.name())
                .orgUid(BytedeskConsts.DEFAULT_ORGANIZATION_UID)
                .type(EmbeddingSettingsTypeEnum.KBASE.name())
                .provider(mode == EmbeddingModeEnum.MULTIMODAL ? "volcengine" : "dashscope")
                .model(mode == EmbeddingModeEnum.MULTIMODAL ? "vision-model" : "text-model")
                .embeddingMode(mode.name())
                .vectorStoreIndexName(indexName)
                .enabled(true)
                .defaultSettings(mode == EmbeddingModeEnum.TEXT)
                .build();
        entity.setDeleted(false);
        return entity;
    }
}
