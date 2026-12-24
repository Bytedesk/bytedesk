package com.bytedesk.ai.evaluation.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import com.bytedesk.ai.evaluation.dataset.EvalDatasetEntity;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetRepository;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetRequest;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetVersionEntity;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetVersionRepository;
import com.bytedesk.ai.robot.RobotEntity;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotRepository;
import com.bytedesk.ai.robot_settings.RobotSettingsEntity;
import com.bytedesk.ai.robot_tool.RobotToolConfig;
import com.bytedesk.ai.robot_tool.RobotToolsSettingsEntity;
import com.bytedesk.core.exception.ApiException;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.kbase.kbase.KbaseRepository;

@ExtendWith(MockitoExtension.class)
class EvalRunPreflightServiceTest {

    @Mock
    private EvalDatasetRepository datasetRepository;

    @Mock
    private EvalDatasetVersionRepository versionRepository;

    @Mock
    private RobotRepository robotRepository;

    @Mock
    private AuthService authService;

    @Mock
    private KbaseRepository kbaseRepository;

    @Mock
    private ObjectProvider<EvalRobotToolPolicy> toolPolicyProvider;

    private EvalRunPreflightService service;

    @BeforeEach
    void setUp() {
        service = new EvalRunPreflightService(datasetRepository, versionRepository, robotRepository, authService,
                kbaseRepository, toolPolicyProvider);
    }

