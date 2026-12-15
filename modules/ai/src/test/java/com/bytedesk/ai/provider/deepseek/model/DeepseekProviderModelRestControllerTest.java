package com.bytedesk.ai.provider.deepseek.model;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;

import com.bytedesk.ai.provider.deepseek.DeepseekProviderAccess;
import com.bytedesk.core.rbac.auth.AuthService;

class DeepseekProviderModelRestControllerTest {

    @Configuration
    @EnableMethodSecurity
    static class MethodSecurityConfig {}

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requiresSeparateModelCreateAndDeleteAuthorities() {
        DeepseekProviderAccess access = mock(DeepseekProviderAccess.class);
        DeepseekModelService upstream = mock(DeepseekModelService.class);
        DeepseekModelCatalogService catalog = mock(DeepseekModelCatalogService.class);
        AuthService auth = mock(AuthService.class);
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(MethodSecurityConfig.class);
            context.registerBean(DeepseekProviderModelRestController.class,
                    () -> new DeepseekProviderModelRestController(access, upstream, catalog, auth));
            context.refresh();
            DeepseekProviderModelRestController controller = context.getBean(DeepseekProviderModelRestController.class);

            SecurityContextHolder.getContext().setAuthentication(
                    new TestingAuthenticationToken("user", "password", "LLM_PROVIDER_READ", "LLM_MODEL_CREATE"));
            assertThrows(AccessDeniedException.class, () -> controller.missing("provider"));
            assertThrows(AccessDeniedException.class, () -> controller.deleteMissing("provider",
                    List.of(new DeepseekModelCatalogService.MissingModel("uid", "model", null))));

            SecurityContextHolder.getContext().setAuthentication(
                    new TestingAuthenticationToken("user", "password", "LLM_PROVIDER_READ", "LLM_MODEL_DELETE"));
            assertThrows(AccessDeniedException.class, () -> controller.sync("provider"));
            when(access.require("provider")).thenThrow(new AccessDeniedException("wrong organization"));
            assertThrows(AccessDeniedException.class, () -> controller.missing("provider"));
            verify(upstream, never()).list("provider");
        }
    }
}
