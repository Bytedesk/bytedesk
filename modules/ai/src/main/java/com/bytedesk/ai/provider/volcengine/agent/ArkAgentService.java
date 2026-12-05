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
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.volcengine.AbstractArkApiService;
import com.bytedesk.ai.provider.volcengine.ArkServiceFactory;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.volcengine.ark.runtime.models.agent.Agent;
import com.volcengine.ark.runtime.models.agent.CreateAgentRequest;
import com.volcengine.ark.runtime.models.agent.DeleteAgentResponse;
import com.volcengine.ark.runtime.models.agent.ListAgentsResponse;
import com.volcengine.ark.runtime.models.agent.UpdateAgentRequest;
import com.volcengine.ark.runtime.models.environment.CreateEnvironmentRequest;
import com.volcengine.ark.runtime.models.environment.DeleteEnvironmentResponse;
import com.volcengine.ark.runtime.models.environment.Environment;
import com.volcengine.ark.runtime.models.environment.EnvironmentWorkPoll200Response;
import com.volcengine.ark.runtime.models.environment.HeartbeatWorkResponse;
import com.volcengine.ark.runtime.models.environment.ListEnvironmentsResponse;
import com.volcengine.ark.runtime.models.environment.StopWorkBody;
import com.volcengine.ark.runtime.models.environment.UpdateEnvironmentRequest;
import com.volcengine.ark.runtime.models.environment.WorkItem;
import com.volcengine.ark.runtime.models.memory.CreateMemoryRequest;
import com.volcengine.ark.runtime.models.memory.CreateMemoryStoreRequest;
import com.volcengine.ark.runtime.models.memory.DeleteMemoryResponse;
import com.volcengine.ark.runtime.models.memory.DeleteMemoryStoreResponse;
import com.volcengine.ark.runtime.models.memory.ListMemoriesResponse;
import com.volcengine.ark.runtime.models.memory.ListMemoryStoresResponse;
import com.volcengine.ark.runtime.models.memory.Memory;
import com.volcengine.ark.runtime.models.memory.MemoryStore;
import com.volcengine.ark.runtime.models.memory.UpdateMemoryRequest;
import com.volcengine.ark.runtime.models.memory.UpdateMemoryStoreRequest;
import com.volcengine.ark.runtime.models.session.CreateSessionRequest;
import com.volcengine.ark.runtime.models.session.CreateSessionResourceRequest;
import com.volcengine.ark.runtime.models.session.CreateSessionUpgradeRequest;
import com.volcengine.ark.runtime.models.session.DeleteSessionResponse;
import com.volcengine.ark.runtime.models.session.ListSessionEventsResponse;
import com.volcengine.ark.runtime.models.session.ListSessionResourcesResponse;
import com.volcengine.ark.runtime.models.session.ListSessionThreadsResponse;
import com.volcengine.ark.runtime.models.session.ListSessionsResponse;
import com.volcengine.ark.runtime.models.session.SendSessionEventsRequest;
import com.volcengine.ark.runtime.models.session.SendSessionEventsResponse;
import com.volcengine.ark.runtime.models.session.Session;
import com.volcengine.ark.runtime.models.session.SessionResource;
import com.volcengine.ark.runtime.models.session.SessionThread;
import com.volcengine.ark.runtime.models.session.UpdateSessionRequest;
import com.volcengine.ark.runtime.models.skill.Skill;
import com.volcengine.ark.runtime.models.skill.SkillVersion;
import com.volcengine.ark.runtime.models.vault.Credential;
import com.volcengine.ark.runtime.models.vault.CredentialValidation;
import com.volcengine.ark.runtime.models.vault.CreateCredentialRequest;
import com.volcengine.ark.runtime.models.vault.CreateVaultRequest;
import com.volcengine.ark.runtime.models.vault.DeleteCredentialResponse;
import com.volcengine.ark.runtime.models.vault.DeleteVaultResponse;
import com.volcengine.ark.runtime.models.vault.ListCredentialsResponse;
import com.volcengine.ark.runtime.models.vault.ListVaultsResponse;
import com.volcengine.ark.runtime.models.vault.UpdateCredentialRequest;
import com.volcengine.ark.runtime.models.vault.UpdateVaultRequest;
import com.volcengine.ark.runtime.models.vault.Vault;