    @Test
    void preflightRejectsRobotFromAnotherOrganization() {
        useOrganization("org-current");
        when(versionRepository.findByUidAndOrgUidAndDeletedFalse("version-1", "org-current"))
                .thenReturn(Optional.of(version("version-1", "dataset-1", "PUBLISHED")));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset("dataset-1", "org-current")));
        when(robotRepository.findByUid("robot-foreign")).thenReturn(Optional.of(robot("robot-foreign", "org-attacker")));

        ApiException exception = assertThrows(ApiException.class,
                () -> service.preflight(EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-foreign")
                        .orgUid("org-attacker").build()));

        assertEquals(404, exception.status());
    }

    @Test
    void preflightFailsClosedWhenToolPolicyIsUnavailable() {
        useOrganization("org-current");
        when(versionRepository.findByUidAndOrgUidAndDeletedFalse("version-1", "org-current"))
                .thenReturn(Optional.of(version("version-1", "dataset-1", "PUBLISHED")));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset("dataset-1", "org-current")));
        RobotEntity robot = robot("robot-1", "org-current");
        robot.getLlm().setTools(List.of("order_query"));
        when(robotRepository.findByUid("robot-1")).thenReturn(Optional.of(robot));
        when(toolPolicyProvider.getIfAvailable()).thenReturn(null);

        EvalRunPreflightResponse response = service
                .preflight(EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-1").build());

        assertFalse(response.isRunnable());
        assertTrue(response.getBlockers().stream().anyMatch(blocker -> "TOOL_POLICY_UNAVAILABLE".equals(blocker.getCode())));
        assertTrue(response.getBlockers().stream().anyMatch(blocker -> "ROBOT_HAS_TOOLS".equals(blocker.getCode())));
    }

    @Test
    void preflightRequiresPublishedVersion() {
        useOrganization("org-current");
        when(versionRepository.findByUidAndOrgUidAndDeletedFalse("version-1", "org-current"))
                .thenReturn(Optional.of(version("version-1", "dataset-1", "DRAFT")));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset("dataset-1", "org-current")));
        when(robotRepository.findByUid("robot-1")).thenReturn(Optional.of(robot("robot-1", "org-current")));

        EvalRunPreflightResponse response = service
                .preflight(EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-1").build());

        assertFalse(response.isRunnable());
        assertEquals(List.of("ISOLATION_UNVERIFIED", "VERSION_NOT_PUBLISHED"),
                response.getBlockers().stream().map(blocker -> blocker.getCode()).toList());
    }

    @Test
    void preflightBlocksEmptyPublishedVersion() {
        useOrganization("org-current");
        EvalDatasetVersionEntity empty = EvalDatasetVersionEntity.builder().uid("version-1").datasetUid("dataset-1")
                .orgUid("org-current").versionNumber(1).status("PUBLISHED").tasksJson("[]").taskCount(0).build();
        when(versionRepository.findByUidAndOrgUidAndDeletedFalse("version-1", "org-current"))
                .thenReturn(Optional.of(empty));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset("dataset-1", "org-current")));
        when(robotRepository.findByUid("robot-1")).thenReturn(Optional.of(robot("robot-1", "org-current")));

        EvalRunPreflightResponse response = service
                .preflight(EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-1").build());

        assertFalse(response.isRunnable());
        assertEquals(List.of("ISOLATION_UNVERIFIED", "VERSION_EMPTY"),
                response.getBlockers().stream().map(blocker -> blocker.getCode()).toList());
    }

    @Test
    void preflightReportsDisabledAndUnregisteredTools() {
        useOrganization("org-current");
        when(versionRepository.findByUidAndOrgUidAndDeletedFalse("version-1", "org-current"))
                .thenReturn(Optional.of(version("version-1", "dataset-1", "PUBLISHED")));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset("dataset-1", "org-current")));
        RobotEntity robot = robot("robot-1", "org-current");
        robot.getLlm().setTools(List.of("order_query", "kb_search", "ghost_tool"));
        when(robotRepository.findByUid("robot-1")).thenReturn(Optional.of(robot));
        EvalRobotToolPolicy policy = mock(EvalRobotToolPolicy.class);
        when(toolPolicyProvider.getIfAvailable()).thenReturn(policy);
        when(policy.evaluate(anyString(), anyString())).thenAnswer(invocation -> {
            String toolName = invocation.getArgument(0);
            return switch (toolName) {
                case "order_query" -> EvalRobotToolPolicy.ToolVerdict.registered("order_query", true);
                case "kb_search" -> EvalRobotToolPolicy.ToolVerdict.registered("kb_search", false);
                default -> EvalRobotToolPolicy.ToolVerdict.unregistered(toolName);
            };
        });

        EvalRunPreflightResponse response = service
                .preflight(EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-1").build());

        assertFalse(response.isRunnable());
        List<String> codes = response.getBlockers().stream().map(blocker -> blocker.getCode()).toList();
        assertTrue(codes.contains("TOOL_DISABLED"));
        assertTrue(codes.contains("TOOL_UNREGISTERED"));
        assertTrue(codes.contains("ROBOT_HAS_TOOLS"));
        assertFalse(codes.contains("TOOL_POLICY_UNAVAILABLE"));
        assertEquals(3, response.getRobotSnapshot().getTools().size());
        assertTrue(response.getRobotSnapshot().getTools().stream()
                .anyMatch(tool -> "ghost_tool".equals(tool.getName()) && "UNREGISTERED".equals(tool.getStatus())));
    }

    @Test
    void preflightDoesNotAuthorizeToollessRobotWithoutIsolationEvidence() {
        useOrganization("org-current");
        when(versionRepository.findByUidAndOrgUidAndDeletedFalse("version-1", "org-current"))
                .thenReturn(Optional.of(version("version-1", "dataset-1", "PUBLISHED")));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset("dataset-1", "org-current")));
        when(robotRepository.findByUid("robot-1")).thenReturn(Optional.of(robot("robot-1", "org-current")));

        EvalRunPreflightResponse response = service
                .preflight(EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-1").build());

        assertFalse(response.isRunnable());
        assertEquals(List.of("ISOLATION_UNVERIFIED"),
                response.getBlockers().stream().map(blocker -> blocker.getCode()).toList());
        assertEquals("org-current", response.getRobotSnapshot().getOrgUid());
        assertEquals("text-model", response.getRobotSnapshot().getTextModel());
        verifyNoInteractions(kbaseRepository);
    }

    @Test
    void preflightOnlyReturnsAnActiveKnowledgeBaseInTheAuthenticatedOrganization() {
        RobotEntity robot = robotWithPublishedVersion();
        robot.setKbEnabled(true);
        robot.setKbUid("kb-1");
        when(kbaseRepository.existsByUidAndOrgUidAndDeletedFalse("kb-1", "org-current")).thenReturn(true, false);

        EvalDatasetRequest request = EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-1")
                .orgUid("org-foreign").build();
        EvalRunPreflightResponse owned = service.preflight(request);
        assertEquals("kb-1", owned.getRobotSnapshot().getKbUid());
        assertEquals(List.of("ISOLATION_UNVERIFIED"),
                owned.getBlockers().stream().map(blocker -> blocker.getCode()).toList());

        EvalRunPreflightResponse unavailable = service.preflight(request);
        assertFalse(unavailable.isRunnable());
        assertNull(unavailable.getRobotSnapshot().getKbUid());
        EvalRunPreflightResponse.Blocker blocker = unavailable.getBlockers().stream()
                .filter(item -> "KB_UNAVAILABLE".equals(item.getCode())).findFirst().orElseThrow();
        assertNull(blocker.getSubject());
    }

    @Test
    void preflightReportsMissingKnowledgeBaseAndEnabledWebSearch() {
        RobotEntity robot = robotWithPublishedVersion();
        robot.setKbEnabled(true);
        robot.getLlm().setSearch(true);

        EvalRunPreflightResponse response = service
                .preflight(EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-1").build());

        assertFalse(response.isRunnable());
        assertEquals(List.of("ISOLATION_UNVERIFIED", "WEB_SEARCH_UNVERIFIED", "KB_UID_REQUIRED"),
                response.getBlockers().stream().map(blocker -> blocker.getCode()).toList());
        verifyNoInteractions(kbaseRepository);
    }

    private RobotEntity robotWithPublishedVersion() {
        useOrganization("org-current");
        when(versionRepository.findByUidAndOrgUidAndDeletedFalse("version-1", "org-current"))
                .thenReturn(Optional.of(version("version-1", "dataset-1", "PUBLISHED")));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset("dataset-1", "org-current")));
        RobotEntity robot = robot("robot-1", "org-current");
        when(robotRepository.findByUid("robot-1")).thenReturn(Optional.of(robot));
        return robot;
    }

    @Test
    void preflightMergesPublishedToolSettingsIntoRobotTools() {
        useOrganization("org-current");
        when(versionRepository.findByUidAndOrgUidAndDeletedFalse("version-1", "org-current"))
                .thenReturn(Optional.of(version("version-1", "dataset-1", "PUBLISHED")));
        when(datasetRepository.findByUidAndOrgUidAndDeletedFalse("dataset-1", "org-current"))
                .thenReturn(Optional.of(dataset("dataset-1", "org-current")));
        when(robotRepository.findByUid("robot-1")).thenReturn(Optional.of(robot("robot-1", "org-current",
                List.of(RobotToolConfig.builder().key("kb_search").name("kb_search").enabled(true).build()))));
        when(toolPolicyProvider.getIfAvailable()).thenReturn(null);

        // llm.tools 为空，但已发布 toolsSettings 声明了 kb_search：预检必须看到它并 fail-closed
        EvalRunPreflightResponse response = service
                .preflight(EvalDatasetRequest.builder().versionUid("version-1").robotUid("robot-1").build());

        assertFalse(response.isRunnable());
        assertEquals(List.of("kb_search"), response.getRobotSnapshot().getTools().stream()
                .map(tool -> tool.getName()).toList());
        assertTrue(response.getBlockers().stream().anyMatch(b -> "TOOL_POLICY_UNAVAILABLE".equals(b.getCode())));
    }

    private void useOrganization(String orgUid) {
        UserEntity user = mock(UserEntity.class);
        when(user.getOrgUid()).thenReturn(orgUid);
        when(authService.requireUser()).thenReturn(user);
    }

    private EvalDatasetEntity dataset(String uid, String orgUid) {
        return EvalDatasetEntity.builder().uid(uid).orgUid(orgUid).name("客服回归集").build();
    }

    private EvalDatasetVersionEntity version(String uid, String datasetUid, String status) {
        return EvalDatasetVersionEntity.builder().uid(uid).datasetUid(datasetUid).orgUid("org-current")
                .versionNumber(1).status(status).tasksJson("[]").taskCount(3).build();
    }

    private RobotEntity robot(String uid, String orgUid) {
        return robot(uid, orgUid, List.of());
    }

    private RobotEntity robot(String uid, String orgUid, List<RobotToolConfig> toolConfigs) {
        RobotEntity robot = RobotEntity.builder().uid(uid).orgUid(orgUid).name(uid).nickname(uid)
                .llm(RobotLlm.builder().textModel("text-model").build()).build();
        RobotSettingsEntity settings = RobotSettingsEntity.builder().build();
        settings.setOrgUid(orgUid);
        RobotToolsSettingsEntity toolsSettings = RobotToolsSettingsEntity.builder().enabled(true)
                .toolConfigs(new java.util.ArrayList<>(toolConfigs)).build();
        toolsSettings.setOrgUid(orgUid);
        settings.setToolsSettings(toolsSettings);
        robot.setSettings(settings);
        return robot;
    }
}
