/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 18:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.core.llm.LlmProviderConstants;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.organization.OrganizationEntity;
import com.bytedesk.core.rbac.user.UserEntity;

/** Shared fixtures for Aliyun extension tests. */
public final class AliyunTestSupport {

    private AliyunTestSupport() {
    }

    /** Enabled support with allow-global=true and both global keys configured. */
    public static AliyunRestClientSupport support(
            LlmProviderRestService llmProviderRestService,
            AuthService authService,
            String dashscopeBaseUrl,
            String openaiBaseUrl) {
        return new AliyunRestClientSupport(
                RestClient.builder(),
                new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()),
                new FixedProvider<>(llmProviderRestService),
                new FixedProvider<>(authService),
                "sk-dashscope-global",
                dashscopeBaseUrl,
                "sk-openai-global",
                openaiBaseUrl,
                true,
                true);
    }

    public static AliyunRestClientSupport disabledSupport() {
        return new AliyunRestClientSupport(
                RestClient.builder(),
                new AcceptEncodingIdentityRestClientCustomizer(new MockEnvironment()),
                new FixedProvider<>(mock(LlmProviderRestService.class)),
                new FixedProvider<>(mock(AuthService.class)),
                "sk-dashscope-global",
                "https://dashscope.aliyuncs.com/api/v1",
                "sk-openai-global",
                "https://dashscope.aliyuncs.com/compatible-mode/v1",
                false,
                false);
    }

    public static AliyunAdminAccess adminAccess(AliyunRestClientSupport support) {
        return new AliyunAdminAccess(support);
    }

    public static LlmProviderEntity provider(String uid, String type, String level, String orgUid, String apiKey,
            String baseUrl) {
        LlmProviderEntity provider = new LlmProviderEntity();
        provider.setUid(uid);
        provider.setType(type);
        provider.setLevel(level);
        provider.setOrgUid(orgUid);
        provider.setApiKey(apiKey);
        provider.setBaseUrl(baseUrl);
        provider.setEnabled(true);
        return provider;
    }

    public static LlmProviderEntity dashscopeOrgProvider(String uid, String orgUid) {
        return provider(uid, LlmProviderConstants.DASHSCOPE, LevelEnum.ORGANIZATION.name(), orgUid, "sk-org-dashscope",
                "http://127.0.0.1:1/api/v1");
    }

    public static UserEntity user(String orgUid, boolean superUser) {
        UserEntity user = new UserEntity();
        user.setUid("user-1");
        if (orgUid != null) {
            OrganizationEntity organization = new OrganizationEntity();
            organization.setUid(orgUid);
            user.setCurrentOrganization(organization);
        }
        user.setSuperUser(superUser);
        return user;
    }

    public static AuthService authServiceFor(UserEntity user, boolean orgAdmin) {
        AuthService authService = mock(AuthService.class);
        when(authService.getCurrentUser()).thenReturn(user);
        when(authService.isOrgAdminOrSuperUser()).thenReturn(orgAdmin);
        return authService;
    }

    public static AuthService anonymous() {
        AuthService authService = mock(AuthService.class);
        when(authService.getCurrentUser()).thenReturn(null);
        when(authService.isOrgAdminOrSuperUser()).thenReturn(false);
        return authService;
    }

    /** Minimal ObjectProvider implementation: fixed instance. */
    public record FixedProvider<T>(T instance) implements ObjectProvider<T> {

        @Override
        public T getObject(Object... args) {
            return instance;
        }

        @Override
        public T getObject() {
            return instance;
        }

        @Override
        public T getIfAvailable() {
            return instance;
        }

        @Override
        public T getIfUnique() {
            return instance;
        }
    }

    public static LlmProviderRestService providers(LlmProviderEntity... entities) {
        LlmProviderRestService restService = mock(LlmProviderRestService.class);
        for (LlmProviderEntity entity : entities) {
            when(restService.findByUid(entity.getUid())).thenReturn(Optional.of(entity));
        }
        return restService;
    }
}
