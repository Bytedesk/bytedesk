package com.bytedesk.ai.provider.deepseek.balance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekProviderAccess;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;

class DeepseekProviderBalanceRestControllerTest {

    private final DeepseekBalanceService balanceService = mock(DeepseekBalanceService.class);
    private final LlmProviderRestService providerService = mock(LlmProviderRestService.class);
    private final AuthService authService = mock(AuthService.class);
    private final UserEntity user = mock(UserEntity.class);
    private final LlmProviderEntity provider = new LlmProviderEntity();
    private final DeepseekProviderBalanceRestController controller =
            new DeepseekProviderBalanceRestController(balanceService, new DeepseekProviderAccess(providerService, authService));

    @BeforeEach
    void setUp() {
        provider.setType("deepseek");
        provider.setLevel(LevelEnum.ORGANIZATION.name());
        provider.setOrgUid("org-1");
        provider.setApiKey("test-key");
        when(authService.getCurrentUser()).thenReturn(user);
        when(user.getOrgUid()).thenReturn("org-1");
        when(providerService.findByUid("p1")).thenReturn(Optional.of(provider));
    }

    @Test
    void queriesConfiguredProviderForItsOrganization() {
        DeepseekBalanceResponse balance = new DeepseekBalanceResponse();
        when(balanceService.getBalance("p1")).thenReturn(balance);
        assertEquals(balance, controller.getBalance("p1").getBody().getData());
        verify(balanceService).getBalance("p1");
    }

    @Test
    void refusesMissingKeyWithoutCallingUpstream() {
        provider.setApiKey("  ");
        assertThrows(IllegalArgumentException.class, () -> controller.getBalance("p1"));
        verify(balanceService, never()).getBalance(anyString());
    }

    @Test
    void refusesOtherOrganizationAndPlatformProviders() {
        when(user.getOrgUid()).thenReturn("other");
        assertThrows(AccessDeniedException.class, () -> controller.getBalance("p1"));
        provider.setLevel(LevelEnum.PLATFORM.name());
        assertThrows(AccessDeniedException.class, () -> controller.getBalance("p1"));
        verify(balanceService, never()).getBalance(anyString());
    }

    @Test
    void superuserCanQueryPlatformProvider() {
        when(user.isSuperUser()).thenReturn(true);
        provider.setLevel(LevelEnum.PLATFORM.name());
        controller.getBalance("p1");
        verify(balanceService).getBalance("p1");
    }

    @Test
    void reportsUpstreamAuthenticationFailure() {
        when(balanceService.getBalance("p1"))
                .thenThrow(new DeepseekApiException(401, "Authentication Fails"));
        var result = controller.getBalance("p1").getBody();
        assertEquals(401, result.getCode());
        assertEquals("Authentication Fails", result.getMessage());
    }

    @Test
    void refusesWrongTypeDeletedAndBlankUid() {
        provider.setType("openai");
        assertThrows(IllegalArgumentException.class, () -> controller.getBalance("p1"));
        provider.setDeleted(true);
        assertThrows(IllegalArgumentException.class, () -> controller.getBalance("p1"));
        assertThrows(IllegalArgumentException.class, () -> controller.getBalance(" "));
        verify(balanceService, never()).getBalance(anyString());
    }
}
