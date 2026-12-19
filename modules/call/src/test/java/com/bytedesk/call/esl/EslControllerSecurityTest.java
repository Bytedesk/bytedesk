package com.bytedesk.call.esl;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import com.bytedesk.call.xml_curl_trace.XmlCurlTraceService;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = EslControllerSecurityTest.Config.class)
class EslControllerSecurityTest {

    @Autowired
    private EslController controller;

    @Autowired
    private EslEventStreamService streamService;

    @Autowired
    private AuthService authService;

    @Autowired
    private EslUserExtensionResolver resolver;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
        reset(authService, resolver, streamService);
    }

    @Test
    void userCanSubscribeButCannotAccessAdminStatus() {
        authenticate("ROLE_USER");
        UserEntity user = mock(UserEntity.class);
        when(user.getUid()).thenReturn("user-1");
        when(authService.requireUser()).thenReturn(user);
        when(resolver.findExtensions("user-1")).thenReturn(Set.of("1101"));

        controller.streamEvents(null, null);
        verify(streamService).subscribeForUser(eq(null), eq(null), eq(Set.of("1101")), any());
        assertThrows(AccessDeniedException.class, () -> controller.status());
    }

    @Test
    void unrelatedRoleCannotSubscribe() {
        authenticate("ROLE_VISITOR");

        assertThrows(AccessDeniedException.class, () -> controller.streamEvents(null, null));
    }

    @Test
    void userWithoutBindingCannotSubscribe() {
        authenticate("ROLE_USER");
        UserEntity user = mock(UserEntity.class);
        when(user.getUid()).thenReturn("user-1");
        when(authService.requireUser()).thenReturn(user);
        when(resolver.findExtensions("user-1")).thenReturn(Set.of());

        assertThrows(AccessDeniedException.class, () -> controller.streamEvents(null, null));
    }

    @Test
    void superCanStillSubscribe() {
        authenticate("ROLE_SUPER");
        when(authService.isSuperUser()).thenReturn(true);

        controller.streamEvents(null, null);
        verify(streamService).subscribe(null, null);
    }

    private void authenticate(String role) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("test", null,
                        List.of(new SimpleGrantedAuthority(role))));
    }

    @Configuration
    @EnableMethodSecurity
    static class Config {

        @Bean
        EslEventStreamService streamService() {
            return mock(EslEventStreamService.class);
        }

        @Bean
        EslController controller(EslEventStreamService streamService,
                ObjectProvider<XmlCurlTraceService> traceService, AuthService authService,
                ObjectProvider<EslUserExtensionResolver> resolver) {
            return new EslController(mock(EslService.class), streamService, traceService, authService, resolver);
        }

        @Bean
        AuthService authService() {
            return mock(AuthService.class);
        }

        @Bean
        EslUserExtensionResolver resolver() {
            return mock(EslUserExtensionResolver.class);
        }
    }
}
