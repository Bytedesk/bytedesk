package com.bytedesk.ai.provider.deepseek;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.core.llm.LlmProviderConstants;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class DeepseekProviderAccess {

    private final LlmProviderRestService providerService;
    private final AuthService authService;

    public LlmProviderEntity require(String providerUid) {
        if (!StringUtils.hasText(providerUid)) {
            throw new IllegalArgumentException("Deepseek provider UID is required");
        }
        UserEntity user = authService.getCurrentUser();
        LlmProviderEntity provider = providerService.findByUid(providerUid)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new IllegalArgumentException("Deepseek provider not found"));
        if (user == null || (!user.isSuperUser()
                && (!LevelEnum.ORGANIZATION.name().equals(provider.getLevel())
                    || !StringUtils.hasText(user.getOrgUid())
                    || !user.getOrgUid().equals(provider.getOrgUid())))) {
            throw new AccessDeniedException("Access to Deepseek provider denied");
        }
        if (!LlmProviderConstants.DEEPSEEK.equals(provider.getType())) {
            throw new IllegalArgumentException("Provider is not a Deepseek provider");
        }
        if (!StringUtils.hasText(provider.getApiKey())) {
            throw new IllegalArgumentException("Deepseek provider api key is not configured");
        }
        return provider;
    }
}
