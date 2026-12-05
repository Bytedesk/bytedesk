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

import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.adminAccess;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.anonymous;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.authServiceFor;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.provider;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.providers;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.support;
import static com.bytedesk.ai.provider.aliyun.AliyunTestSupport.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.core.llm.LlmProviderConstants;
import com.bytedesk.core.rbac.auth.AuthService;

/**
 * 规划 §3.2 / §5：provider 解析失败关闭、租户校验、凭据回退矩阵。
 */
class AliyunRestClientSupportTest {

    private static final UnaryOperator<String> IDENTITY = UnaryOperator.identity();

    @Test
    void globalConnectionRequiresAllowGlobalAndConfiguredKey() {
        AliyunRestClientSupport support = support(providers(), anonymous(), "https://dashscope.aliyuncs.com/api/v1",
                "https://dashscope.aliyuncs.com/compatible-mode/v1");
        AliyunConnection dashscope = support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, null, IDENTITY);
        assertEquals("https://dashscope.aliyuncs.com/api/v1", dashscope.baseUrl());
        assertEquals("sk-dashscope-global", dashscope.apiKey());
        AliyunConnection openai = support.require(AliyunRestClientSupport.PROTOCOL_OPENAI, null, IDENTITY);
        assertEquals("sk-openai-global", openai.apiKey());
    }

    @Test
    void disabledSupportRejectsEverything() {
        AliyunRestClientSupport support = AliyunTestSupport.disabledSupport();
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, null, IDENTITY));
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, ex.getKind());
        assertFalse(support.isAvailable(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, null));
    }

    @Test
    void unknownProviderUidFailsClosedWithoutFallback() {
        LlmProviderRestService restService = providers();
        AliyunRestClientSupport support = support(restService, anonymous(), "https://dashscope.aliyuncs.com/api/v1", "");
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "missing", IDENTITY));
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, ex.getKind());
        assertTrue(ex.getMessage().contains("not found"));
    }

    @Test
    void typeMismatchIsRejectedInsteadOfSilentFallback() {
        LlmProviderEntity openaiProvider = provider("p1", LlmProviderConstants.ALIYUN_OPENAI,
                LevelEnum.PLATFORM.name(), null, "sk-x", "https://x.example.com/compatible-mode/v1");
        AliyunRestClientSupport support = support(providers(openaiProvider), anonymous(), "", "");
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "p1", IDENTITY));
        assertEquals(AliyunProviderException.Kind.INVALID_ARGUMENT, ex.getKind());
        assertTrue(ex.getMessage().contains("type mismatch"));
    }

    @Test
    void deletedOrDisabledProviderIsRejected() {
        LlmProviderEntity deleted = provider("del", LlmProviderConstants.DASHSCOPE, LevelEnum.PLATFORM.name(), null,
                "sk-x", "");
        deleted.setDeleted(true);
        LlmProviderEntity disabled = provider("dis", LlmProviderConstants.DASHSCOPE, LevelEnum.PLATFORM.name(), null,
                "sk-x", "");
        disabled.setEnabled(false);
        AliyunRestClientSupport support = support(providers(deleted, disabled), anonymous(), "", "");
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, assertThrows(AliyunProviderException.class,
                () -> support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "del", IDENTITY)).getKind());
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, assertThrows(AliyunProviderException.class,
                () -> support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "dis", IDENTITY)).getKind());
    }

    @Test
    void organizationProviderRequiresSameOrgUnlessSuperUser() {
        LlmProviderEntity org = provider("org", LlmProviderConstants.DASHSCOPE, LevelEnum.ORGANIZATION.name(), "org-a",
                "sk-org", "");
        AuthService otherOrg = authServiceFor(user("org-b", false), false);
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> support(providers(org), otherOrg, "", "").require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "org", IDENTITY));
        assertEquals(AliyunProviderException.Kind.FORBIDDEN, ex.getKind());

        AuthService sameOrg = authServiceFor(user("org-a", false), false);
        assertEquals("sk-org", support(providers(org), sameOrg, "", "")
                .require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "org", IDENTITY).apiKey());

        AuthService superUser = authServiceFor(user("org-z", true), true);
        assertEquals("sk-org", support(providers(org), superUser, "", "")
                .require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "org", IDENTITY).apiKey());

        // anonymous cannot use organization-level providers
        assertEquals(AliyunProviderException.Kind.FORBIDDEN, assertThrows(AliyunProviderException.class,
                () -> support(providers(org), anonymous(), "", "").require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "org", IDENTITY))
                .getKind());
    }

    @Test
    void organizationProviderWithoutKeyNeverFallsBackToGlobal() {
        LlmProviderEntity org = provider("org", LlmProviderConstants.DASHSCOPE, LevelEnum.ORGANIZATION.name(), "org-a",
                null, "");
        AuthService sameOrg = authServiceFor(user("org-a", false), false);
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> support(providers(org), sameOrg, "", "").require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "org", IDENTITY));
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, ex.getKind());
        assertTrue(ex.getMessage().contains("never fall back"));
    }

    @Test
    void platformProviderFallsBackToGlobalKeyAndIsVisibleToAllTenants() {
        LlmProviderEntity platform = provider("plat", LlmProviderConstants.DASHSCOPE, LevelEnum.PLATFORM.name(), "org-other",
                null, "");
        AuthService anyOrg = authServiceFor(user("org-b", false), false);
        AliyunConnection connection = support(providers(platform), anyOrg, "https://dashscope.aliyuncs.com/api/v1", "")
                .require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "plat", IDENTITY);
        assertEquals("sk-dashscope-global", connection.apiKey());
        assertEquals("https://dashscope.aliyuncs.com/api/v1", connection.baseUrl());
    }

    @Test
    void placeholderKeyIsTreatedAsUnconfigured() {
        LlmProviderEntity org = provider("org", LlmProviderConstants.DASHSCOPE, LevelEnum.ORGANIZATION.name(), "org-a",
                "sk-xxx", "");
        AuthService sameOrg = authServiceFor(user("org-a", false), false);
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, assertThrows(AliyunProviderException.class,
                () -> support(providers(org), sameOrg, "", "").require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, "org", IDENTITY))
                .getKind());
    }

    @Test
    void adminAccessDelegatesToAuthService() {
        AuthService admin = authServiceFor(user("org-a", false), true);
        adminAccess(support(providers(), admin, "", "")).requireAdmin();
        AuthService notAdmin = authServiceFor(user("org-a", false), false);
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> adminAccess(support(providers(), notAdmin, "", "")).requireAdmin());
        assertEquals(AliyunProviderException.Kind.FORBIDDEN, ex.getKind());
    }
}
