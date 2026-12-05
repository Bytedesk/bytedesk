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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 Managed Agents REST 服务
 * https://docs.bigmodel.cn/cn/managed-agents/quickstart
 *
 * <p>
 * 封装 Managed Agents 的 HTTP + SSE 接口：
 * </p>
 * <ul>
 * <li>POST /v1/agents — 创建 Agent</li>
 * <li>POST /v1/environments — 创建 Environment</li>
 * <li>POST /v1/sessions — 创建 Session</li>
 * <li>POST /v1/sessions/{id}/events — 发送事件</li>
 * <li>GET /v1/sessions/{id}/events — 列出历史事件</li>
 * <li>GET /v1/sessions/{id}/events/stream — SSE 实时流（live-only，仅推送连接建立后的事件）</li>
 * <li>GET /v1/files?scope_id={id} — 列出会话产出文件</li>
 * <li>GET /v1/files/{id}/content — 下载产出文件</li>
 * </ul>
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "spring.ai.zhipuai.managed-agent", name = "enabled", havingValue = "true", matchIfMissing = false)
public class ZhipuaiManagedAgentRestService {

    private static final String SSE_PING_PREFIX = ":";

    private final ZhipuaiManagedAgentProperties properties;

    private final RestClient restClient;

    private final String chatApiKey;

    public ZhipuaiManagedAgentRestService(
            ZhipuaiManagedAgentProperties properties,
            RestClient.Builder restClientBuilder,
            AcceptEncodingIdentityRestClientCustomizer acceptEncodingIdentityRestClientCustomizer,
            @Value("${spring.ai.zhipuai.api-key:}") String chatApiKey) {
        this.properties = properties;
        this.chatApiKey = chatApiKey;

        String baseUrl = properties.getBaseUrl().replaceAll("/+$", "");
        acceptEncodingIdentityRestClientCustomizer.customizeForBaseUrl(restClientBuilder, baseUrl);
        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .defaultHeaders(headers -> applyAuthHeaders(headers, null))
                .build();
    }

    // ────────────────────────────── 通用 ──────────────────────────────

    /**
     * 当前生效的 API Key：优先 managed-agent.api-key，为空时回退到 spring.ai.zhipuai.api-key。
     */
    public String resolveApiKey() {
        return StringUtils.hasText(properties.getApiKey()) ? properties.getApiKey() : chatApiKey;
    }

    public boolean isAvailable() {
        return StringUtils.hasText(resolveApiKey());
    }

    private void applyAuthHeaders(HttpHeaders headers, String contentType) {
        headers.set("Authorization", "Bearer " + resolveApiKey());
        headers.set("zai-version", properties.getApiVersion());
        headers.set("zai-beta", properties.getBeta());
        if (contentType != null) {
            headers.set(HttpHeaders.CONTENT_TYPE, contentType);
        }
        headers.set(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
    }

    private String postJson(String uri, Object body) {
        return execute(() -> restClient.post()
                .uri(uri)
                .headers(headers -> applyAuthHeaders(headers, MediaType.APPLICATION_JSON_VALUE))
                .body(body)
                .retrieve()
                .body(String.class));
    }

    private String postJsonMultipart(String uri, org.springframework.util.MultiValueMap<String, org.springframework.http.HttpEntity<?>> body) {
        return execute(() -> restClient.post()
                .uri(uri)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(String.class));
    }

    private String getJson(String uri) {
        return execute(() -> restClient.get()
                .uri(uri)
                .retrieve()
                .body(String.class));
    }

    private String deleteJson(String uri) {
        return execute(() -> restClient.delete()
                .uri(uri)
                .retrieve()
                .body(String.class));
    }

    /**
     * 统一执行：响应体按原始 JSON 字符串返回，不经过 Spring 7 的 Jackson 3 HttpMessageConverter
     * （与本仓库 Jackson 2 类型不兼容），由 controller 以 application/json 原样透传。
     */
    private String execute(java.util.function.Supplier<String> supplier) {
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai managed-agent api key is not configured");
        }
        try {
            String raw = supplier.get();
            log.debug("Managed Agents response: {}", raw);
            return raw;
        } catch (RestClientException e) {
            log.error("Managed Agents request failed", e);
            throw e;
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static JsonNode parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return new ObjectMapper().readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    // ────────────────────────────── Agent ──────────────────────────────

    /**
     * 创建 Agent
     * POST /v1/agents
     */
    public String createAgent(String name, String model, String system, List<Map<String, Object>> tools) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("name", StringUtils.hasText(name) ? name : "bytedesk-agent");
        body.put("model", StringUtils.hasText(model) ? model : properties.getDefaultModel());
        if (StringUtils.hasText(system)) {
            body.put("system", system);
        }
        if (tools == null) {
            body.put("tools", List.of(Map.of("type", properties.getDefaultToolset())));
        } else {
            body.put("tools", tools);
        }
        return postJson("/v1/agents", body);
    }

    /**
     * 获取 Agent
     * GET /v1/agents/{id}
     */
    public String getAgent(String agentId) {
        Assert.hasText(agentId, "agentId must not be blank");
        return getJson("/v1/agents/" + agentId);
    }

    /**
     * 列出 Agents
     * GET /v1/agents
     */
    public String listAgents() {
        return getJson("/v1/agents");
    }

    // ────────────────────────────── Environment ──────────────────────────────

    /**
     * 创建 Environment（云沙箱，网络 unrestricted）
     * POST /v1/environments
     */
    public String createEnvironment(String name, Map<String, Object> config) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("name", StringUtils.hasText(name) ? name : properties.getDefaultEnvironmentName());
        body.put("config", config != null ? config
                : Map.of("type", "cloud", "networking", Map.of("type", "unrestricted")));
        return postJson("/v1/environments", body);
    }

