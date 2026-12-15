package com.bytedesk.ai.provider.deepseek.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.llm_model.LlmModelEntity;
import com.bytedesk.ai.llm_model.LlmModelRepository;
import com.bytedesk.ai.llm_model.enums.LlmModelTypeEnum;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRepository;
import com.bytedesk.core.uid.UidUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DeepseekModelCatalogService {

    public record MissingModel(String uid, String name, String nickname) {}

    private final LlmModelRepository modelRepository;
    private final LlmProviderRepository providerRepository;
    private final UidUtils uidUtils;

    public List<MissingModel> findMissing(String providerUid, DeepseekModelListResponse response) {
        Set<String> remoteIds = validatedIds(response);
        return modelRepository.findByProviderUid(providerUid).stream()
                .filter(model -> !model.isDeleted() && !remoteIds.contains(model.getName()))
                .map(model -> new MissingModel(model.getUid(), model.getName(), model.getNickname()))
                .toList();
    }

    @Transactional
    public int addMissing(LlmProviderEntity provider, DeepseekModelListResponse response, String userUid) {
        validatedIds(response);
        lockProvider(provider);
        Set<String> existing = new HashSet<>();
        for (LlmModelEntity model : modelRepository.findByProviderUid(provider.getUid())) {
            existing.add(model.getName());
        }
        int added = 0;
        for (DeepseekModel remote : response.getData()) {
            if (!existing.add(remote.getId())) {
                continue;
            }
            LlmModelEntity model = LlmModelEntity.builder()
                    .uid(uidUtils.getUid())
                    .name(remote.getId())
                    .nickname(StringUtils.hasText(remote.getName()) ? remote.getName() : remote.getId())
                    .type(LlmModelTypeEnum.TEXT.name())
                    .providerUid(provider.getUid())
                    .providerType(provider.getType())
                    .level(provider.getLevel())
                    .orgUid(provider.getOrgUid())
                    .userUid(userUid)
                    .build();
            modelRepository.save(model);
            added++;
        }
        return added;
    }

    @Transactional
    public int deleteMissing(LlmProviderEntity provider, DeepseekModelListResponse response, List<MissingModel> confirmed) {
        Set<String> remoteIds = validatedIds(response);
        // Explicit lambda parameter types keep null-type inference warning-free under the @NullMarked package.
        if (confirmed == null || confirmed.isEmpty()
                || confirmed.stream().anyMatch(model -> model == null || !StringUtils.hasText(model.uid())
                        || !StringUtils.hasText(model.name()))
                || confirmed.stream().map((MissingModel model) -> model.uid()).distinct().count()
                        != confirmed.size()) {
            throw new IllegalArgumentException("Confirmed models are required");
        }
        lockProvider(provider);
        Map<String, String> requested = confirmed.stream()
                .collect(Collectors.toMap((MissingModel model) -> model.uid(), (MissingModel model) -> model.name()));
        List<LlmModelEntity> toDelete = new ArrayList<>();
        for (LlmModelEntity model : modelRepository.findByProviderUid(provider.getUid())) {
            if (Objects.equals(requested.get(model.getUid()), model.getName())
                    && requested.containsKey(model.getUid())
                    && !model.isDeleted() && !remoteIds.contains(model.getName())) {
                toDelete.add(model);
            }
        }
        if (toDelete.size() != requested.size()) {
            throw new IllegalArgumentException("Model list changed; review the missing models again");
        }
        for (LlmModelEntity model : toDelete) {
            model.setDeleted(true);
            modelRepository.save(model);
        }
        return toDelete.size();
    }

    private void lockProvider(LlmProviderEntity expected) {
        LlmProviderEntity current = providerRepository.findLockedByUid(expected.getUid())
                .filter(provider -> !provider.isDeleted())
                .orElseThrow(() -> new IllegalArgumentException("Deepseek provider not found"));
        if (!Objects.equals(current.getType(), expected.getType())
                || !Objects.equals(current.getLevel(), expected.getLevel())
                || !Objects.equals(current.getOrgUid(), expected.getOrgUid())
                || !Objects.equals(current.getBaseUrl(), expected.getBaseUrl())
                || !Objects.equals(current.getApiKey(), expected.getApiKey())) {
            throw new IllegalStateException("Deepseek provider changed; retry the operation");
        }
    }

    private Set<String> validatedIds(DeepseekModelListResponse response) {
        if (response == null || !"list".equals(response.getObject())
                || response.getData() == null || response.getData().isEmpty()) {
            throw new IllegalStateException("Deepseek returned an empty or invalid model list");
        }
        Set<String> ids = new HashSet<>();
        for (DeepseekModel model : response.getData()) {
            if (model == null || !StringUtils.hasText(model.getId())
                    || !model.getId().equals(model.getId().trim()) || !ids.add(model.getId())) {
                throw new IllegalStateException("Deepseek returned an invalid model ID");
            }
        }
        return ids;
    }
}
