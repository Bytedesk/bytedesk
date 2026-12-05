/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.agent;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.volcengine.ark.runtime.exception.ArkHttpException;
import com.volcengine.ark.runtime.models.agent.CreateAgentRequest;
import com.volcengine.ark.runtime.models.agent.UpdateAgentRequest;
import com.volcengine.ark.runtime.models.environment.CreateEnvironmentRequest;
import com.volcengine.ark.runtime.models.environment.StopWorkBody;
import com.volcengine.ark.runtime.models.environment.UpdateEnvironmentRequest;
import com.volcengine.ark.runtime.models.memory.CreateMemoryRequest;
import com.volcengine.ark.runtime.models.memory.CreateMemoryStoreRequest;
import com.volcengine.ark.runtime.models.memory.UpdateMemoryRequest;
import com.volcengine.ark.runtime.models.memory.UpdateMemoryStoreRequest;
import com.volcengine.ark.runtime.models.session.CreateSessionRequest;
import com.volcengine.ark.runtime.models.session.CreateSessionResourceRequest;
import com.volcengine.ark.runtime.models.session.CreateSessionUpgradeRequest;
import com.volcengine.ark.runtime.models.session.SendSessionEventsRequest;
import com.volcengine.ark.runtime.models.session.UpdateSessionRequest;
import com.volcengine.ark.runtime.models.vault.CreateCredentialRequest;
import com.volcengine.ark.runtime.models.vault.CreateVaultRequest;
import com.volcengine.ark.runtime.models.vault.UpdateCredentialRequest;
import com.volcengine.ark.runtime.models.vault.UpdateVaultRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 方舟 Managed Agents 调试接口：{@code /volcengine/agents/**}，仅在 {@code bytedesk.debug=true} 时可用。
 *
 * <p>请求 / 响应直接透传官方 SDK 模型（snake_case JSON），字段含义见各子项文档。</p>
 *
 * <ul>
 * <li>Agent：/agents、/agents/{id}、/agents/{id}/archive、/agents/{id}/versions</li>
 * <li>Session：/sessions、/sessions/{id}、/sessions/{id}/archive、/sessions/{id}/upgrades、/sessions/{id}/events、
 *     /sessions/{id}/events/stream（SSE）、/sessions/{id}/threads/**、/sessions/{id}/resources</li>
 * <li>Vault：/vaults、/vaults/{id}、/vaults/{id}/credentials/**</li>
 * <li>Memory：/memory-stores、/memory-stores/{id}、/memory-stores/{id}/memories/**</li>
 * <li>Skill：/skills（multipart）、/skills/{id}、/skills/{id}/versions（multipart）、/skills/{id}/versions/{v}/content</li>
 * <li>Environment：/environments、/environments/{id}、/environments/{id}/archive、/environments/{id}/work/**</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/volcengine")
@RequiredArgsConstructor
@Tag(name = "Volcengine Managed Agents", description = "Volcengine Ark Managed Agents: Agent / Session / Vault / Memory / Skill / Environment")
public class ArkAgentController {

    /** Session 事件流默认超时（长任务） */
    private static final long SSE_TIMEOUT_MILLIS = 600_000L;

    private final ArkAgentService agentService;

    private final BytedeskProperties bytedeskProperties;

    private final ObjectMapper objectMapper;

    @Qualifier("virtualAsyncExecutor")
    private final java.util.concurrent.ExecutorService executorService;

    // =====================================================================================
    // Agent
    // =====================================================================================

    @Operation(summary = "Create agent")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create agent")
    @PostMapping("/agents")
    public ResponseEntity<JsonResult<Object>> createAgent(@RequestBody CreateAgentRequest request) {
        return handle("volcengine create agent", () -> agentService.createAgent(request));
    }

    @Operation(summary = "Get agent")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get agent")
    @GetMapping("/agents/{agentId}")
    public ResponseEntity<JsonResult<Object>> getAgent(@PathVariable String agentId) {
        return handle("volcengine get agent", () -> agentService.getAgent(agentId));
    }

    @Operation(summary = "Update agent", description = "Must carry the current version for optimistic concurrency")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine update agent")
    @PostMapping("/agents/{agentId}")
    public ResponseEntity<JsonResult<Object>> updateAgent(@PathVariable String agentId,
            @RequestBody UpdateAgentRequest request) {
        return handle("volcengine update agent", () -> agentService.updateAgent(agentId, request));
    }

    @Operation(summary = "Archive agent", description = "Soft delete; archived agents can be listed with includeArchived=true")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine archive agent")
    @PostMapping("/agents/{agentId}/archive")
    public ResponseEntity<JsonResult<Object>> archiveAgent(@PathVariable String agentId) {
        return handle("volcengine archive agent", () -> agentService.archiveAgent(agentId));
    }

    @Operation(summary = "Delete agent")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete agent")
    @DeleteMapping("/agents/{agentId}")
    public ResponseEntity<JsonResult<Object>> deleteAgent(@PathVariable String agentId) {
        return handle("volcengine delete agent", () -> agentService.deleteAgent(agentId));
    }

    @Operation(summary = "List agents")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list agents")
    @GetMapping("/agents")
    public ResponseEntity<JsonResult<Object>> listAgents(
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String page,
            @RequestParam(name = "created_at_gte", required = false) String createdAtGte,
            @RequestParam(name = "created_at_lte", required = false) String createdAtLte,
            @RequestParam(name = "include_archived", required = false) Boolean includeArchived) {
        return handle("volcengine list agents",
                () -> agentService.listAgents(limit, page, createdAtGte, createdAtLte, includeArchived));
    }

    @Operation(summary = "List agent versions")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list agent versions")
    @GetMapping("/agents/{agentId}/versions")
    public ResponseEntity<JsonResult<Object>> listAgentVersions(@PathVariable String agentId,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String page) {
        return handle("volcengine list agent versions", () -> agentService.listAgentVersions(agentId, limit, page));
    }

    // =====================================================================================
    // Session
    // =====================================================================================

    @Operation(summary = "Create session")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create session")
    @PostMapping("/sessions")
    public ResponseEntity<JsonResult<Object>> createSession(@RequestBody CreateSessionRequest request) {
        return handle("volcengine create session", () -> agentService.createSession(request));
    }

    @Operation(summary = "Get session")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get session")
    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<JsonResult<Object>> getSession(@PathVariable String sessionId) {
        return handle("volcengine get session", () -> agentService.getSession(sessionId));
    }

    @Operation(summary = "Update session", description = "title / tags")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine update session")
    @PostMapping("/sessions/{sessionId}")
    public ResponseEntity<JsonResult<Object>> updateSession(@PathVariable String sessionId,
            @RequestBody UpdateSessionRequest request) {
        return handle("volcengine update session", () -> agentService.updateSession(sessionId, request));
    }

    @Operation(summary = "Archive session")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine archive session")
    @PostMapping("/sessions/{sessionId}/archive")
    public ResponseEntity<JsonResult<Object>> archiveSession(@PathVariable String sessionId) {
        return handle("volcengine archive session", () -> agentService.archiveSession(sessionId));
    }

    @Operation(summary = "Delete session")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete session")
    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<JsonResult<Object>> deleteSession(@PathVariable String sessionId) {
        return handle("volcengine delete session", () -> agentService.deleteSession(sessionId));
    }

    @Operation(summary = "Upgrade session", description = "Switch agent version / environment")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine upgrade session")
    @PostMapping("/sessions/{sessionId}/upgrades")
    public ResponseEntity<JsonResult<Object>> upgradeSession(@PathVariable String sessionId,
            @RequestBody CreateSessionUpgradeRequest request) {
        return handle("volcengine upgrade session", () -> agentService.upgradeSession(sessionId, request));
    }

    @Operation(summary = "List sessions")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list sessions")
    @GetMapping("/sessions")
    public ResponseEntity<JsonResult<Object>> listSessions(
            @RequestParam(name = "agent_id", required = false) String agentId,
            @RequestParam(name = "agent_version", required = false) Integer agentVersion,
            @RequestParam(name = "created_at_gt", required = false) String createdAtGt,
            @RequestParam(name = "created_at_gte", required = false) String createdAtGte,
            @RequestParam(name = "created_at_lt", required = false) String createdAtLt,
            @RequestParam(name = "created_at_lte", required = false) String createdAtLte,
            @RequestParam(required = false) Integer limit,
            @RequestParam(name = "memory_store_id", required = false) String memoryStoreId,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) List<String> status,
            @RequestParam(name = "include_archived", required = false) Boolean includeArchived) {
        return handle("volcengine list sessions", () -> agentService.listSessions(agentId, agentVersion, createdAtGt,
                createdAtGte, createdAtLt, createdAtLte, limit, memoryStoreId, order, page, status, includeArchived));
    }

    /** 向 Session 发送用户事件。 */
    @Operation(summary = "Send session events",
            description = "Send user events (user.message / user.tool_result / user.interrupt ...) to a session")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEND,
            description = "volcengine send session events")
    @PostMapping("/sessions/{sessionId}/events")
    public ResponseEntity<JsonResult<Object>> sendEvents(@PathVariable String sessionId,
            @RequestBody SendSessionEventsRequest request) {
        return handle("volcengine send session events", () -> agentService.sendEvents(sessionId, request));
    }

    /** 查询 Session 历史事件（分页）。 */
    @Operation(summary = "List session events")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list session events")
    @GetMapping("/sessions/{sessionId}/events")
    public ResponseEntity<JsonResult<Object>> listEvents(
            @PathVariable String sessionId,
            @RequestParam(name = "created_at[gt]", required = false) String createdAtGt,
            @RequestParam(name = "created_at[gte]", required = false) String createdAtGte,
            @RequestParam(name = "created_at[lt]", required = false) String createdAtLt,
            @RequestParam(name = "created_at[lte]", required = false) String createdAtLte,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) List<String> types) {
        return handle("volcengine list session events", () -> agentService.listEvents(sessionId, createdAtGt,
                createdAtGte, createdAtLt, createdAtLte, limit, order, page, types));
    }

    /**
     * 订阅 Session 事件流（SSE 透传）。
     *
     * <p>每个方舟 SSE 事件原样转发：{@code event: <type>}，{@code data: <原始 JSON>}；
     * 流结束发 {@code event: done}；出错发 {@code event: error}。</p>
     */
    @Operation(summary = "Stream session events (SSE)",
            description = "Pass-through SSE of session events; reconnect with created_at[gte] = last event time")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine stream session events")
    @GetMapping(value = "/sessions/{sessionId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(@PathVariable String sessionId) {
        return subscribe(sessionId, null);
    }

    /** 订阅线程事件流（SSE 透传）。 */
    @Operation(summary = "Stream thread events (SSE)", description = "Pass-through SSE of a session thread's events")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine stream thread events")
    @GetMapping(value = "/sessions/{sessionId}/threads/{threadId}/stream",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamThreadEvents(@PathVariable String sessionId, @PathVariable String threadId) {
        return subscribe(sessionId, threadId);
    }

    /** 线程列表。 */
    @Operation(summary = "List session threads")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list session threads")
    @GetMapping("/sessions/{sessionId}/threads")
    public ResponseEntity<JsonResult<Object>> listThreads(@PathVariable String sessionId,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String page) {
        return handle("volcengine list session threads", () -> agentService.listThreads(sessionId, limit, page));
    }

    /** 查询线程。 */
    @Operation(summary = "Get session thread")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get session thread")
    @GetMapping("/sessions/{sessionId}/threads/{threadId}")
    public ResponseEntity<JsonResult<Object>> getThread(@PathVariable String sessionId, @PathVariable String threadId) {
        return handle("volcengine get session thread", () -> agentService.getThread(sessionId, threadId));
    }

    /** 查询线程历史事件（分页）。 */
    @Operation(summary = "List thread events")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list thread events")
    @GetMapping("/sessions/{sessionId}/threads/{threadId}/events")
    public ResponseEntity<JsonResult<Object>> listThreadEvents(
            @PathVariable String sessionId, @PathVariable String threadId,
            @RequestParam(name = "created_at[gt]", required = false) String createdAtGt,
            @RequestParam(name = "created_at[gte]", required = false) String createdAtGte,
            @RequestParam(name = "created_at[lt]", required = false) String createdAtLt,
            @RequestParam(name = "created_at[lte]", required = false) String createdAtLte,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) List<String> types) {
        return handle("volcengine list thread events", () -> agentService.listThreadEvents(sessionId, threadId,
                createdAtGt, createdAtGte, createdAtLt, createdAtLte, limit, order, page, types));
    }

    /** 为 Session 挂载资源（文件 / 记忆库）。 */
    @Operation(summary = "Create session resource", description = "Mount a file or memory store onto a session")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create session resource")
    @PostMapping("/sessions/{sessionId}/resources")
    public ResponseEntity<JsonResult<Object>> createResource(@PathVariable String sessionId,
            @RequestBody CreateSessionResourceRequest request) {
        return handle("volcengine create session resource", () -> agentService.createResource(sessionId, request));
    }

    /** 列出 Session 资源。 */
    @Operation(summary = "List session resources", description = "Mounted inputs and agent-produced artifacts")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list session resources")
    @GetMapping("/sessions/{sessionId}/resources")
    public ResponseEntity<JsonResult<Object>> listResources(@PathVariable String sessionId) {
        return handle("volcengine list session resources", () -> agentService.listResources(sessionId));
    }

    // =====================================================================================
    // Vault + Credential
    // =====================================================================================

    @Operation(summary = "Create vault")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create vault")
    @PostMapping("/vaults")
    public ResponseEntity<JsonResult<Object>> createVault(@RequestBody CreateVaultRequest request) {
        return handle("volcengine create vault", () -> agentService.createVault(request));
    }

    @Operation(summary = "Get vault")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get vault")
    @GetMapping("/vaults/{vaultId}")
    public ResponseEntity<JsonResult<Object>> getVault(@PathVariable String vaultId) {
        return handle("volcengine get vault", () -> agentService.getVault(vaultId));
    }

    @Operation(summary = "Update vault")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine update vault")
    @PostMapping("/vaults/{vaultId}")
    public ResponseEntity<JsonResult<Object>> updateVault(@PathVariable String vaultId,
            @RequestBody UpdateVaultRequest request) {
        return handle("volcengine update vault", () -> agentService.updateVault(vaultId, request));
    }

    @Operation(summary = "List vaults")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list vaults")
    @GetMapping("/vaults")
    public ResponseEntity<JsonResult<Object>> listVaults(@RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String page) {
        return handle("volcengine list vaults", () -> agentService.listVaults(limit, page));
    }

    @Operation(summary = "Delete vault", description = "Cascades to its credentials")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete vault")
    @DeleteMapping("/vaults/{vaultId}")
    public ResponseEntity<JsonResult<Object>> deleteVault(@PathVariable String vaultId) {
        return handle("volcengine delete vault", () -> agentService.deleteVault(vaultId));
    }

    @Operation(summary = "Create credential")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create credential")
    @PostMapping("/vaults/{vaultId}/credentials")
    public ResponseEntity<JsonResult<Object>> createCredential(@PathVariable String vaultId,
            @RequestBody CreateCredentialRequest request) {
        return handle("volcengine create credential", () -> agentService.createCredential(vaultId, request));
    }

    @Operation(summary = "Get credential")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get credential")
    @GetMapping("/vaults/{vaultId}/credentials/{credentialId}")
    public ResponseEntity<JsonResult<Object>> getCredential(@PathVariable String vaultId,
            @PathVariable String credentialId) {
        return handle("volcengine get credential", () -> agentService.getCredential(vaultId, credentialId));
    }

    @Operation(summary = "List credentials")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list credentials")
    @GetMapping("/vaults/{vaultId}/credentials")
    public ResponseEntity<JsonResult<Object>> listCredentials(@PathVariable String vaultId,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String page) {
        return handle("volcengine list credentials", () -> agentService.listCredentials(vaultId, limit, page));
    }

    @Operation(summary = "Update credential", description = "Rotate a credential")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine update credential")
    @PostMapping("/vaults/{vaultId}/credentials/{credentialId}")
    public ResponseEntity<JsonResult<Object>> updateCredential(@PathVariable String vaultId,
            @PathVariable String credentialId, @RequestBody UpdateCredentialRequest request) {
        return handle("volcengine update credential",
                () -> agentService.updateCredential(vaultId, credentialId, request));
    }

    @Operation(summary = "Delete credential")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete credential")
    @DeleteMapping("/vaults/{vaultId}/credentials/{credentialId}")
    public ResponseEntity<JsonResult<Object>> deleteCredential(@PathVariable String vaultId,
            @PathVariable String credentialId) {
        return handle("volcengine delete credential", () -> agentService.deleteCredential(vaultId, credentialId));
    }

    @Operation(summary = "Validate MCP OAuth credential")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CHECK_SERVICE_REACHABLE,
            description = "volcengine validate credential")
    @PostMapping("/vaults/{vaultId}/credentials/{credentialId}/mcp_oauth_validate")
    public ResponseEntity<JsonResult<Object>> validateCredential(@PathVariable String vaultId,
            @PathVariable String credentialId) {
        return handle("volcengine validate credential", () -> agentService.validateCredential(vaultId, credentialId));
    }

    // =====================================================================================
    // Memory Store + Memory
    // =====================================================================================

    @Operation(summary = "Create memory store")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create memory store")
    @PostMapping("/memory-stores")
    public ResponseEntity<JsonResult<Object>> createMemoryStore(@RequestBody CreateMemoryStoreRequest request) {
        return handle("volcengine create memory store", () -> agentService.createMemoryStore(request));
    }

    @Operation(summary = "Get memory store")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get memory store")
    @GetMapping("/memory-stores/{memoryStoreId}")
    public ResponseEntity<JsonResult<Object>> getMemoryStore(@PathVariable String memoryStoreId) {
        return handle("volcengine get memory store", () -> agentService.getMemoryStore(memoryStoreId));
    }

    @Operation(summary = "Update memory store")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine update memory store")
    @PostMapping("/memory-stores/{memoryStoreId}")
    public ResponseEntity<JsonResult<Object>> updateMemoryStore(@PathVariable String memoryStoreId,
            @RequestBody UpdateMemoryStoreRequest request) {
        return handle("volcengine update memory store",
                () -> agentService.updateMemoryStore(memoryStoreId, request));
    }

    @Operation(summary = "List memory stores")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list memory stores")
    @GetMapping("/memory-stores")
    public ResponseEntity<JsonResult<Object>> listMemoryStores(@RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String page,
            @RequestParam(name = "created_by", required = false) List<String> createdBy,
            @RequestParam(required = false) String name) {
        return handle("volcengine list memory stores", () -> agentService.listMemoryStores(limit, page, createdBy, name));
    }

    @Operation(summary = "Delete memory store")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete memory store")
    @DeleteMapping("/memory-stores/{memoryStoreId}")
    public ResponseEntity<JsonResult<Object>> deleteMemoryStore(@PathVariable String memoryStoreId) {
        return handle("volcengine delete memory store", () -> agentService.deleteMemoryStore(memoryStoreId));
    }

    @Operation(summary = "Create memory", description = "Write a memory entry into a memory store")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create memory")
    @PostMapping("/memory-stores/{memoryStoreId}/memories")
    public ResponseEntity<JsonResult<Object>> createMemory(@PathVariable String memoryStoreId,
            @RequestBody CreateMemoryRequest request) {
        return handle("volcengine create memory", () -> agentService.createMemory(memoryStoreId, request));
    }

    @Operation(summary = "Get memory")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get memory")
    @GetMapping("/memory-stores/{memoryStoreId}/memories/{memoryId}")
    public ResponseEntity<JsonResult<Object>> getMemory(@PathVariable String memoryStoreId,
            @PathVariable String memoryId) {
        return handle("volcengine get memory", () -> agentService.getMemory(memoryStoreId, memoryId));
    }

    @Operation(summary = "List memories", description = "List memories under a path prefix")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list memories")
    @GetMapping("/memory-stores/{memoryStoreId}/memories")
    public ResponseEntity<JsonResult<Object>> listMemories(
            @PathVariable String memoryStoreId,
            @RequestParam(name = "path_prefix", required = false) String pathPrefix,
            @RequestParam(required = false) Integer depth,
            @RequestParam(name = "order_by", required = false) String orderBy,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String page) {
        return handle("volcengine list memories",
                () -> agentService.listMemories(memoryStoreId, pathPrefix, depth, orderBy, limit, page));
    }

    @Operation(summary = "Update memory")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine update memory")
    @PostMapping("/memory-stores/{memoryStoreId}/memories/{memoryId}")
    public ResponseEntity<JsonResult<Object>> updateMemory(@PathVariable String memoryStoreId,
            @PathVariable String memoryId, @RequestBody UpdateMemoryRequest request) {
        return handle("volcengine update memory", () -> agentService.updateMemory(memoryStoreId, memoryId, request));
    }

    @Operation(summary = "Delete memory")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete memory")
    @DeleteMapping("/memory-stores/{memoryStoreId}/memories/{memoryId}")
    public ResponseEntity<JsonResult<Object>> deleteMemory(@PathVariable String memoryStoreId,
            @PathVariable String memoryId) {
        return handle("volcengine delete memory", () -> agentService.deleteMemory(memoryStoreId, memoryId));
    }

    // =====================================================================================
    // Skill
    // =====================================================================================

    /** 上传 Skill（zip 包）。 */
    @Operation(summary = "Upload skill", description = "Upload a skill as a zip package (multipart files=...)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create skill")
    @PostMapping(value = "/skills", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<Object>> createSkill(
            @RequestParam("files") MultipartFile files,
            @RequestParam(name = "display_title", required = false) String displayTitle) throws java.io.IOException {
        final byte[] content = files.getBytes();
        return handle("volcengine create skill",
                () -> agentService.createSkill(content, files.getOriginalFilename(), displayTitle));
    }

    /** 上传 Skill 新版本（zip 包）。 */
    @Operation(summary = "Upload skill version", description = "Upload a new version of a skill (multipart files=...)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create skill version")
    @PostMapping(value = "/skills/{skillId}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<Object>> createSkillVersion(
            @PathVariable String skillId,
            @RequestParam("files") MultipartFile files,
            @RequestParam(name = "display_title", required = false) String displayTitle) throws java.io.IOException {
        final byte[] content = files.getBytes();
        return handle("volcengine create skill version",
                () -> agentService.createSkillVersion(skillId, content, files.getOriginalFilename(), displayTitle));
    }

    @Operation(summary = "Get skill")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get skill")
    @GetMapping("/skills/{skillId}")
    public ResponseEntity<JsonResult<Object>> getSkill(@PathVariable String skillId) {
        return handle("volcengine get skill", () -> agentService.getSkill(skillId));
    }

    /** 读取 SKILL.md 内容（text/plain）。 */
    @Operation(summary = "Open skill content", description = "Read SKILL.md of a skill version")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine open skill content")
    @GetMapping(value = "/skills/{skillId}/versions/{version}/content", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> openSkillContent(@PathVariable String skillId, @PathVariable String version) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug()) || !agentService.isAvailable()) {
            return ResponseEntity.ok("Volcengine agents service is not available");
        }
        try {
            return ResponseEntity.ok(agentService.openSkillContent(skillId, version));
        } catch (Exception e) {
            log.error("Error opening skill content {}", skillId, e);
            return ResponseEntity.internalServerError().body(e.getMessage());
        }
    }

    // =====================================================================================
    // Environment
    // =====================================================================================

    @Operation(summary = "Create environment", description = "Cloud sandbox or self-hosted worker environment")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine create environment")
    @PostMapping("/environments")
    public ResponseEntity<JsonResult<Object>> createEnvironment(@RequestBody CreateEnvironmentRequest request) {
        return handle("volcengine create environment", () -> agentService.createEnvironment(request));
    }

    @Operation(summary = "Get environment")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get environment")
    @GetMapping("/environments/{environmentId}")
    public ResponseEntity<JsonResult<Object>> getEnvironment(@PathVariable String environmentId) {
        return handle("volcengine get environment", () -> agentService.getEnvironment(environmentId));
    }

    @Operation(summary = "Update environment")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine update environment")
    @PostMapping("/environments/{environmentId}")
    public ResponseEntity<JsonResult<Object>> updateEnvironment(@PathVariable String environmentId,
            @RequestBody UpdateEnvironmentRequest request) {
        return handle("volcengine update environment",
                () -> agentService.updateEnvironment(environmentId, request));
    }

    @Operation(summary = "List environments")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list environments")
    @GetMapping("/environments")
    public ResponseEntity<JsonResult<Object>> listEnvironments(@RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String page,
            @RequestParam(name = "include_archived", required = false) Boolean includeArchived) {
        return handle("volcengine list environments",
                () -> agentService.listEnvironments(limit, page, includeArchived));
    }

    @Operation(summary = "Archive environment")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine archive environment")
    @PostMapping("/environments/{environmentId}/archive")
    public ResponseEntity<JsonResult<Object>> archiveEnvironment(@PathVariable String environmentId) {
        return handle("volcengine archive environment", () -> agentService.archiveEnvironment(environmentId));
    }

    @Operation(summary = "Delete environment")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete environment")
    @DeleteMapping("/environments/{environmentId}")
    public ResponseEntity<JsonResult<Object>> deleteEnvironment(@PathVariable String environmentId) {
        return handle("volcengine delete environment", () -> agentService.deleteEnvironment(environmentId));
    }

    /** 自托管 Worker：拉取工作项。 */
    @Operation(summary = "Poll environment work", description = "Self-hosted worker: pull pending work items")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine poll environment work")
    @GetMapping("/environments/{environmentId}/work/poll")
    public ResponseEntity<JsonResult<Object>> pollWork(@PathVariable String environmentId,
            @RequestParam(name = "block_ms", required = false) Integer blockMs,
            @RequestParam(name = "reclaim_older_than_ms", required = false) Integer reclaimOlderThanMs) {
        return handle("volcengine poll environment work",
                () -> agentService.pollWork(environmentId, blockMs, reclaimOlderThanMs));
    }

    /** 自托管 Worker：确认工作项。 */
    @Operation(summary = "Ack environment work")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine ack environment work")
    @PostMapping("/environments/{environmentId}/work/{workId}/ack")
    public ResponseEntity<JsonResult<Object>> ackWork(@PathVariable String environmentId, @PathVariable String workId) {
        return handle("volcengine ack environment work", () -> agentService.ackWork(environmentId, workId));
    }

    /** 自托管 Worker：心跳。 */
    @Operation(summary = "Heartbeat environment work")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine heartbeat environment work")
    @PostMapping("/environments/{environmentId}/work/{workId}/heartbeat")
    public ResponseEntity<JsonResult<Object>> heartbeatWork(@PathVariable String environmentId,
            @PathVariable String workId,
            @RequestParam(name = "expected_last_heartbeat", required = false) String expectedLastHeartbeat,
            @RequestParam(name = "desired_ttl_seconds", required = false) Integer desiredTtlSeconds) {
        return handle("volcengine heartbeat environment work",
                () -> agentService.heartbeatWork(environmentId, workId, expectedLastHeartbeat, desiredTtlSeconds));
    }

    /** 自托管 Worker：停止工作项。 */
    @Operation(summary = "Stop environment work")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE,
            description = "volcengine stop environment work")
    @PostMapping("/environments/{environmentId}/work/{workId}/stop")
    public ResponseEntity<JsonResult<Object>> stopWork(@PathVariable String environmentId, @PathVariable String workId,
            @RequestBody(required = false) StopWorkBody body) {
        return handle("volcengine stop environment work", () -> agentService.stopWork(environmentId, workId, body));
    }

    // =====================================================================================
    // 内部辅助
    // =====================================================================================

    /** 订阅 Session / 线程事件流并转为 SSE 透传。 */
    private SseEmitter subscribe(String sessionId, String threadId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            sendAndComplete(emitter, "error", "Volcengine agents service is not available");
            return emitter;
        }
        if (!agentService.isAvailable()) {
            sendAndComplete(emitter, "error", "Volcengine api key is not configured");
            return emitter;
        }
        executorService.execute(() -> {
            try {
                java.util.function.Consumer<Map<String, Object>> onEvent = event -> send(emitter, "event", toJson(event));
                java.util.function.Consumer<Throwable> onError = error -> {
                    send(emitter, "error", error.getMessage());
                    emitter.complete();
                };
                if (threadId == null) {
                    agentService.streamEvents(sessionId, onEvent, onError);
                } else {
                    agentService.streamThreadEvents(sessionId, threadId, onEvent, onError);
                }
                // 流正常结束（onError 已自行 complete 的情况不会走到这里重复发送）
                send(emitter, "done", "{}");
                emitter.complete();
            } catch (IllegalArgumentException e) {
                log.warn("Invalid volcengine session stream request: {}", e.getMessage());
                sendAndComplete(emitter, "error", e.getMessage());
            } catch (Exception e) {
                log.error("Error in volcengine session stream", e);
                sendAndComplete(emitter, "error", e.getMessage());
            }
        });
        emitter.onTimeout(() -> {
            log.warn("Volcengine session SSE connection timed out");
            emitter.complete();
        });
        return emitter;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            log.warn("Failed to serialize SSE payload", e);
            return "{\"error\":\"serialization failed\"}";
        }
    }

    private void send(SseEmitter emitter, String eventName, String data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (Exception e) {
            log.debug("Unable to send SSE event {}", eventName, e);
        }
    }

    private void sendAndComplete(SseEmitter emitter, String eventName, String data) {
        send(emitter, eventName, data);
        emitter.complete();
    }

    private <T> ResponseEntity<JsonResult<T>> handle(String action, Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine agents service is not available", 500, null));
        }
        if (!agentService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Volcengine api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(supplier.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid {} request: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (IllegalStateException e) {
            log.warn("{} failed: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        } catch (ArkHttpException e) {
            log.error("Error calling {}: statusCode={}, requestId={}", action, e.statusCode, e.requestId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        } catch (Exception e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