import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;

/**
 * 火山引擎方舟 Managed Agents 服务：Agent / Session / Vault / Memory / Skill / Environment
 *
 * <p>Managed Agents 是方舟托管的预构建智能体框架，用于长时间运行、多轮工具调用、有状态的异步任务。
 * 用户定义 Agent 行为、向 Session 发送事件并订阅结果流。本服务直接透传官方 SDK（ark-runtime）模型。</p>
 *
 * <ul>
 * <li>概述：https://console.volcengine.com/ark/region:cn-beijing/docs/overview</li>
 * <li>Agent：https://console.volcengine.com/ark/region:cn-beijing/docs/define-agent</li>
 * <li>Session 事件流：https://console.volcengine.com/ark/region:cn-beijing/docs/session-event-stream</li>
 * <li>Vaults 认证：https://console.volcengine.com/ark/region:cn-beijing/docs/use-vaults-authentication</li>
 * <li>持久化记忆：https://console.volcengine.com/ark/region:cn-beijing/docs/persistent-memory</li>
 * <li>配置云环境：https://console.volcengine.com/ark/region:cn-beijing/docs/configure-cloud-environment</li>
 * </ul>
 */
@Slf4j
@Service
public class ArkAgentService extends AbstractArkApiService {

    private final ObjectMapper objectMapper;

    public ArkAgentService(
            @Value("${spring.ai.volcengine.base-url:}") String baseUrl,
            @Value("${spring.ai.volcengine.api-key:}") String apiKey) {
        super(baseUrl, apiKey);
        this.objectMapper = ArkServiceFactory.defaultObjectMapper();
    }

    // =====================================================================================
    // Agent
    // =====================================================================================

