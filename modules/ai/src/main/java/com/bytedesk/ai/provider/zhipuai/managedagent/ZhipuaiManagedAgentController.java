/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 09:39:27
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.managedagent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.core.config.properties.BytedeskProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 Managed Agents 测试接口
 * https://docs.bigmodel.cn/cn/managed-agents/quickstart
 *
 * <p>
 * 按官方快速入门流程提供调试接口：创建 Agent → 创建 Environment → 创建 Session →
 * 订阅事件流 → 发送 user.message → 列出/下载产出文件。所有接口仅在
 * {@code bytedesk.debug=true} 时可用，返回原始 JSON 便于对照官方文档调试。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/managed-agent")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "spring.ai.zhipuai.managed-agent", name = "enabled", havingValue = "true", matchIfMissing = false)
@ConditionalOnBean(ZhipuaiManagedAgentRestService.class)
public class ZhipuaiManagedAgentController {

    private final ZhipuaiManagedAgentRestService managedAgentService;

    private final BytedeskProperties bytedeskProperties;

    // ────────────────────────────── Agent ──────────────────────────────

    /**
     * 创建 Agent
     * POST http://127.0.0.1:9003/zhipuai/managed-agent/agents
     *
     * <pre>
     * {"name":"Coding Assistant","model":"glm-5.3","system":"You are a helpful coding assistant.","tools":[{"type":"agent_toolset_20260601"}]}
     * </pre>
     */
    @PostMapping("/agents")
    public ResponseEntity<String> createAgent(@RequestBody(required = false) Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> tools = request == null ? null : (List<Map<String, Object>>) request.get("tools");
            String agent = managedAgentService.createAgent(
                    string(request, "name"),
                    string(request, "model"),
                    string(request, "system"),
                    tools);
            return ok(agent);
        } catch (Exception e) {
            log.error("Error creating managed agent", e);
            return errorJson(e);
        }
    }

    /**
     * 获取 Agent
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/agents/{agentId}
     */
    @GetMapping("/agents/{agentId}")
    public ResponseEntity<String> getAgent(@PathVariable String agentId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.getAgent(agentId));
        } catch (Exception e) {
            log.error("Error getting managed agent {}", agentId, e);
            return errorJson(e);
        }
    }

    /**
     * 列出 Agents
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/agents
     */
    @GetMapping("/agents")
    public ResponseEntity<String> listAgents() {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.listAgents());
        } catch (Exception e) {
            log.error("Error listing managed agents", e);
            return errorJson(e);
        }
    }

    // ────────────────────────────── Environment ──────────────────────────────

    /**
     * 创建 Environment
     * POST http://127.0.0.1:9003/zhipuai/managed-agent/environments
     *
     * <pre>
     * {"name":"quickstart-env","config":{"type":"cloud","networking":{"type":"unrestricted"}}}
     * </pre>
     */
    @PostMapping("/environments")
    public ResponseEntity<String> createEnvironment(@RequestBody(required = false) Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> config = request == null ? null : (Map<String, Object>) request.get("config");
            String environment = managedAgentService.createEnvironment(string(request, "name"), config);
            return ok(environment);
        } catch (Exception e) {
            log.error("Error creating managed agent environment", e);
            return errorJson(e);
        }
    }

    /**
     * 获取 Environment
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/environments/{environmentId}
     */
    @GetMapping("/environments/{environmentId}")
    public ResponseEntity<String> getEnvironment(@PathVariable String environmentId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.getEnvironment(environmentId));
        } catch (Exception e) {
            log.error("Error getting managed agent environment {}", environmentId, e);
            return errorJson(e);
        }
    }

    /**
     * 列出 Environments
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/environments
     */
    @GetMapping("/environments")
    public ResponseEntity<String> listEnvironments() {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.listEnvironments());
        } catch (Exception e) {
            log.error("Error listing managed agent environments", e);
            return errorJson(e);
        }
    }

    // ────────────────────────────── Session ──────────────────────────────

    /**
     * 创建 Session
     * POST http://127.0.0.1:9003/zhipuai/managed-agent/sessions
     *
     * <pre>
     * {"agent":"agent_xxx","environment_id":"env_xxx","title":"Quickstart session"}
     * </pre>
     */
    @PostMapping("/sessions")
    public ResponseEntity<String> createSession(@RequestBody Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            String agentId = string(request, "agent");
            String environmentId = string(request, "environment_id");
            if (agentId == null || environmentId == null) {
                return ResponseEntity.ok("{\"message\":\"agent and environment_id are required\",\"code\":500,\"data\":false}");
            }
            String session = managedAgentService.createSession(
                    agentId, environmentId, string(request, "title"), request);
            return ok(session);
        } catch (Exception e) {
            log.error("Error creating managed agent session", e);
            return errorJson(e);
        }
    }

    /**
     * 获取 Session（含 status / usage）
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/sessions/{sessionId}
     */
    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<String> getSession(@PathVariable String sessionId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.getSession(sessionId));
        } catch (Exception e) {
            log.error("Error getting managed agent session {}", sessionId, e);
            return errorJson(e);
        }
    }

    /**
     * 列出 Sessions
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/sessions
     */
    @GetMapping("/sessions")
    public ResponseEntity<String> listSessions() {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.listSessions());
        } catch (Exception e) {
            log.error("Error listing managed agent sessions", e);
            return errorJson(e);
        }
    }

    /**
     * 删除 Session
     * DELETE http://127.0.0.1:9003/zhipuai/managed-agent/sessions/{sessionId}
     */
    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<String> deleteSession(@PathVariable String sessionId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.deleteSession(sessionId));
        } catch (Exception e) {
            log.error("Error deleting managed agent session {}", sessionId, e);
            return errorJson(e);
        }
    }

    // ────────────────────────────── Events ──────────────────────────────

    /**
     * 发送一条 user.message 文本事件
     * POST http://127.0.0.1:9003/zhipuai/managed-agent/sessions/{sessionId}/messages
     *
     * <pre>
     * {"text":"Create a Python script ..."}
     * </pre>
     */
    @PostMapping("/sessions/{sessionId}/messages")
    public ResponseEntity<String> sendMessage(
            @PathVariable String sessionId,
            @RequestBody Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            String text = string(request, "text");
            if (text == null || text.isBlank()) {
                return ResponseEntity.ok("{\"message\":\"text is required\",\"code\":500,\"data\":false}");
            }
            return ok(managedAgentService.sendUserMessage(sessionId, text));
        } catch (Exception e) {
            log.error("Error sending message to managed agent session {}", sessionId, e);
            return errorJson(e);
        }
    }

    /**
     * 发送原始事件（1–10 条一批，整批原子校验）
     * POST http://127.0.0.1:9003/zhipuai/managed-agent/sessions/{sessionId}/events
     *
     * <pre>
     * {"events":[{"type":"user.message","content":[{"type":"text","text":"hello"}]}]}
     * </pre>
     */
    @PostMapping("/sessions/{sessionId}/events")
    public ResponseEntity<String> sendEvents(
            @PathVariable String sessionId,
            @RequestBody Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> events = (List<Map<String, Object>>) request.get("events");
            if (events == null || events.isEmpty()) {
                return ResponseEntity.ok("{\"message\":\"events is required\",\"code\":500,\"data\":false}");
            }
            return ok(managedAgentService.sendEvents(sessionId, events));
        } catch (Exception e) {
            log.error("Error sending events to managed agent session {}", sessionId, e);
            return errorJson(e);
        }
    }

    /**
     * 打断当前工作
     * POST http://127.0.0.1:9003/zhipuai/managed-agent/sessions/{sessionId}/interrupt
     */
    @PostMapping("/sessions/{sessionId}/interrupt")
    public ResponseEntity<String> interrupt(@PathVariable String sessionId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.interrupt(sessionId));
        } catch (Exception e) {
            log.error("Error interrupting managed agent session {}", sessionId, e);
            return errorJson(e);
        }
    }

    /**
     * 列出历史事件
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/sessions/{sessionId}/events?order=asc&limit=100&types=agent.message,agent.tool_use
     */
    @GetMapping("/sessions/{sessionId}/events")
    public ResponseEntity<String> listEvents(
            @PathVariable String sessionId,
            @RequestParam(value = "order", required = false) String order,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "types", required = false) String types,
            @RequestParam(value = "page", required = false) String page) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.listEvents(sessionId, order, limit, types, page));
        } catch (Exception e) {
            log.error("Error listing managed agent session events {}", sessionId, e);
            return errorJson(e);
        }
    }

    /**
     * 订阅实时事件流（SSE，live-only）。应先订阅再发消息，否则会错过实时进展。
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/sessions/{sessionId}/events/stream
     *
     * @param eventDeltas 可选，订阅增量预览，例如 eventDeltas=agent.message
     */
    @GetMapping(value = "/sessions/{sessionId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(
            @PathVariable String sessionId,
            @RequestParam(value = "eventDeltas", required = false) List<String> eventDeltas) {
        if (!bytedeskProperties.getDebug()) {
            return null;
        }
        List<String> deltas = eventDeltas == null || eventDeltas.isEmpty()
                || (eventDeltas.size() == 1 && !org.springframework.util.StringUtils.hasText(eventDeltas.get(0)))
                        ? null
                        : eventDeltas;
        return managedAgentService.streamEventsToEmitter(sessionId, deltas, managedAgentService.sseTimeoutMillis());
    }

    // ────────────────────────────── Files ──────────────────────────────

    /**
     * 列出文件；scopeId 为会话 ID 时列出 /mnt/session/outputs 下的产出文件
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/files?scopeId=sess_xxx
     */
    @GetMapping("/files")
    public ResponseEntity<String> listFiles(
            @RequestParam(value = "scopeId", required = false) String scopeId,
            @RequestParam(value = "limit", required = false) Integer limit) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.listFiles(scopeId, limit));
        } catch (Exception e) {
            log.error("Error listing managed agent files", e);
            return errorJson(e);
        }
    }

    /**
     * 获取文件元数据
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/files/{fileId}
     */
    @GetMapping("/files/{fileId}")
    public ResponseEntity<String> getFile(@PathVariable String fileId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.getFile(fileId));
        } catch (Exception e) {
            log.error("Error getting managed agent file {}", fileId, e);
            return errorJson(e);
        }
    }

    /**
     * 上传文件（multipart），用作会话输入材料
     * POST http://127.0.0.1:9003/zhipuai/managed-agent/files
     */
    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<String> uploadFile(@RequestPart("file") MultipartFile file) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            };
            return ok(managedAgentService.uploadFile(resource, file.getOriginalFilename()));
        } catch (Exception e) {
            log.error("Error uploading managed agent file", e);
            return errorJson(e);
        }
    }

    /**
     * 下载产出文件内容（仅 downloadable 为 true 的会话产物）
     * GET http://127.0.0.1:9003/zhipuai/managed-agent/files/{fileId}/content
     */
    @GetMapping("/files/{fileId}/content")
    public ResponseEntity<byte[]> downloadFile(@PathVariable String fileId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok(new byte[0]);
        }
        try {
            byte[] content = managedAgentService.downloadFileContent(fileId);
            String filename = fileId;
            try {
                Map<String, Object> meta = parseObject(managedAgentService.getFile(fileId));
                if (meta != null && meta.get("filename") != null) {
                    filename = String.valueOf(meta.get("filename"));
                }
            } catch (Exception ignore) {
                // 元数据获取失败不影响下载
            }
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(filename).build().toString())
                    .body(content);
        } catch (Exception e) {
            log.error("Error downloading managed agent file {}", fileId, e);
            return ResponseEntity.internalServerError()
                    .contentType(MediaType.TEXT_PLAIN)
                    .body(("Error: " + e.getMessage()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    /**
     * 删除文件
     * DELETE http://127.0.0.1:9003/zhipuai/managed-agent/files/{fileId}
     */
    @DeleteMapping("/files/{fileId}")
    public ResponseEntity<String> deleteFile(@PathVariable String fileId) {
        if (!bytedeskProperties.getDebug()) {
            return ResponseEntity.ok("{\"message\":\"Zhipuai managed agent service is not available\",\"code\":500,\"data\":false}");
        }
        try {
            return ok(managedAgentService.deleteFile(fileId));
        } catch (Exception e) {
            log.error("Error deleting managed agent file {}", fileId, e);
            return errorJson(e);
        }
    }

    // ────────────────────────────── Quickstart ──────────────────────────────

    /**
     * 一步执行官方快速入门流程：创建 Agent → 创建 Environment → 创建 Session →
     * 订阅事件流 → 发送 user.message → 等待 session.status_idle → 列出产出文件。
     *
     * <p>
     * 用于后端自测，不依赖前端。事件以同步方式收集，最多等待 timeoutSeconds 秒。
     * </p>
     * POST http://127.0.0.1:9003/zhipuai/managed-agent/quickstart
     *
     * <pre>
     * {"message":"Create a Python script that generates the first 20 Fibonacci numbers and saves them to /mnt/session/outputs/fibonacci.txt"}
     * </pre>
     */
    @PostMapping("/quickstart")
    public ResponseEntity<Map<String, Object>> quickstart(@RequestBody(required = false) Map<String, Object> request) {
        if (!bytedeskProperties.getDebug()) {
            Map<String, Object> unavailable = new LinkedHashMap<>();
            unavailable.put("message", "Zhipuai managed agent service is not available");
            unavailable.put("code", 500);
            unavailable.put("data", false);
            return ResponseEntity.ok(unavailable);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            String message = string(request, "message");
            if (message == null || message.isBlank()) {
                message = "Create a Python script that generates the first 20 Fibonacci numbers "
                        + "and saves them to /mnt/session/outputs/fibonacci.txt";
            }
            long timeoutSeconds = request != null && request.get("timeoutSeconds") != null
                    ? Long.parseLong(String.valueOf(request.get("timeoutSeconds")))
                    : 300L;

            // 1. 创建 Agent
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> tools = request == null ? null : (List<Map<String, Object>>) request.get("tools");
            String agent = managedAgentService.createAgent(
                    string(request, "name"), string(request, "model"), string(request, "system"), tools);
            String agentId = ZhipuaiManagedAgentRestService.extractAgentId(agent);
            result.put("agentId", agentId);
            result.put("agent", parseObject(agent));

            // 2. 创建 Environment
            @SuppressWarnings("unchecked")
            Map<String, Object> config = request == null ? null : (Map<String, Object>) request.get("config");
            String environment = managedAgentService.createEnvironment(string(request, "environmentName"), config);
            String environmentId = ZhipuaiManagedAgentRestService.extractEnvironmentId(environment);
            result.put("environmentId", environmentId);
            result.put("environment", parseObject(environment));

            // 3. 创建 Session
            String session = managedAgentService.createSession(
                    agentId, environmentId, string(request, "title"), null);
            String sessionId = ZhipuaiManagedAgentRestService.extractSessionId(session);
            result.put("sessionId", sessionId);
            result.put("session", parseObject(session));

            // 4. 先订阅事件流（独立线程），等连接建立后再发消息，避免漏掉本轮进展
            List<Map<String, Object>> receivedEvents = Collections.synchronizedList(new ArrayList<>());
            java.util.concurrent.CountDownLatch idle = new java.util.concurrent.CountDownLatch(1);
            AtomicReference<Throwable> streamError = new AtomicReference<>();
            List<String> deltas = List.of("agent.message");
            ZhipuaiManagedAgentRestService.EventStream stream = managedAgentService.streamEvents(
                    sessionId,
                    deltas,
                    data -> {
                        String type = ZhipuaiManagedAgentRestService.extractEventType(data);
                        Map<String, Object> envelope = parseObject(data);
                        if (envelope == null) {
                            envelope = new LinkedHashMap<>();
                            envelope.put("type", type);
                            envelope.put("raw", data);
                        }
                        receivedEvents.add(envelope);
                        if ("session.status_idle".equals(type)) {
                            idle.countDown();
                        }
                    },
                    error -> {
                        streamError.set(error);
                        idle.countDown();
                    });
            try {
                if (!stream.awaitConnected(30, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new IllegalStateException("timed out waiting for managed agents SSE stream to connect");
                }
                if (streamError.get() != null) {
                    throw new IllegalStateException("managed agents SSE stream failed: " + streamError.get().getMessage(),
                            streamError.get());
                }

                // 5. 发送 user.message
                String sendResponse = managedAgentService.sendUserMessage(sessionId, message);
                result.put("sendResponse", parseObject(sendResponse));

                // 6. 等待本轮结束（session.status_idle）
                boolean finished = idle.await(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS);
                result.put("finished", finished);
                result.put("events", new ArrayList<>(receivedEvents));
                result.put("agentMessage", joinAgentMessages(receivedEvents));
                if (streamError.get() != null) {
                    result.put("streamError", String.valueOf(streamError.get().getMessage()));
                }

                // 7. 列出产出文件
                if (finished) {
                    result.put("files", parseObject(managedAgentService.listFiles(sessionId, null)));
                }
            } finally {
                stream.close();
            }
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Error running managed agent quickstart", e);
            result.put("error", e.getMessage());
            return ResponseEntity.internalServerError().body(result);
        }
    }

    // ────────────────────────────── 工具 ──────────────────────────────

    private static String string(Map<String, Object> request, String key) {
        if (request == null) {
            return null;
        }
        Object value = request.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static String joinAgentMessages(List<Map<String, Object>> receivedEvents) {
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> envelope : receivedEvents) {
            if (!"agent.message".equals(envelope.get("type"))) {
                continue;
            }
            Object content = envelope.get("content");
            if (!(content instanceof List<?> blocks)) {
                continue;
            }
            for (Object block : blocks) {
                if (block instanceof Map<?, ?> b && "text".equals(b.get("type")) && b.get("text") != null) {
                    sb.append(b.get("text"));
                }
            }
        }
        return sb.toString();
    }

    /**
     * 原样透传上游 JSON（上游返回的即为 JSON 字符串）。
     */
    private static ResponseEntity<String> ok(String json) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(json);
    }

    /**
     * 统一错误返回，保持与 JsonResult 一致的 {message, code, data} 结构。
     */
    private static ResponseEntity<String> errorJson(Exception e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Error: " + e.getMessage());
        body.put("code", 500);
        body.put("data", false);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(toJson(body));
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            return "{\"message\":\"serialization error\",\"code\":500,\"data\":false}";
        }
    }

    /**
     * 把上游 JSON 字符串解析为 Map/List，便于嵌套到响应对象中正确序列化；解析失败返回 null。
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> parseObject(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return (Map<String, Object>) MAPPER.readValue(json, Map.class);
        } catch (Exception e) {
            return null;
        }
    }
}
