/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.hostedagent;

import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Kimi 托管智能体接口
 * https://platform.kimi.com/docs/hosted-agents/quickstart
 *
 * <p>
 * 按官方快速入门流程提供调试接口：创建 Agent → 创建 Environment → 创建 Session →
 * 订阅事件流 → 发送 user.message → 列出 / 下载产物。返回原始 JSON 便于对照官方文档调试。
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/moonshot/hosted-agent")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "spring.ai.moonshot.hosted-agent", name = "enabled", havingValue = "true", matchIfMissing = false)
@ConditionalOnBean(MoonshotHostedAgentRestService.class)
public class MoonshotHostedAgentController {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    private static final String UNAVAILABLE = "{\"error\":{\"type\":\"service_unavailable\",\"message\":\"Kimi hosted agent service is not available\"}}";

    private final MoonshotHostedAgentRestService hostedAgentService;

    private final BytedeskProperties bytedeskProperties;

    // ────────────────────────────── Agent ──────────────────────────────

    /**
     * 创建 Agent
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/agents
     *
     * <pre>
     * {"name":"调研助手","model":{"id":"kimi-k3.1-pro"},"system":"你是一个严谨的调研助手。"}
     * </pre>
     */
    @PostMapping("/agents")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "create kimi hosted agent")
    public ResponseEntity<String> createAgent(@RequestBody Map<String, Object> request) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> tools = request == null ? null : (List<Map<String, Object>>) request.get("tools");
            String agent = hostedAgentService.createAgent(
                    string(request, "name"),
                    modelName(request),
                    string(request, "system"),
                    tools,
                    request);
            return ok(agent);
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 列出 Agents
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/agents?excludeMultiagent=true
     */
    @GetMapping("/agents")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list kimi hosted agents")
    public ResponseEntity<String> listAgents(@RequestParam(value = "excludeMultiagent", required = false) Boolean excludeMultiagent) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.listAgents(excludeMultiagent));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 获取 Agent
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/agents/{agentId}
     */
    @GetMapping("/agents/{agentId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "get kimi hosted agent")
    public ResponseEntity<String> getAgent(@PathVariable String agentId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.getAgent(agentId));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 更新 Agent（生成新的不可变版本）
     * PATCH http://127.0.0.1:9003/moonshot/hosted-agent/agents/{agentId}
     *
     * <pre>
     * {"version":"1","system":"所有结论都必须附带来源引用。"}
     * </pre>
     */
    @PatchMapping("/agents/{agentId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "update kimi hosted agent")
    public ResponseEntity<String> updateAgent(@PathVariable String agentId, @RequestBody Map<String, Object> body) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.updateAgent(agentId, body));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 归档 Agent（不可逆）
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/agents/{agentId}/archive
     */
    @PostMapping("/agents/{agentId}/archive")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "archive kimi hosted agent")
    public ResponseEntity<String> archiveAgent(@PathVariable String agentId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.archiveAgent(agentId));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 列出 Agent 版本历史
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/agents/{agentId}/versions
     */
    @GetMapping("/agents/{agentId}/versions")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list kimi hosted agent versions")
    public ResponseEntity<String> listAgentVersions(
            @PathVariable String agentId,
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestParam(value = "pageToken", required = false) String pageToken) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.listAgentVersions(agentId, pageSize, pageToken));
        } catch (Exception e) {
            return error(e);
        }
    }

    // ────────────────────────────── Environment ──────────────────────────────

    /**
     * 创建 Environment
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/environments
     *
     * <pre>
     * {"name":"PPT 制作环境","config":{"type":"cloud"}}
     * </pre>
     */
    @PostMapping("/environments")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "create kimi hosted environment")
    public ResponseEntity<String> createEnvironment(@RequestBody(required = false) Map<String, Object> request) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> config = request == null ? null : (Map<String, Object>) request.get("config");
            String environment = hostedAgentService.createEnvironment(string(request, "name"), config, request);
            return ok(environment);
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 列出 Environments
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/environments
     */
    @GetMapping("/environments")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list kimi hosted environments")
    public ResponseEntity<String> listEnvironments(
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestParam(value = "pageToken", required = false) String pageToken,
            @RequestParam(value = "includeArchived", required = false) Boolean includeArchived) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.listEnvironments(pageSize, pageToken, includeArchived));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 获取 Environment（build_status：building / ready / failed）
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/environments/{environmentId}
     */
    @GetMapping("/environments/{environmentId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "get kimi hosted environment")
    public ResponseEntity<String> getEnvironment(@PathVariable String environmentId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.getEnvironment(environmentId));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 更新 Environment
     * PATCH http://127.0.0.1:9003/moonshot/hosted-agent/environments/{environmentId}
     */
    @PatchMapping("/environments/{environmentId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "update kimi hosted environment")
    public ResponseEntity<String> updateEnvironment(@PathVariable String environmentId, @RequestBody Map<String, Object> body) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.updateEnvironment(environmentId, body));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 归档 Environment（不可撤销）
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/environments/{environmentId}/archive
     */
    @PostMapping("/environments/{environmentId}/archive")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "archive kimi hosted environment")
    public ResponseEntity<String> archiveEnvironment(@PathVariable String environmentId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.archiveEnvironment(environmentId));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 删除 Environment（仅已归档）
     * DELETE http://127.0.0.1:9003/moonshot/hosted-agent/environments/{environmentId}
     */
    @DeleteMapping("/environments/{environmentId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "delete kimi hosted environment")
    public ResponseEntity<String> deleteEnvironment(@PathVariable String environmentId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.deleteEnvironment(environmentId));
        } catch (Exception e) {
            return error(e);
        }
    }

    // ────────────────────────────── Session ──────────────────────────────

    /**
     * 创建 Session（创建后处于 idle，不会自动执行）
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/sessions
     *
     * <pre>
     * {"agent_id":"agent_xxx","environment_id":"env_xxx","title":"生成金融市场分析 PPT"}
     * </pre>
     */
    @PostMapping("/sessions")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "create kimi hosted session")
    public ResponseEntity<String> createSession(@RequestBody Map<String, Object> request) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            String agentId = string(request, "agent_id");
            String environmentId = string(request, "environment_id");
            if (agentId == null || environmentId == null) {
                return badRequest("agent_id and environment_id are required");
            }
            return ok(hostedAgentService.createSession(agentId, environmentId, request));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 列出 Sessions
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/sessions?pageSize=20&order=updated_at_desc
     */
    @GetMapping("/sessions")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list kimi hosted sessions")
    public ResponseEntity<String> listSessions(
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestParam(value = "pageToken", required = false) String pageToken,
            @RequestParam(value = "order", required = false) String order,
            @RequestParam(value = "agentId", required = false) String agentId,
            @RequestParam(value = "includeArchived", required = false) Boolean includeArchived) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.listSessions(pageSize, pageToken, order, agentId, includeArchived));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 获取 Session
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}
     */
    @GetMapping("/sessions/{sessionId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "get kimi hosted session")
    public ResponseEntity<String> getSession(@PathVariable String sessionId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.getSession(sessionId));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 更新 Session（标题 / metadata / agent_overrides）
     * PATCH http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}
     */
    @PatchMapping("/sessions/{sessionId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "update kimi hosted session")
    public ResponseEntity<String> updateSession(@PathVariable String sessionId, @RequestBody Map<String, Object> body) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.updateSession(sessionId, body));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 归档 Session（置为 terminated，不可逆）
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/archive
     */
    @PostMapping("/sessions/{sessionId}/archive")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "archive kimi hosted session")
    public ResponseEntity<String> archiveSession(@PathVariable String sessionId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.archiveSession(sessionId));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 删除 Session（仅已归档）
     * DELETE http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}
     */
    @DeleteMapping("/sessions/{sessionId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "delete kimi hosted session")
    public ResponseEntity<String> deleteSession(@PathVariable String sessionId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.deleteSession(sessionId));
        } catch (Exception e) {
            return error(e);
        }
    }

    // ────────────────────────────── Events ──────────────────────────────

    /**
     * 发送一条 user.message 文本事件（触发执行）
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/messages
     *
     * <pre>
     * {"text":"生成一个用于晨会报告的 PPT。"}
     * </pre>
     */
    @PostMapping("/sessions/{sessionId}/messages")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "send kimi hosted message")
    public ResponseEntity<String> sendMessage(@PathVariable String sessionId, @RequestBody Map<String, Object> request) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            String text = string(request, "text");
            if (text == null || text.isBlank()) {
                return badRequest("text is required");
            }
            return ok(hostedAgentService.sendUserMessage(sessionId, text));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 发送原始事件
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/events
     *
     * <pre>
     * {"events":[{"type":"user.message","data":{"content":[{"type":"text","text":"hello"}]}}]}
     * </pre>
     */
    @PostMapping("/sessions/{sessionId}/events")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "send kimi hosted events")
    @SuppressWarnings("unchecked")
    public ResponseEntity<String> sendEvents(@PathVariable String sessionId, @RequestBody Map<String, Object> request) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            List<Map<String, Object>> events = (List<Map<String, Object>>) request.get("events");
            if (events == null || events.isEmpty()) {
                return badRequest("events is required");
            }
            return ok(hostedAgentService.sendEvents(sessionId, events));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 打断当前轮次
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/interrupt
     */
    @PostMapping("/sessions/{sessionId}/interrupt")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "interrupt kimi hosted session")
    public ResponseEntity<String> interrupt(@PathVariable String sessionId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.interrupt(sessionId));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 分页读取历史事件
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/events?pageSize=20&order=asc
     */
    @GetMapping("/sessions/{sessionId}/events")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list kimi hosted session events")
    public ResponseEntity<String> listEvents(
            @PathVariable String sessionId,
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestParam(value = "pageToken", required = false) String pageToken,
            @RequestParam(value = "order", required = false) String order) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.listEvents(sessionId, pageSize, pageToken, order));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 订阅实时事件流（SSE）。应先订阅再发消息，否则会错过实时进展。
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/events/stream
     *
     * @param cursor         可选，恢复游标；首次订阅传 "now"
     * @param includeDeltas 可选，true 时额外接收 agent.delta 增量事件
     * @param lastEventId   可选，通过 Last-Event-ID 请求头回传断线前游标（cursor 优先）
     */
    @GetMapping(value = "/sessions/{sessionId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(
            @PathVariable String sessionId,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "includeDeltas", required = false, defaultValue = "false") Boolean includeDeltas,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId) {
        if (!debugEnabled()) {
            return null;
        }
        return hostedAgentService.streamEventsToEmitter(sessionId, cursor, lastEventId, includeDeltas,
                hostedAgentService.sseTimeoutMillis());
    }

    // ────────────────────────────── Artifacts / Session Files ──────────────────────────────

    /**
     * 列出会话产物
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/artifacts?sessionId=sesn_xxx
     */
    @GetMapping("/artifacts")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list kimi hosted artifacts")
    public ResponseEntity<String> listArtifacts(
            @RequestParam("sessionId") String sessionId,
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestParam(value = "pageToken", required = false) String pageToken) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.listArtifacts(sessionId, pageSize, pageToken));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 下载产物内容
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/artifacts/{artifactId}/content
     */
    @GetMapping("/artifacts/{artifactId}/content")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "download kimi hosted artifact")
    public ResponseEntity<byte[]> downloadArtifact(@PathVariable String artifactId) {
        if (!debugEnabled()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(hostedAgentService.downloadArtifactContent(artifactId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error("Error downloading hosted artifact {}", artifactId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 列出会话文件系统（单层）
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/filesystem?prefix=output
     */
    @GetMapping("/sessions/{sessionId}/filesystem")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list kimi hosted session files")
    public ResponseEntity<String> listSessionFiles(
            @PathVariable String sessionId,
            @RequestParam(value = "prefix", required = false) String prefix) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.listSessionFilesystem(sessionId, prefix));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 下载会话文件
     * GET http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/filesystem/raw?path=output/report.pptx
     */
    @GetMapping("/sessions/{sessionId}/filesystem/raw")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "download kimi hosted session file")
    public ResponseEntity<byte[]> downloadSessionFile(
            @PathVariable String sessionId,
            @RequestParam("path") String path) {
        if (!debugEnabled()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            ResponseEntity<byte[]> upstream = hostedAgentService.downloadSessionFile(sessionId, path);
            return ResponseEntity.status(upstream.getStatusCode())
                    .contentType(upstream.getHeaders().getContentType() != null
                            ? upstream.getHeaders().getContentType() : MediaType.APPLICATION_OCTET_STREAM)
                    .body(upstream.getBody());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error("Error downloading hosted session file {}", path, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    // ────────────────────────────── Session Resources ──────────────────────────────

    /**
     * 向会话追加绑定一个已上传的文件
     * POST http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/resources
     *
     * <pre>
     * {"file_id":"file_xxx"}
     * </pre>
     */
    @PostMapping("/sessions/{sessionId}/resources")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "add kimi hosted session file")
    public ResponseEntity<String> addSessionFile(@PathVariable String sessionId, @RequestBody Map<String, Object> request) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            String fileId = string(request, "file_id");
            if (fileId == null) {
                return badRequest("file_id is required");
            }
            return ok(hostedAgentService.addSessionFileResource(sessionId, fileId));
        } catch (Exception e) {
            return error(e);
        }
    }

    /**
     * 解绑会话资源
     * DELETE http://127.0.0.1:9003/moonshot/hosted-agent/sessions/{sessionId}/resources/{resourceId}
     */
    @DeleteMapping("/sessions/{sessionId}/resources/{resourceId}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "remove kimi hosted session resource")
    public ResponseEntity<String> removeSessionResource(@PathVariable String sessionId, @PathVariable String resourceId) {
        if (!debugEnabled()) {
            return unavailable();
        }
        try {
            return ok(hostedAgentService.removeSessionResource(sessionId, resourceId));
        } catch (Exception e) {
            return error(e);
        }
    }

    // ────────────────────────────── 私有辅助 ──────────────────────────────

    private boolean debugEnabled() {
        return Boolean.TRUE.equals(bytedeskProperties.getDebug());
    }

    private static ResponseEntity<String> ok(String body) {
        return ResponseEntity.ok().contentType(JSON).body(body);
    }

    private static ResponseEntity<String> unavailable() {
        return ResponseEntity.ok().contentType(JSON).body(UNAVAILABLE);
    }

    private static ResponseEntity<String> badRequest(String message) {
        return ResponseEntity.ok().contentType(JSON)
                .body("{\"error\":{\"type\":\"invalid_request_error\",\"message\":\"" + message + "\"}}");
    }

    private static ResponseEntity<String> error(Exception e) {
        log.error("Kimi hosted agent request failed", e);
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().replace("\"", "\\\"");
        return ResponseEntity.ok().contentType(JSON)
                .body("{\"error\":{\"type\":\"upstream_error\",\"message\":\"" + message + "\"}}");
    }

    private static String string(Map<String, Object> request, String key) {
        if (request == null) {
            return null;
        }
        Object value = request.get(key);
        return value == null ? null : value.toString();
    }

    /** model 可为字符串（模型 ID）或对象 {"id": ...}；对象时取 id */
    private static String modelName(Map<String, Object> request) {
        if (request == null) {
            return null;
        }
        Object value = request.get("model");
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            Object id = map.get("id");
            return id == null ? null : id.toString();
        }
        return value.toString();
    }
}