    /** 创建 Agent。 */
    public Agent createAgent(CreateAgentRequest request) {
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.createAgent(request, headers(null)));
    }

    /** 查询 Agent。 */
    public Agent getAgent(String agentId) {
        Assert.hasText(agentId, "agentId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getAgent(agentId, headers(null)));
    }

    /** 更新 Agent（需携带当前 version 以乐观并发）。 */
    public Agent updateAgent(String agentId, UpdateAgentRequest request) {
        Assert.hasText(agentId, "agentId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.updateAgent(agentId, request, headers(null)));
    }

    /** 归档 Agent（软删除）。 */
    public Agent archiveAgent(String agentId) {
        Assert.hasText(agentId, "agentId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.archiveAgent(agentId, headers(null)));
    }

    /** 删除 Agent。 */
    public DeleteAgentResponse deleteAgent(String agentId) {
        Assert.hasText(agentId, "agentId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.deleteAgent(agentId, headers(null)));
    }

    /**
     * Agent 列表。
     *
     * @param limit           单页数量
     * @param page            下一页游标
     * @param createdAtGte    创建时间 ≥（RFC3339）
     * @param createdAtLte    创建时间 ≤（RFC3339）
     * @param includeArchived 是否包含已归档
     */
    public ListAgentsResponse listAgents(Integer limit, String page, String createdAtGte, String createdAtLte,
            Boolean includeArchived) {
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listAgents(limit, page, createdAtGte, createdAtLte, includeArchived,
                headers(null)));
    }

    /** Agent 版本列表。 */
    public ListAgentsResponse listAgentVersions(String agentId, Integer limit, String page) {
        Assert.hasText(agentId, "agentId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listAgentVersions(agentId, limit, page, headers(null)));
    }

    // =====================================================================================
    // Session
    // =====================================================================================

    /** 创建 Session。 */
    public Session createSession(CreateSessionRequest request) {
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.createSession(request, headers(null)));
    }

    /** 查询 Session。 */
    public Session getSession(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getSession(sessionId, headers(null)));
    }

    /** 更新 Session（title / tags）。 */
    public Session updateSession(String sessionId, UpdateSessionRequest request) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.updateSession(sessionId, request, headers(null)));
    }

    /** 归档 Session。 */
    public Session archiveSession(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.archiveSession(sessionId, headers(null)));
    }

    /** 删除 Session。 */
    public DeleteSessionResponse deleteSession(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.deleteSession(sessionId, headers(null)));
    }

    /** 升级 Session（切换 agent 版本 / environment）。 */
    public Session upgradeSession(String sessionId, CreateSessionUpgradeRequest request) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.upgradeSession(sessionId, request, headers(null)));
    }

    /**
     * Session 列表。
     *
     * @param status ListSessionStatus 逗号分隔，如 {@code idle,running}
     */
    public ListSessionsResponse listSessions(String agentId, Integer agentVersion, String createdAtGt, String createdAtGte,
            String createdAtLt, String createdAtLte, Integer limit, String memoryStoreId, String order, String page,
            List<String> status, Boolean includeArchived) {
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listSessions(agentId, agentVersion, createdAtGt, createdAtGte,
                createdAtLt, createdAtLte, limit, memoryStoreId, order, page, status, includeArchived, headers(null)));
    }

    /** 向 Session 发送用户事件（user.message 等），返回服务端已接收的事件。 */
    public SendSessionEventsResponse sendEvents(String sessionId, SendSessionEventsRequest request) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notNull(request, "request must not be null");
        Assert.isTrue(request.getEvents() != null && !request.getEvents().isEmpty(), "events must not be empty");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.sendSessionEvents(sessionId, request, headers(null)));
    }

    /** 查询 Session 历史事件（分页）。 */
    public ListSessionEventsResponse listEvents(String sessionId, String createdAtGt, String createdAtGte,
            String createdAtLt, String createdAtLte, Integer limit, String order, String page, List<String> types) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listSessionEvents(sessionId, createdAtGt, createdAtGte, createdAtLt,
                createdAtLte, limit, order, page, types, headers(null)));
    }

    /**
     * 订阅 Session 事件流（SSE，阻塞直到流结束）。
     *
     * <p>每条 SSE 事件的 {@code data} 解析为 Map 回调；典型事件类型：{@code agent.message} /
     * {@code agent.tool_call} / {@code agent.tool_result} / {@code system.message} / {@code usage} 等。
     * 断线重连：以上次最后事件的 {@code created_at} 作为 {@code created_at[gte]} 重新订阅。</p>
     *
     * @param sessionId Session id
     * @param onEvent   事件回调（Map 形式，保留原始 snake_case 字段）
     * @param onError   错误回调（可为空）
     */
    public void streamEvents(String sessionId, Consumer<Map<String, Object>> onEvent, Consumer<Throwable> onError) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notNull(onEvent, "onEvent must not be null");
        requireAvailable();
        ArkServiceFactory.stream(arkApi.streamSessionEvents(sessionId, headers(null)))
                .blockingSubscribe(sse -> {
                    if (sse != null && StringUtils.hasText(sse.getData())) {
                        onEvent.accept(parseEvent(sse.getData()));
                    }
                }, error -> {
                    log.warn("Session {} event stream error", sessionId, error);
                    if (onError != null) {
                        onError.accept(error);
                    }
                });
    }

    /** 订阅线程事件流（SSE，阻塞直到流结束）。 */
    public void streamThreadEvents(String sessionId, String threadId, Consumer<Map<String, Object>> onEvent,
            Consumer<Throwable> onError) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.hasText(threadId, "threadId must not be blank");
        Assert.notNull(onEvent, "onEvent must not be null");
        requireAvailable();
        ArkServiceFactory.stream(arkApi.streamSessionThreadEvents(sessionId, threadId, headers(null)))
                .blockingSubscribe(sse -> {
                    if (sse != null && StringUtils.hasText(sse.getData())) {
                        onEvent.accept(parseEvent(sse.getData()));
                    }
                }, error -> {
                    log.warn("Session {} thread {} event stream error", sessionId, threadId, error);
                    if (onError != null) {
                        onError.accept(error);
                    }
                });
    }

    /** Session 线程列表。 */
    public ListSessionThreadsResponse listThreads(String sessionId, Integer limit, String page) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listSessionThreads(sessionId, limit, page, headers(null)));
    }

    /** 查询线程。 */
    public SessionThread getThread(String sessionId, String threadId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.hasText(threadId, "threadId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getSessionThread(sessionId, threadId, headers(null)));
    }

    /** 查询线程历史事件（分页）。 */
    public ListSessionEventsResponse listThreadEvents(String sessionId, String threadId, String createdAtGt,
            String createdAtGte, String createdAtLt, String createdAtLte, Integer limit, String order, String page,
            List<String> types) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.hasText(threadId, "threadId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listSessionThreadEvents(sessionId, threadId, createdAtGt, createdAtGte,
                createdAtLt, createdAtLte, limit, order, page, types, headers(null)));
    }

    // =====================================================================================
    // Session Resource（挂载文件 / 记忆）
    // =====================================================================================

    /** 为 Session 挂载资源（文件 / 记忆库）。 */
    public SessionResource createResource(String sessionId, CreateSessionResourceRequest request) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.createSessionResource(sessionId, request, headers(null)));
    }

    /** 列出 Session 资源（含 agent 产物文件）。 */
    public ListSessionResourcesResponse listResources(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listSessionResources(sessionId, headers(null)));
    }

    // =====================================================================================
    // Vault + Credential
    // =====================================================================================

    /** 创建 Vault。 */
    public Vault createVault(CreateVaultRequest request) {
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.createVault(request, headers(null)));
    }

    /** 查询 Vault。 */
    public Vault getVault(String vaultId) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getVault(vaultId, headers(null)));
    }

    /** 更新 Vault。 */
    public Vault updateVault(String vaultId, UpdateVaultRequest request) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.updateVault(vaultId, request, headers(null)));
    }

    /** Vault 列表。 */
    public ListVaultsResponse listVaults(Integer limit, String page) {
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listVaults(limit, page, headers(null)));
    }

    /** 删除 Vault（级联删除其下凭据）。 */
    public DeleteVaultResponse deleteVault(String vaultId) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.deleteVault(vaultId, headers(null)));
    }

    /** 向 Vault 添加凭据。 */
    public Credential createCredential(String vaultId, CreateCredentialRequest request) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.createCredential(vaultId, request, headers(null)));
    }

    /** 查询凭据。 */
    public Credential getCredential(String vaultId, String credentialId) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        Assert.hasText(credentialId, "credentialId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getCredential(vaultId, credentialId, headers(null)));
    }

    /** 凭据列表。 */
    public ListCredentialsResponse listCredentials(String vaultId, Integer limit, String page) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listCredentials(vaultId, limit, page, headers(null)));
    }

    /** 更新凭据（轮换）。 */
    public Credential updateCredential(String vaultId, String credentialId, UpdateCredentialRequest request) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        Assert.hasText(credentialId, "credentialId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.updateCredential(vaultId, credentialId, request, headers(null)));
    }

    /** 删除凭据。 */
    public DeleteCredentialResponse deleteCredential(String vaultId, String credentialId) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        Assert.hasText(credentialId, "credentialId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.deleteCredential(vaultId, credentialId, headers(null)));
    }

    /** 校验 MCP OAuth 凭据。 */
    public CredentialValidation validateCredential(String vaultId, String credentialId) {
        Assert.hasText(vaultId, "vaultId must not be blank");
        Assert.hasText(credentialId, "credentialId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.validateCredential(vaultId, credentialId, headers(null)));
    }

    // =====================================================================================
    // Memory Store + Memory
    // =====================================================================================

    /** 创建记忆库。 */
    public MemoryStore createMemoryStore(CreateMemoryStoreRequest request) {
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.createMemoryStore(request, headers(null)));
    }

    /** 查询记忆库。 */
    public MemoryStore getMemoryStore(String memoryStoreId) {
        Assert.hasText(memoryStoreId, "memoryStoreId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getMemoryStore(memoryStoreId, headers(null)));
    }

    /** 更新记忆库。 */
    public MemoryStore updateMemoryStore(String memoryStoreId, UpdateMemoryStoreRequest request) {
        Assert.hasText(memoryStoreId, "memoryStoreId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.updateMemoryStore(memoryStoreId, request, headers(null)));
    }

    /** 记忆库列表。 */
    public ListMemoryStoresResponse listMemoryStores(Integer limit, String page, List<String> createdBy, String name) {
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listMemoryStores(limit, page, createdBy, name, headers(null)));
    }

    /** 删除记忆库。 */
    public DeleteMemoryStoreResponse deleteMemoryStore(String memoryStoreId) {
        Assert.hasText(memoryStoreId, "memoryStoreId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.deleteMemoryStore(memoryStoreId, headers(null)));
    }

    /** 向记忆库写入一条记忆。 */
    public Memory createMemory(String memoryStoreId, CreateMemoryRequest request) {
        Assert.hasText(memoryStoreId, "memoryStoreId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.createMemory(memoryStoreId, request, headers(null)));
    }

    /** 查询记忆。 */
    public Memory getMemory(String memoryStoreId, String memoryId) {
        Assert.hasText(memoryStoreId, "memoryStoreId must not be blank");
        Assert.hasText(memoryId, "memoryId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getMemory(memoryStoreId, memoryId, headers(null)));
    }

    /** 记忆列表（按路径前缀）。 */
    public ListMemoriesResponse listMemories(String memoryStoreId, String pathPrefix, Integer depth, String orderBy,
            Integer limit, String page) {
        Assert.hasText(memoryStoreId, "memoryStoreId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(
                arkApi.listMemories(memoryStoreId, pathPrefix, depth, orderBy, limit, page, headers(null)));
    }

    /** 更新记忆。 */
    public Memory updateMemory(String memoryStoreId, String memoryId, UpdateMemoryRequest request) {
        Assert.hasText(memoryStoreId, "memoryStoreId must not be blank");
        Assert.hasText(memoryId, "memoryId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.updateMemory(memoryStoreId, memoryId, request, headers(null)));
    }

    /** 删除记忆。 */
    public DeleteMemoryResponse deleteMemory(String memoryStoreId, String memoryId) {
        Assert.hasText(memoryStoreId, "memoryStoreId must not be blank");
        Assert.hasText(memoryId, "memoryId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.deleteMemory(memoryStoreId, memoryId, headers(null)));
    }

    // =====================================================================================
    // Skill
    // =====================================================================================

    /**
     * 上传 Skill（zip 包，multipart）。
     *
     * @param content      zip 文件内容
     * @param filename     文件名
     * @param displayTitle 展示标题（可选）
     */
    public Skill createSkill(byte[] content, String filename, String displayTitle) {
        Assert.notNull(content, "content must not be null");
        Assert.isTrue(content.length > 0, "content must not be empty");
        requireAvailable();
        MultipartBody.Part part = MultipartBody.Part.createFormData("files", StringUtils.hasText(filename) ? filename : "skill.zip",
                RequestBody.create(content, MediaType.parse("application/zip")));
        RequestBody title = StringUtils.hasText(displayTitle) ? RequestBody.create(displayTitle, MediaType.parse("text/plain")) : null;
        return ArkServiceFactory.execute(arkApi.createSkill(part, title, headers(null)));
    }

    /** 上传 Skill 新版本（zip 包，multipart）。 */
    public SkillVersion createSkillVersion(String skillId, byte[] content, String filename, String displayTitle) {
        Assert.hasText(skillId, "skillId must not be blank");
        Assert.notNull(content, "content must not be null");
        Assert.isTrue(content.length > 0, "content must not be empty");
        requireAvailable();
        MultipartBody.Part part = MultipartBody.Part.createFormData("files", StringUtils.hasText(filename) ? filename : "skill.zip",
                RequestBody.create(content, MediaType.parse("application/zip")));
        RequestBody title = StringUtils.hasText(displayTitle) ? RequestBody.create(displayTitle, MediaType.parse("text/plain")) : null;
        return ArkServiceFactory.execute(arkApi.createSkillVersion(skillId, part, title, headers(null)));
    }

    /** 查询 Skill。 */
    public Skill getSkill(String skillId) {
        Assert.hasText(skillId, "skillId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getSkill(skillId, headers(null)));
    }

    /**
     * 读取 Skill 某版本的 SKILL.md 内容。
     *
     * @param skillId Skill id
     * @param version 版本号（如 1）
     */
    public String openSkillContent(String skillId, String version) {
        Assert.hasText(skillId, "skillId must not be blank");
        Assert.hasText(version, "version must not be blank");
        requireAvailable();
        // openSkillContent 返回同步 Call<ResponseBody>（非 Single），直接 execute
        try {
            retrofit2.Response<okhttp3.ResponseBody> response =
                    arkApi.openSkillContent(skillId, version, headers(null)).execute();
            if (!response.isSuccessful()) {
                throw new IllegalStateException("Failed to open skill content: HTTP " + response.code());
            }
            try (okhttp3.ResponseBody body = response.body()) {
                return body != null ? body.string() : null;
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read skill content", e);
        }
    }

    // =====================================================================================
    // Environment（云沙箱 / 自托管 Worker）
    // =====================================================================================

    /** 创建 Environment。 */
    public Environment createEnvironment(CreateEnvironmentRequest request) {
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.createEnvironment(request, headers(null)));
    }

    /** 查询 Environment。 */
    public Environment getEnvironment(String environmentId) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.getEnvironment(environmentId, headers(null)));
    }

    /** 更新 Environment。 */
    public Environment updateEnvironment(String environmentId, UpdateEnvironmentRequest request) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        Assert.notNull(request, "request must not be null");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.updateEnvironment(environmentId, request, headers(null)));
    }

    /** Environment 列表。 */
    public ListEnvironmentsResponse listEnvironments(Integer limit, String page, Boolean includeArchived) {
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.listEnvironments(limit, page, includeArchived, headers(null)));
    }

    /** 归档 Environment。 */
    public Environment archiveEnvironment(String environmentId) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.archiveEnvironment(environmentId, headers(null)));
    }

    /** 删除 Environment。 */
    public DeleteEnvironmentResponse deleteEnvironment(String environmentId) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.deleteEnvironment(environmentId, headers(null)));
    }

    /**
     * 自托管 Worker：拉取待执行工作项。
     *
     * @param blockMs            最长阻塞等待毫秒数（可为空）
     * @param reclaimOlderThanMs 回收超过该毫秒数未心跳的工作项（可为空）
     */
    public EnvironmentWorkPoll200Response pollWork(String environmentId, Integer blockMs, Integer reclaimOlderThanMs) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(
                arkApi.pollEnvironmentWork(environmentId, blockMs, reclaimOlderThanMs, headers(null)));
    }

    /** 自托管 Worker：确认接收到工作项。 */
    public WorkItem ackWork(String environmentId, String workId) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        Assert.hasText(workId, "workId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.ackEnvironmentWork(environmentId, workId, headers(null)));
    }

    /**
     * 自托管 Worker：心跳。
     *
     * @param expectedLastHeartbeat 期望的上一次心跳时间（乐观并发，可为空）
     * @param desiredTtlSeconds     期望的工作项 TTL 秒数（可为空）
     */
    public HeartbeatWorkResponse heartbeatWork(String environmentId, String workId, String expectedLastHeartbeat,
            Integer desiredTtlSeconds) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        Assert.hasText(workId, "workId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(
                arkApi.heartbeatEnvironmentWork(environmentId, workId, expectedLastHeartbeat, desiredTtlSeconds,
                        headers(null)));
    }

    /** 自托管 Worker：停止工作项。 */
    public WorkItem stopWork(String environmentId, String workId, StopWorkBody body) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        Assert.hasText(workId, "workId must not be blank");
        requireAvailable();
        return ArkServiceFactory.execute(arkApi.stopEnvironmentWork(environmentId, workId, body, headers(null)));
    }

    // =====================================================================================
    // 内部辅助
    // =====================================================================================

    private Map<String, Object> parseEvent(String data) {
        try {
            return objectMapper.readValue(data, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            Map<String, Object> fallback = new java.util.HashMap<>();
            fallback.put("type", "unknown");
            fallback.put("raw", data);
            return fallback;
        }
    }
}
