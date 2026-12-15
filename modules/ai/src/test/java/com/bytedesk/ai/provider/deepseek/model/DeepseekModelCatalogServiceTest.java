package com.bytedesk.ai.provider.deepseek.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.bytedesk.ai.llm_model.LlmModelEntity;
import com.bytedesk.ai.llm_model.LlmModelRepository;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRepository;
import com.bytedesk.core.uid.UidUtils;

class DeepseekModelCatalogServiceTest {
    private final LlmModelRepository models = mock(LlmModelRepository.class);
    private final LlmProviderRepository providers = mock(LlmProviderRepository.class);
    private final UidUtils uidUtils = mock(UidUtils.class);
    private final DeepseekModelCatalogService service = new DeepseekModelCatalogService(models, providers, uidUtils);
    private final LlmProviderEntity provider = new LlmProviderEntity();

    @BeforeEach
    void setUp() {
        provider.setUid("provider");
        provider.setType("deepseek");
        provider.setLevel("ORGANIZATION");
        provider.setOrgUid("org");
        when(providers.findLockedByUid("provider")).thenReturn(Optional.of(provider));
    }

    private DeepseekModelListResponse response(String... ids) {
        DeepseekModelListResponse response = new DeepseekModelListResponse();
        response.setObject("list");
        response.setData(java.util.Arrays.stream(ids).map(id -> {
            DeepseekModel model = new DeepseekModel();
            model.setId(id);
            return model;
        }).toList());
        return response;
    }

    private LlmModelEntity model(String uid, String name, boolean deleted) {
        LlmModelEntity model = new LlmModelEntity();
        model.setUid(uid);
        model.setName(name);
        model.setDeleted(deleted);
        return model;
    }

    private DeepseekModelCatalogService.MissingModel confirmed(String uid, String name) {
        return new DeepseekModelCatalogService.MissingModel(uid, name, null);
    }

    @Test
    void addOnlyCreatesNewModelsAndPreservesExistingAndDeletedOnes() {
        LlmModelEntity existing = model("1", "existing", false);
        existing.setNickname("custom");
        existing.setEnabled(false);
        when(models.findByProviderUid("provider")).thenReturn(List.of(existing, model("2", "deleted", true)));
        when(uidUtils.getUid()).thenReturn("new-uid");
        DeepseekModelListResponse upstream = response("existing", "deleted", "new");
        upstream.getData().get(2).setName("New Model");

        assertEquals(1, service.addMissing(provider, upstream, "user"));
        ArgumentCaptor<LlmModelEntity> saved = ArgumentCaptor.forClass(LlmModelEntity.class);
        verify(models).save(saved.capture());
        assertEquals("new", saved.getValue().getName());
        assertEquals("New Model", saved.getValue().getNickname());
        assertEquals("org", saved.getValue().getOrgUid());
        assertEquals("provider", saved.getValue().getProviderUid());
        assertEquals("TEXT", saved.getValue().getType());
        assertEquals("custom", existing.getNickname());
        assertFalse(existing.getEnabled());
    }

    @Test
    void previewAndDeleteOnlyConfirmedMissingModels() {
        LlmModelEntity active = model("1", "active", false);
        LlmModelEntity missing = model("2", "old", false);
        LlmModelEntity otherMissing = model("3", "other", false);
        when(models.findByProviderUid("provider")).thenReturn(List.of(active, missing, otherMissing, model("4", "removed", true)));
        // Explicit lambda parameter type avoids null-type inference from the functional descriptor under @NullMarked.
        assertEquals(List.of("2", "3"), service.findMissing("provider", response("active")).stream()
                .map((DeepseekModelCatalogService.MissingModel missingModel) -> missingModel.uid()).toList());
        assertEquals(1, service.deleteMissing(provider, response("active"), List.of(confirmed("2", "old"))));
        assertTrue(missing.isDeleted());
        assertFalse(otherMissing.isDeleted());
        verify(models).save(missing);
    }

    @Test
    void refusesDeletionWhenModelReappearsOrIsNotOwnedByProvider() {
        LlmModelEntity missing = model("1", "old", false);
        when(models.findByProviderUid("provider")).thenReturn(List.of(missing));
        assertThrows(IllegalArgumentException.class, () -> service.deleteMissing(provider, response("old"), List.of(confirmed("1", "old"))));
        assertThrows(IllegalArgumentException.class, () -> service.deleteMissing(provider, response("active"), List.of(confirmed("foreign", "old"))));
        assertThrows(IllegalArgumentException.class, () -> service.deleteMissing(provider, response("active"), List.of(confirmed("1", "different-name"))));
        assertFalse(missing.isDeleted());
        verify(models, never()).save(any());
    }

    @Test
    void refusesEmptyMalformedOrDuplicateUpstreamListsBeforeChangingModels() {
        assertThrows(IllegalStateException.class, () -> service.deleteMissing(provider, response(), List.of(confirmed("1", "old"))));
        assertThrows(IllegalStateException.class, () -> service.addMissing(provider, response("valid", " "), "user"));
        assertThrows(IllegalStateException.class, () -> service.addMissing(provider, response("same", "same"), "user"));
        verify(models, never()).save(any());
    }

    @Test
    void refusesChangesIfProviderChangedSinceUpstreamLookup() {
        LlmProviderEntity changed = new LlmProviderEntity();
        changed.setUid("provider");
        changed.setType("deepseek");
        changed.setLevel("ORGANIZATION");
        changed.setOrgUid("another-org");
        when(providers.findLockedByUid("provider")).thenReturn(Optional.of(changed));
        assertThrows(IllegalStateException.class, () -> service.addMissing(provider, response("new"), "user"));
        assertThrows(IllegalStateException.class, () -> service.deleteMissing(provider, response("active"), List.of(confirmed("1", "old"))));
        verify(models, never()).save(any());
    }
}
