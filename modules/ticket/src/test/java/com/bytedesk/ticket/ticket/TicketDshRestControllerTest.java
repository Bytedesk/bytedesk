package com.bytedesk.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.bytedesk.core.member.MemberEntity;
import com.bytedesk.core.member.MemberRepository;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserDetailsImpl;
import com.bytedesk.core.rbac.user.UserEntity;

class TicketDshRestControllerTest {

    private final TicketRestService service = mock(TicketRestService.class);
    private final AuthService auth = mock(AuthService.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final TicketDshRestController controller = new TicketDshRestController(service, auth, members);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void login(String channel) {
        UserDetailsImpl principal = mock(UserDetailsImpl.class);
        when(principal.getChannel()).thenReturn(channel);
        when(principal.getOrgUid()).thenReturn("org-a");
        when(principal.getUid()).thenReturn("user-a");
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, java.util.List.of()));
        UserEntity user = mock(UserEntity.class);
        when(user.getUid()).thenReturn("user-a");
        when(auth.getUser()).thenReturn(user);
    }

    @Test
    void rejectsMissingOrForeignOrganizationAndVisitorsBeforeQuery() {
        login("WEB");
        assertThatThrownBy(() -> controller.queryByUid("", "ticket")).isInstanceOf(AccessDeniedException.class);
        when(members.findByUser_UidAndOrgUidAndDeletedFalse("user-a", "org-b"))
                .thenReturn(Optional.of(mock(MemberEntity.class)));
        assertThatThrownBy(() -> controller.queryByUid("org-b", "ticket")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.query("org-b", null, null, null, null, null, null, 0, 10))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.queryByUid("org-a", "ticket")).isInstanceOf(AccessDeniedException.class);
        login("WEB_VISITOR");
        assertThatThrownBy(() -> controller.queryByUid("org-a", "ticket")).isInstanceOf(AccessDeniedException.class);
        verify(service, never()).queryByUid(any());
        verify(service, never()).queryByOrgForWorkbench(any());
    }

    @Test
    void buildsFreshScopedRequestsAndUsesWorkbenchVisibility() {
        login("WEB");
        when(members.findByUser_UidAndOrgUidAndDeletedFalse("user-a", "org-a"))
                .thenReturn(Optional.of(mock(MemberEntity.class)));
        when(service.queryByOrgForWorkbench(any())).thenReturn(Page.empty());
        when(service.queryByUid(any())).thenReturn(new TicketResponse());

        controller.queryByUid("org-a", "ticket-a");
        controller.query("org-a", "user-b", "search", null, null, null, null, 1, 5);

        ArgumentCaptor<TicketRequest> detail = ArgumentCaptor.forClass(TicketRequest.class);
        verify(service).queryByUid(detail.capture());
        assertThat(detail.getValue().getOrgUid()).isEqualTo("org-a");
        assertThat(detail.getValue().getUid()).isEqualTo("ticket-a");
        assertThat(detail.getValue().getThreadUid()).isNull();
        assertThat(detail.getValue().getChannel()).isNull();
        ArgumentCaptor<TicketRequest> list = ArgumentCaptor.forClass(TicketRequest.class);
        verify(service).queryByOrgForWorkbench(list.capture());
        assertThat(list.getValue().getOrgUid()).isEqualTo("org-a");
        assertThat(list.getValue().getUserUid()).isEqualTo("user-b");
        assertThat(list.getValue().getPageSize()).isEqualTo(5);
        assertThat(list.getValue().getChannel()).isNull();
        assertThat(list.getValue().getVisibilityOrgAdmin()).isNull();
        assertThatThrownBy(() -> controller.query("org-a", null, null, null, null, null, null, 0, 51))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bothEndpointsRequireTicketReadPermission() throws Exception {
        assertThat(TicketDshRestController.class.getMethod("queryByUid", String.class, String.class)
                .getAnnotation(PreAuthorize.class).value()).isEqualTo(TicketPermissions.HAS_TICKET_READ);
        assertThat(TicketDshRestController.class.getMethod("query", String.class, String.class, String.class,
                String.class, String.class, String.class, String.class, int.class, int.class)
                .getAnnotation(PreAuthorize.class).value()).isEqualTo(TicketPermissions.HAS_TICKET_READ);
    }

    @Test
    void methodSecurityRejectsAuthenticatedUserWithoutTicketRead() {
        login("WEB");
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(SecurityTestConfig.class)) {
            TicketDshRestController secured = context.getBean(TicketDshRestController.class);
            assertThatThrownBy(() -> secured.queryByUid("org-a", "ticket"))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> secured.query("org-a", null, null, null, null, null, null, 0, 10))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void httpBindingDoesNotForwardForgedVisibilityParameters() throws Exception {
        login("WEB");
        when(members.findByUser_UidAndOrgUidAndDeletedFalse("user-a", "org-a"))
                .thenReturn(Optional.of(mock(MemberEntity.class)));
        when(service.queryByOrgForWorkbench(any())).thenReturn(Page.empty());
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(get("/api/v1/ticket/dsh/query/org")
                .param("orgUid", "org-a")
                .param("channel", "WEB_ADMIN")
                .param("superUser", "true")
                .param("visibilityOrgAdmin", "true"))
                .andExpect(status().isOk());
        ArgumentCaptor<TicketRequest> request = ArgumentCaptor.forClass(TicketRequest.class);
        verify(service).queryByOrgForWorkbench(request.capture());
        assertThat(request.getValue().getChannel()).isNull();
        assertThat(request.getValue().getSuperUser()).isFalse();
        assertThat(request.getValue().getVisibilityOrgAdmin()).isNull();
        mvc.perform(get("/api/v1/ticket/dsh/query/org")).andExpect(status().isBadRequest());
    }

    @Configuration
    @EnableMethodSecurity
    static class SecurityTestConfig {
        @Bean
        TicketDshRestController dshController() {
            return new TicketDshRestController(mock(TicketRestService.class), mock(AuthService.class),
                    mock(MemberRepository.class));
        }
    }
}