    /**
     * 获取 Environment
     * GET /v1/environments/{id}
     */
    public String getEnvironment(String environmentId) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        return getJson("/v1/environments/" + environmentId);
    }

    /**
     * 列出 Environments
     * GET /v1/environments
     */
    public String listEnvironments() {
        return getJson("/v1/environments");
    }

    // ────────────────────────────── Session ──────────────────────────────

    /**
     * 创建 Session（最小请求只需要 agent 与 environment_id）
     * POST /v1/sessions
     */
    public String createSession(String agentId, String environmentId, String title, Map<String, Object> extraBody) {
        Assert.hasText(agentId, "agentId must not be blank");
        Assert.hasText(environmentId, "environmentId must not be blank");

        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("agent", agentId);
        body.put("environment_id", environmentId);
        if (StringUtils.hasText(title)) {
            body.put("title", title);
        }
        if (extraBody != null) {
            extraBody.forEach((key, value) -> {
                if (!"agent".equals(key) && !"environment_id".equals(key)) {
                    body.put(key, value);
                }
            });
        }
        return postJson("/v1/sessions", body);
    }

    /**
     * 获取 Session（含 usage）
     * GET /v1/sessions/{id}
     */
    public String getSession(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        return getJson("/v1/sessions/" + sessionId);
    }

    /**
     * 列出 Sessions
     * GET /v1/sessions
     */
    public String listSessions() {
        return getJson("/v1/sessions");
    }

    /**
     * 删除 Session
     * DELETE /v1/sessions/{id}
     */
    public String deleteSession(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        return deleteJson("/v1/sessions/" + sessionId);
    }

    // ────────────────────────────── Events ──────────────────────────────

    /**
     * 发送一条 user.message 文本事件
     * POST /v1/sessions/{id}/events
     */
    public String sendUserMessage(String sessionId, String text) {
        Map<String, Object> event = new java.util.LinkedHashMap<>();
        event.put("type", "user.message");
        event.put("content", List.of(Map.of("type", "text", "text", text)));
        return sendEvents(sessionId, List.of(event));
    }

    /**
     * 发送事件（1–10 条一批，整批原子校验）
     * POST /v1/sessions/{id}/events
     */
    public String sendEvents(String sessionId, List<Map<String, Object>> events) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notEmpty(events, "events must not be empty");
        return postJson("/v1/sessions/" + sessionId + "/events", Map.of("events", events));
    }

    /**
     * 发送 user.interrupt，请求停止当前工作
     * POST /v1/sessions/{id}/events
     */
    public String interrupt(String sessionId) {
        return sendEvents(sessionId, List.of(Map.of("type", "user.interrupt")));
    }

    /**
     * 列出历史事件
     * GET /v1/sessions/{id}/events?order=asc&limit=100
     *
     * @param types 可选，逗号分隔的事件类型过滤，例如 "agent.message,agent.tool_use"
     */
    public String listEvents(String sessionId, String order, Integer limit, String types, String page) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        return execute(() -> restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.path("/v1/sessions/" + sessionId + "/events")
                            .queryParam("order", StringUtils.hasText(order) ? order : "asc");
                    if (limit != null) {
                        builder.queryParam("limit", limit);
                    }
                    if (StringUtils.hasText(types)) {
                        builder.queryParam("types", types);
                    }
                    if (StringUtils.hasText(page)) {
                        builder.queryParam("page", page);
                    }
                    return builder.build();
                })
                .retrieve()
                .body(String.class));
    }

    /**
     * 订阅会话实时事件流（SSE，live-only），按条回调原始 data 负载。
     * GET /v1/sessions/{id}/events/stream
     *
     * <p>
     * 流只推送连接建立之后的事件，应在发送消息之前先订阅；流在独立虚拟线程上读取，
     * 不阻塞调用线程。服务端每 15 秒发送 ": ping" 注释帧，此处已过滤。
     * 使用完毕后应 {@link EventStream#close()} 释放底层连接。
     * </p>
     *
     * @param eventDeltas 可选，订阅增量预览的事件类型（agent.message / agent.thinking），为空则不订阅
     * @param onData       每条 SSE data 的回调（已去掉 "data: " 前缀）
     * @param onError      异常回调（主动 close 不触发）
     */
    public EventStream streamEvents(
            String sessionId,
            List<String> eventDeltas,
            Consumer<String> onData,
            Consumer<Throwable> onError) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notNull(onData, "onData must not be null");

        EventStream stream = new EventStream();
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                if (!isAvailable()) {
                    throw new IllegalStateException("Zhipuai managed-agent api key is not configured");
                }
                restClient.get()
                        .uri(uriBuilder -> {
                            var builder = uriBuilder.path("/v1/sessions/" + sessionId + "/events/stream");
                            if (eventDeltas != null) {
                                for (String type : eventDeltas) {
                                    if (StringUtils.hasText(type)) {
                                        builder.queryParam("event_deltas[]", type);
                                    }
                                }
                            }
                            return builder.build();
                        })
                        .headers(headers -> {
                            applyAuthHeaders(headers, null);
                            headers.set(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE);
                        })
                        .exchange((request, response) -> {
                            stream.response = response;
                            try {
                                if (stream.closed) {
                                    response.close();
                                    return null;
                                }
                                if (response.getStatusCode().isError()) {
                                    String errorBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                                    throw new IllegalStateException(
                                            "SSE stream failed with status " + response.getStatusCode() + ": " + errorBody);
                                }
                            } finally {
                                stream.connected.countDown();
                            }
                            readSseStream(response, stream, onData);
                            return null;
                        });
            } catch (Exception e) {
                if (stream.closed) {
                    log.debug("Managed agents SSE stream closed for session {}", sessionId);
                    return;
                }
                log.error("Error reading managed agents SSE stream for session {}", sessionId, e);
                if (onError != null) {
                    onError.accept(e);
                }
            } finally {
                stream.connected.countDown();
            }
        });
        stream.thread = thread;
        return stream;
    }

    /**
     * SSE 事件流订阅句柄：可等待连接建立、可主动关闭以释放底层连接。
     */
    public static final class EventStream implements AutoCloseable {

        private volatile Thread thread;

        private final CountDownLatch connected = new CountDownLatch(1);

        private volatile ClientHttpResponse response;

        private volatile boolean closed;

        private EventStream() {
        }

        /**
         * 等待与服务端建立 HTTP 连接（响应头已返回）。注意连接建立不等于服务端订阅已注册完成，
         * 需要严格不漏事件时应通过历史事件接口补齐。
         */
        public boolean awaitConnected(long timeout, TimeUnit unit) throws InterruptedException {
            return connected.await(timeout, unit);
        }

        /**
         * 等待流结束（服务端关闭连接或出错）。
         */
        public void await() throws InterruptedException {
            Thread current = thread;
            if (current != null) {
                current.join();
            }
        }

        public boolean isClosed() {
            return closed;
        }

        /**
         * 主动关闭：释放底层 HTTP 连接并停止读取；不触发 onError。
         */
        @Override
        public void close() {
            closed = true;
            ClientHttpResponse current = response;
            if (current != null) {
                try {
                    current.close();
                } catch (Exception e) {
                    log.debug("Error closing managed agents SSE response", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }
    }

    private void readSseStream(ClientHttpResponse response, EventStream stream, Consumer<String> onData)
            throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            StringBuilder data = new StringBuilder();
            while (!stream.closed && (line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (data.length() > 0) {
                        onData.accept(data.toString());
                        data.setLength(0);
                    }
                    continue;
                }
                if (line.startsWith(SSE_PING_PREFIX)) {
                    // 服务端保活注释帧 ": ping"，忽略
                    continue;
                }
                if (line.startsWith("data:")) {
                    data.append(line.substring(5).trim());
                }
                // event: / id: / retry: 行此处不处理，data 中已包含 type 字段
            }
            if (!stream.closed && data.length() > 0) {
                onData.accept(data.toString());
            }
        }
    }

    /**
     * 订阅事件流并转发为 Spring SseEmitter，便于浏览器/前端直接消费。
     * 客户端断开、超时或上游出错时自动关闭上游订阅。
     */
    public SseEmitter streamEventsToEmitter(String sessionId, List<String> eventDeltas, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        AtomicBoolean clientGone = new AtomicBoolean(false);

        EventStream stream = streamEvents(
                sessionId,
                eventDeltas,
                data -> {
                    if (clientGone.get()) {
                        return;
                    }
                    try {
                        emitter.send(SseEmitter.event().data(data));
                    } catch (IOException | IllegalStateException e) {
                        // 客户端已断开，结束上游订阅
                        clientGone.set(true);
                        emitter.complete();
                    }
                },
                error -> {
                    if (clientGone.get()) {
                        emitter.complete();
                    } else {
                        emitter.completeWithError(error);
                    }
                });

        Runnable shutdown = () -> {
            clientGone.set(true);
            stream.close();
        };
        emitter.onCompletion(shutdown);
        emitter.onTimeout(() -> {
            log.warn("Managed agents SSE connection timed out for session {}", sessionId);
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("Managed agents SSE connection error for session {}", sessionId, e);
            emitter.complete();
        });
        return emitter;
    }

    // ────────────────────────────── Files ──────────────────────────────

    /**
     * 列出文件；scope_id 传会话 ID 时列出该会话 /mnt/session/outputs 下的产出文件
     * GET /v1/files?scope_id={scopeId}&limit={limit}
     */
    public String listFiles(String scopeId, Integer limit) {
        return execute(() -> restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.path("/v1/files");
                    if (StringUtils.hasText(scopeId)) {
                        builder.queryParam("scope_id", scopeId);
                    }
                    if (limit != null) {
                        builder.queryParam("limit", limit);
                    }
                    return builder.build();
                })
                .retrieve()
                .body(String.class));
    }

    /**
     * 获取文件元数据
     * GET /v1/files/{id}
     */
    public String getFile(String fileId) {
        Assert.hasText(fileId, "fileId must not be blank");
        return getJson("/v1/files/" + fileId);
    }

    /**
     * 下载文件内容（仅 downloadable 为 true 的会话产物）
     * GET /v1/files/{id}/content
     */
    public byte[] downloadFileContent(String fileId) {
        Assert.hasText(fileId, "fileId must not be blank");
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai managed-agent api key is not configured");
        }
        return restClient.get()
                .uri("/v1/files/" + fileId + "/content")
                .retrieve()
                .body(byte[].class);
    }

    /**
     * 上传文件（multipart），用作会话输入材料
     * POST /v1/files
     */
    public String uploadFile(Resource file, String filename) {
        Assert.notNull(file, "file must not be null");
        org.springframework.http.client.MultipartBodyBuilder builder = new org.springframework.http.client.MultipartBodyBuilder();
        builder.part("file", file, MediaType.APPLICATION_OCTET_STREAM)
                .filename(StringUtils.hasText(filename) ? filename : file.getFilename());
        return postJsonMultipart("/v1/files", builder.build());
    }

    /**
     * 删除文件
     * DELETE /v1/files/{id}
     */
    public String deleteFile(String fileId) {
        Assert.hasText(fileId, "fileId must not be blank");
        return deleteJson("/v1/files/" + fileId);
    }

    // ────────────────────────────── 便捷：解析 ──────────────────────────────

    /**
     * 从 createAgent 响应中提取 id
     */
    public static String extractAgentId(String agent) {
        return textOrNull(parse(agent), "id");
    }

    /**
     * 从 createEnvironment 响应中提取 id
     */
    public static String extractEnvironmentId(String environment) {
        return textOrNull(parse(environment), "id");
    }

    /**
     * 从 createSession 响应中提取 id
     */
    public static String extractSessionId(String session) {
        return textOrNull(parse(session), "id");
    }

    /**
     * 从 listFiles 响应中提取所有文件 id（新协议与旧协议均为 data[]）
     */
    public static List<String> extractFileIds(String files) {
        List<String> ids = new ArrayList<>();
        JsonNode data = files == null ? null : parse(files).get("data");
        if (data != null && data.isArray()) {
            for (JsonNode item : data) {
                String id = textOrNull(item, "id");
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    /**
     * 从事件 JSON 中提取 type 字段
     */
    public static String extractEventType(String eventData) {
        return textOrNull(parse(eventData), "type");
    }

    /**
     * 从 agent.message 事件中拼接出纯文本
     */
    public static String extractMessageText(String eventData) {
        JsonNode node = parse(eventData);
        JsonNode content = node == null ? null : node.get("content");
        if (content == null || !content.isArray()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode block : content) {
            if ("text".equals(textOrNull(block, "type"))) {
                String text = textOrNull(block, "text");
                if (text != null) {
                    sb.append(text);
                }
            }
        }
        return sb.toString();
    }

    /**
     * 将 SSE 超时秒数转换为毫秒
     */
    public long sseTimeoutMillis() {
        return properties.getSseReadTimeoutSeconds() > 0
                ? Duration.ofSeconds(properties.getSseReadTimeoutSeconds()).toMillis()
                : 0L;
    }

    /**
     * 配置属性只读视图
     */
    public ZhipuaiManagedAgentProperties getProperties() {
        return properties;
    }
}
