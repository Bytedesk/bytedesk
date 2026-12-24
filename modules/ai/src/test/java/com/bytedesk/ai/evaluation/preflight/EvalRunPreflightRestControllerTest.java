package com.bytedesk.ai.evaluation.preflight;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.bytedesk.ai.evaluation.dataset.EvalDatasetRequest;

class EvalRunPreflightRestControllerTest {

    @Configuration
    @EnableMethodSecurity
    static class MethodSecurityConfig {}

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bindsPreflightQueryAndReturnsBlockedResultForRobotReader() throws Exception {
        EvalRunPreflightService service = mock(EvalRunPreflightService.class);
        when(service.preflight(argThat(request -> "version-1".equals(request.getVersionUid())
                && "robot-1".equals(request.getRobotUid()))))
                .thenReturn(EvalRunPreflightResponse.builder()
                        .versionUid("version-1")
                        .blockers(List.of(new EvalRunPreflightResponse.Blocker(
                                "ISOLATION_UNVERIFIED", "Isolation not verified", null)))
                        .build());
        authenticate("ROBOT_READ");
        try (AnnotationConfigApplicationContext context = createContext(service)) {
            MockMvcBuilders.standaloneSetup(context.getBean(EvalRunPreflightRestController.class)).build()
                    .perform(get("/api/v1/eval/runs/preflight")
                            .param("versionUid", "version-1")
                            .param("robotUid", "robot-1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.versionUid").value("version-1"))
                    .andExpect(jsonPath("$.data.runnable").value(false))
                    .andExpect(jsonPath("$.data.blockers[0].code").value("ISOLATION_UNVERIFIED"));
        }
    }

    @Test
    void deniesUserWithoutRobotReadBeforeReadingConfiguration() {
        EvalRunPreflightService service = mock(EvalRunPreflightService.class);
        authenticate("ROBOT_UPDATE");
        try (AnnotationConfigApplicationContext context = createContext(service)) {
            EvalRunPreflightRestController controller = context.getBean(EvalRunPreflightRestController.class);
            assertThrows(AccessDeniedException.class, () -> controller.preflight(new EvalDatasetRequest()));
            verifyNoInteractions(service);
        }
    }

    private static AnnotationConfigApplicationContext createContext(EvalRunPreflightService service) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(MethodSecurityConfig.class);
        context.registerBean(EvalRunPreflightRestController.class, () -> new EvalRunPreflightRestController(service));
        context.refresh();
        return context;
    }

    private static void authenticate(String authority) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("user", null, authority));
    }
}
