package com.bytedesk.ai.evaluation.preflight;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.evaluation.dataset.EvalDatasetEntity;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetRepository;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetRequest;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetVersionEntity;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetVersionRepository;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetVersionStatusEnum;
import com.bytedesk.ai.robot.RobotEntity;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.RobotRepository;
import com.bytedesk.ai.robot_settings.RobotSettingsEntity;
import com.bytedesk.ai.robot_tool.RobotToolConfig;
import com.bytedesk.ai.robot_tool.RobotToolsSettingsEntity;
import com.bytedesk.core.exception.ApiException;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.kbase.kbase.KbaseRepository;

import lombok.RequiredArgsConstructor;

/**
 * 只读配置盘点，不解析运行时回调，也不授予运行权限。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EvalRunPreflightService {

    static final String BLOCKER_VERSION_NOT_PUBLISHED = "VERSION_NOT_PUBLISHED";
    static final String BLOCKER_VERSION_EMPTY = "VERSION_EMPTY";
    static final String BLOCKER_ISOLATION_UNVERIFIED = "ISOLATION_UNVERIFIED";
    static final String BLOCKER_ROBOT_LLM_DISABLED = "ROBOT_LLM_DISABLED";
    static final String BLOCKER_WEB_SEARCH_UNVERIFIED = "WEB_SEARCH_UNVERIFIED";
    static final String BLOCKER_KB_UID_REQUIRED = "KB_UID_REQUIRED";
    static final String BLOCKER_KB_UNAVAILABLE = "KB_UNAVAILABLE";
    static final String BLOCKER_ROBOT_HAS_TOOLS = "ROBOT_HAS_TOOLS";
    static final String BLOCKER_TOOL_POLICY_UNAVAILABLE = "TOOL_POLICY_UNAVAILABLE";
    static final String BLOCKER_TOOL_DISABLED = "TOOL_DISABLED";
    static final String BLOCKER_TOOL_UNREGISTERED = "TOOL_UNREGISTERED";

    private final EvalDatasetRepository datasetRepository;
    private final EvalDatasetVersionRepository versionRepository;
    private final RobotRepository robotRepository;
    private final AuthService authService;
    private final KbaseRepository kbaseRepository;
    private final ObjectProvider<EvalRobotToolPolicy> toolPolicyProvider;

    public EvalRunPreflightResponse preflight(EvalDatasetRequest request) {
        if (request == null) {
            throw ApiException.badRequest("EVAL_REQUEST_REQUIRED", "Request body is required");
        }
        String orgUid = requireOrganization();
        EvalDatasetVersionEntity version = requireVersion(request.getVersionUid(), orgUid);
        EvalDatasetEntity dataset = datasetRepository.findByUidAndOrgUidAndDeletedFalse(version.getDatasetUid(), orgUid)
                .orElseThrow(() -> ApiException.notFound("Dataset not found"));

        List<EvalRunPreflightResponse.Blocker> blockers = new ArrayList<>();
        blockers.add(blocker(BLOCKER_ISOLATION_UNVERIFIED, "Execution isolation has not been verified", null));
        if (!EvalDatasetVersionStatusEnum.PUBLISHED.name().equals(version.getStatus())) {
            blockers.add(blocker(BLOCKER_VERSION_NOT_PUBLISHED, "Dataset version is not published",
                    version.getUid()));
        } else if (version.getTaskCount() <= 0) {
            blockers.add(blocker(BLOCKER_VERSION_EMPTY, "Dataset version has no tasks", version.getUid()));
        }

        RobotEntity robot = requireRobot(request.getRobotUid(), orgUid);
        EvalRunPreflightResponse.RobotSnapshot snapshot = toSnapshot(robot, orgUid, blockers);

        return EvalRunPreflightResponse.builder()
                .datasetUid(dataset.getUid())
                .versionUid(version.getUid())
                .versionNumber(version.getVersionNumber())
                .contentHash(version.getContentHash())
                .taskCount(version.getTaskCount())
                .runnable(false)
                .blockers(blockers)
                .robotSnapshot(snapshot)
                .build();
    }

    private String requireOrganization() {
        String orgUid = authService.requireUser().getOrgUid();
        if (!StringUtils.hasText(orgUid)) {
            throw ApiException.badRequest("EVAL_REQUIRED_FIELD", "active organization is required");
        }
        return orgUid.trim();
    }

    private EvalDatasetVersionEntity requireVersion(String versionUid, String orgUid) {
        if (!StringUtils.hasText(versionUid)) {
            throw ApiException.badRequest("EVAL_REQUIRED_FIELD", "version uid is required");
        }
        return versionRepository.findByUidAndOrgUidAndDeletedFalse(versionUid.trim(), orgUid)
                .orElseThrow(() -> ApiException.notFound("Dataset version not found"));
    }

    /**
     * 机器人按 uid 查询后，必须再次核对组织归属：跨组织 uid 一律按不存在处理，
     * 不向调用方泄露其他组织机器人的任何配置。
     */
    private RobotEntity requireRobot(String robotUid, String orgUid) {
        if (!StringUtils.hasText(robotUid)) {
            throw ApiException.badRequest("EVAL_REQUIRED_FIELD", "robot uid is required");
        }
        return robotRepository.findByUid(robotUid.trim())
                .filter(robot -> !robot.isDeleted() && orgUid.equals(robot.getOrgUid()))
                .orElseThrow(() -> ApiException.notFound("Robot not found"));
    }

    private EvalRunPreflightResponse.RobotSnapshot toSnapshot(RobotEntity robot, String orgUid,
            List<EvalRunPreflightResponse.Blocker> blockers) {
        RobotLlm llm = robot.getLlm() == null ? RobotLlm.builder().enabled(false).build() : robot.getLlm();
        if (!Boolean.TRUE.equals(llm.getEnabled())) {
            blockers.add(blocker(BLOCKER_ROBOT_LLM_DISABLED, "Robot LLM is disabled", robot.getUid()));
        }
        if (Boolean.TRUE.equals(llm.getSearch())) {
            blockers.add(blocker(BLOCKER_WEB_SEARCH_UNVERIFIED, "Configured web search has no verified sandbox", null));
        }
        String kbUid = resolveScopedKnowledgeBase(robot, orgUid, blockers);

        RobotToolsSettingsEntity toolsSettings = resolvePublishedToolsSettings(robot);
        boolean toolsEnabled = toolsSettings != null && !Boolean.FALSE.equals(toolsSettings.getEnabled());
        Set<String> toolNames = collectToolNames(llm, toolsEnabled ? toolsSettings : null, blockers);

        List<EvalRunPreflightResponse.ToolSnapshot> tools = new ArrayList<>(toolNames.size());
        if (toolNames.isEmpty()) {
            return buildSnapshot(robot, llm, kbUid, toolsEnabled, tools);
        }

        blockers.add(blocker(BLOCKER_ROBOT_HAS_TOOLS, "Configured tools are not authorized for sandbox execution",
                robot.getUid()));
        EvalRobotToolPolicy policy = toolPolicyProvider.getIfAvailable();
        if (policy == null) {
            blockers.add(blocker(BLOCKER_TOOL_POLICY_UNAVAILABLE,
                    "Tool registry policy is unavailable; robots with tools cannot be evaluated safely",
                    robot.getUid()));
            toolNames.forEach(name -> tools.add(tool(name, "UNVERIFIED",
                    "Tool policy unavailable")));
            return buildSnapshot(robot, llm, kbUid, toolsEnabled, tools);
        }

        for (String name : toolNames) {
            EvalRobotToolPolicy.ToolVerdict verdict = policy.evaluate(name, robot.getOrgUid());
            if (verdict == null) {
                verdict = EvalRobotToolPolicy.ToolVerdict.unregistered(name);
            }
            tools.add(tool(name, verdict.status(), verdict.reason()));
            switch (verdict.status()) {
                case EvalRobotToolPolicy.ToolVerdict.STATUS_REGISTERED -> { }
                case EvalRobotToolPolicy.ToolVerdict.STATUS_DISABLED -> blockers.add(
                        blocker(BLOCKER_TOOL_DISABLED, "Tool is disabled by the registry", name));
                default -> blockers.add(blocker(BLOCKER_TOOL_UNREGISTERED, "Tool is not registered", name));
            }
        }
        return buildSnapshot(robot, llm, kbUid, toolsEnabled, tools);
    }

    private String resolveScopedKnowledgeBase(RobotEntity robot, String orgUid,
            List<EvalRunPreflightResponse.Blocker> blockers) {
        if (!Boolean.TRUE.equals(robot.getKbEnabled())) {
            return null;
        }
        String kbUid = robot.getKbUid();
        if (!StringUtils.hasText(kbUid)) {
            blockers.add(blocker(BLOCKER_KB_UID_REQUIRED, "Knowledge retrieval is enabled without a knowledge base",
                    null));
            return null;
        }
        if (!kbaseRepository.existsByUidAndOrgUidAndDeletedFalse(kbUid, orgUid)) {
            blockers.add(blocker(BLOCKER_KB_UNAVAILABLE, "Knowledge base is unavailable in the active organization",
                    null));
            return null;
        }
        return kbUid;
    }

    /**
     * 只盘点显式名称，不用反射推导回调；没有名称的绑定单独报告为未核验。
     */
    private Set<String> collectToolNames(RobotLlm llm, RobotToolsSettingsEntity toolsSettings,
            List<EvalRunPreflightResponse.Blocker> blockers) {
        Set<String> names = new LinkedHashSet<>();
        if (llm.getTools() != null) {
            llm.getTools().stream().filter(StringUtils::hasText).map(name -> name.trim()).forEach(names::add);
        }
        if (toolsSettings != null && toolsSettings.getToolConfigs() != null) {
            for (RobotToolConfig config : toolsSettings.getToolConfigs()) {
                if (config == null || Boolean.FALSE.equals(config.getEnabled())) {
                    continue;
                }
                if (!StringUtils.hasText(config.getName())) {
                    if (blockers.stream().noneMatch(blocker -> "TOOL_BINDING_UNVERIFIED".equals(blocker.getCode()))) {
                        blockers.add(blocker("TOOL_BINDING_UNVERIFIED",
                                "At least one enabled tool binding has no explicit name", null));
                    }
                    continue;
                }
                names.add(config.getName().trim());
            }
        }
        return names;
    }

    private RobotToolsSettingsEntity resolvePublishedToolsSettings(RobotEntity robot) {
        RobotSettingsEntity settings = robot.getSettings();
        return settings == null ? null : settings.getToolsSettings();
    }

    private EvalRunPreflightResponse.RobotSnapshot buildSnapshot(RobotEntity robot, RobotLlm llm, String kbUid,
            boolean toolsEnabled,
            List<EvalRunPreflightResponse.ToolSnapshot> tools) {
        return EvalRunPreflightResponse.RobotSnapshot.builder()
                .uid(robot.getUid())
                .name(robot.getName())
                .nickname(robot.getNickname())
                .orgUid(robot.getOrgUid())
                .type(robot.getType())
                .llmEnabled(Boolean.TRUE.equals(llm.getEnabled()))
                .searchEnabled(Boolean.TRUE.equals(llm.getSearch()))
                .textProvider(llm.getTextProvider())
                .textModel(llm.getTextModel())
                .kbEnabled(Boolean.TRUE.equals(robot.getKbEnabled()))
                .kbSourceEnabled(!Boolean.FALSE.equals(robot.getKbSourceEnabled()))
                .kbUid(kbUid)
                .toolsEnabled(toolsEnabled)
                .tools(tools)
                .build();
    }

    private EvalRunPreflightResponse.Blocker blocker(String code, String message, String subject) {
        return EvalRunPreflightResponse.Blocker.builder().code(code).message(message).subject(subject).build();
    }

    private EvalRunPreflightResponse.ToolSnapshot tool(String name, String status, String reason) {
        return EvalRunPreflightResponse.ToolSnapshot.builder().name(name).status(status).reason(reason).build();
    }
}
