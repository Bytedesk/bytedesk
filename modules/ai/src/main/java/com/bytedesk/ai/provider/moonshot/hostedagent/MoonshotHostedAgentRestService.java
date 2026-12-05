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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.moonshot.MoonshotUrlUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Kimi 托管智能体 REST 服务
 * https://platform.kimi.com/docs/hosted-agents/overview
 * https://platform.kimi.com/docs/hosted-agents/quickstart
 *
 * <p>
 * 封装托管智能体的 HTTP + SSE 接口（{@code kimi-api-version: 2026-09-01-beta}）。本服务各方法的 URI
 * 已包含 {@code /v1} 前缀（与官方文档一致），因此 base-url 规范化为不带版本段的主机根
 * （如 {@code https://api.moonshot.cn/}），避免拼接出 {@code /v1/v1/...}。
 * </p>
 * <ul>
 * <li>POST /v1/agents — 创建 Agent；GET /v1/agents — 列出；PATCH /v1/agents/{id} — 更新（生成新版本）；
 *     POST /v1/agents/{id}/archive — 归档；GET /v1/agents/{id}/versions — 版本历史</li>
 * <li>POST /v1/environments — 创建 Environment；GET /v1/environments — 列出；GET /v1/environments/{id} — 获取；
 *     PATCH /v1/environments/{id} — 更新；POST /v1/environments/{id}/archive — 归档；DELETE /v1/environments/{id} — 删除</li>
 * <li>POST /v1/sessions — 创建 Session；GET /v1/sessions — 列出；GET /v1/sessions/{id} — 获取；
 *     PATCH /v1/sessions/{id} — 更新标题 / 覆盖配置；POST /v1/sessions/{id}/archive — 归档；DELETE /v1/sessions/{id} — 删除</li>
 * <li>POST /v1/sessions/{id}/events — 发送事件（user.message / user.interrupt …）；GET /v1/sessions/{id}/events — 历史事件；
 *     GET /v1/sessions/{id}/events/stream — SSE 实时流（支持 cursor / Last-Event-ID 断线续读）</li>
 * <li>GET /v1/artifacts?session_id= — 列出产物；GET /v1/artifacts/{id}/content — 下载产物</li>
 * <li>GET /v1/sessions/{id}/filesystem — 列出会话文件；GET /v1/sessions/{id}/filesystem/raw?path= — 下载会话文件</li>
 * </ul>
 * <p>
 * 响应体按原始 JSON 字符串返回，不经过 Spring 7 的 Jackson 3 HttpMessageConverter（与本仓库 Jackson 2 类型不兼容），
 * 由 Controller 以 application/json 原样透传，便于对照官方文档调试。
 * </p>
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "spring.ai.moonshot.hosted-agent", name = "enabled", havingValue = "true", matchIfMissing = false)
public class MoonshotHostedAgentRestService {

    private static final String SSE_PING_PREFIX = ":";

    private final MoonshotHostedAgentProperties properties;

    private final RestClient restClient;

    private final String chatApiKey;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public MoonshotHostedAgentRestService(
            MoonshotHostedAgentProperties properties,
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.moonshot.api-key:}") String chatApiKey) {
        this.properties = properties;
        this.chatApiKey = chatApiKey;

        // URI 已含 /v1 前缀，base-url 取主机根；同时兼容用户填写 .../v1 或 .../v1/ 的情况
        String baseUrl = MoonshotUrlUtils.normalizeBaseUrl(properties.getBaseUrl());
        this.restClient = restClientBuilder
                .baseUrl(baseUrl.substring(0, baseUrl.length() - VERSION_SEGMENT.length()))
                .defaultHeaders(this::applyAuthHeaders)
                .build();
    }

    /** {@link MoonshotUrlUtils} 规范化结果的结尾版本段（"/v1/"），去掉后即主机根 */
    private static final String VERSION_SEGMENT = "/v1/";

    // ────────────────────────────── 通用 ──────────────────────────────

    /**
     * 当前生效的 API Key：优先 hosted-agent.api-key，为空时回退到 spring.ai.moonshot.api-key。
     */
    public String resolveApiKey() {
        return StringUtils.hasText(properties.getApiKey()) ? properties.getApiKey() : chatApiKey;
    }

    public boolean isAvailable() {
        return StringUtils.hasText(resolveApiKey());
    }

    private void applyAuthHeaders(HttpHeaders headers) {
        headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + resolveApiKey());
        headers.set("kimi-api-version", properties.getApiVersion());
        headers.set(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
    }

    private String postJson(String uri, Object body) {
        return execute(() -> restClient.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class));
    }

    private String patchJson(String uri, Object body) {
        return execute(() -> restClient.patch()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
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

    /**
     * 归档 / 删除等返回 204 无响应体的操作，统一返回描述性 JSON。
     */
    private String postNoContent(String uri) {
        execute(() -> restClient.post()
                .uri(uri)
                .retrieve()
                .body(String.class));
        return archivedJson(uri);
    }

    private String deleteNoContent(String uri) {
        execute(() -> restClient.delete()
                .uri(uri)
                .retrieve()
                .body(String.class));
        return deletedJson(uri);
    }

    /**
     * 统一执行：响应体按原始 JSON 字符串返回，不经过 Spring 7 的 Jackson 3 HttpMessageConverter。
     */
    private String execute(Supplier<String> supplier) {
        if (!isAvailable()) {
            throw new IllegalStateException("Kimi hosted-agent api key is not configured");
        }
        try {
            String raw = supplier.get();
            log.debug("Hosted Agents response: {}", raw);
            return raw;
        } catch (RestClientException e) {
            log.error("Hosted Agents request failed", e);
            throw e;
        }
    }

    private static JsonNode parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    // ────────────────────────────── Agent ──────────────────────────────

    /**
     * 创建 Agent。最小请求只需要 name 与 model。
     * POST /v1/agents
     *
     * @param name     智能体名称，1–256 字符
     * @param model    模型 ID 字符串（如 kimi-k3.1-pro），为空时使用默认模型
     * @param system   系统提示词，最长 100,000 字符
     * @param tools    工具声明列表，最多 128 个；为 null 时使用默认 agent_toolset
     * @param extraBody 额外字段（description / metadata / mcp_servers / skills / plugins / multiagent）
     */
    public String createAgent(String name, String model, String system, List<Map<String, Object>> tools,
            Map<String, Object> extraBody) {
        Assert.hasText(name, "name must not be blank");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("model", StringUtils.hasText(model) ? model : properties.getDefaultModel());
        if (StringUtils.hasText(system)) {
            body.put("system", system);
        }
        if (tools != null) {
            body.put("tools", tools);
        }
        if (extraBody != null) {
            extraBody.forEach((key, value) -> {
                if (!"name".equals(key) && !"model".equals(key) && !"system".equals(key) && !"tools".equals(key)) {
                    body.put(key, value);
                }
            });
        }
        return postJson("/v1/agents", body);
    }

    /**
     * 列出 Agents。
     * GET /v1/agents
     *
     * @param excludeMultiagent 可选，true 时只返回未配置 multiagent 的智能体
     */
    public String listAgents(Boolean excludeMultiagent) {
        return getJson("/v1/agents" + (Boolean.TRUE.equals(excludeMultiagent) ? "?exclude_multiagent=true" : ""));
    }

    /**
     * 获取 Agent。
     * GET /v1/agents/{id}
     */
    public String getAgent(String agentId) {
        Assert.hasText(agentId, "agentId must not be blank");
        return getJson("/v1/agents/" + agentId);
    }

    /**
     * 更新 Agent。不可变版本机制：PATCH 基于当前配置生成新版本，出现的字段即被修改。
     * PATCH /v1/agents/{id}
     */
    public String updateAgent(String agentId, Map<String, Object> body) {
        Assert.hasText(agentId, "agentId must not be blank");
        Assert.notNull(body, "body must not be null");
        return patchJson("/v1/agents/" + agentId, body);
    }

    /**
     * 归档 Agent（不可逆，返回 204）。
     * POST /v1/agents/{id}/archive
     */
    public String archiveAgent(String agentId) {
        Assert.hasText(agentId, "agentId must not be blank");
        return postNoContent("/v1/agents/" + agentId + "/archive");
    }

    /**
     * 列出 Agent 版本历史。
     * GET /v1/agents/{id}/versions
     */
    public String listAgentVersions(String agentId, Integer pageSize, String pageToken) {
        Assert.hasText(agentId, "agentId must not be blank");
        return getJson(paged("/v1/agents/" + agentId + "/versions", pageSize, pageToken));
    }

    // ────────────────────────────── Environment ──────────────────────────────

    /**
     * 创建 Environment（云沙箱）。config 为必填，{@code {"type":"cloud"}} 表示使用默认配置。
     * POST /v1/environments
     */
    public String createEnvironment(String name, Map<String, Object> config, Map<String, Object> extraBody) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", StringUtils.hasText(name) ? name : properties.getDefaultEnvironmentName());
        body.put("config", config != null ? config : Map.of("type", "cloud"));
        if (extraBody != null) {
            extraBody.forEach((key, value) -> {
                if (!"name".equals(key) && !"config".equals(key)) {
                    body.put(key, value);
                }
            });
        }
        return postJson("/v1/environments", body);
    }

    /**
     * 列出 Environments。
     * GET /v1/environments
     */
    public String listEnvironments(Integer pageSize, String pageToken, Boolean includeArchived) {
        return getJson(paged("/v1/environments", pageSize, pageToken, "include_archived", includeArchived));
    }

    /**
     * 获取 Environment（含 build_status：building / ready / failed）。
     * GET /v1/environments/{id}
     */
    public String getEnvironment(String environmentId) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        return getJson("/v1/environments/" + environmentId);
    }

    /**
     * 更新 Environment。替换 config 时请提交希望保留的完整 config。
     * PATCH /v1/environments/{id}
     */
    public String updateEnvironment(String environmentId, Map<String, Object> body) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        Assert.notNull(body, "body must not be null");
        return patchJson("/v1/environments/" + environmentId, body);
    }

    /**
     * 归档 Environment（不可撤销，返回 204）。
     * POST /v1/environments/{id}/archive
     */
    public String archiveEnvironment(String environmentId) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        return postNoContent("/v1/environments/" + environmentId + "/archive");
    }

    /**
     * 删除 Environment。只能删除已归档且无未终止会话引用的环境（返回 204）。
     * DELETE /v1/environments/{id}
     */
    public String deleteEnvironment(String environmentId) {
        Assert.hasText(environmentId, "environmentId must not be blank");
        return deleteNoContent("/v1/environments/" + environmentId);
    }

    // ────────────────────────────── Session ──────────────────────────────

    /**
     * 创建 Session。agent_id 与 environment_id 必填；创建后处于 idle，不会自动执行。
     * POST /v1/sessions
     */
    public String createSession(String agentId, String environmentId, Map<String, Object> extraBody) {
        Assert.hasText(agentId, "agent_id must not be blank");
        Assert.hasText(environmentId, "environment_id must not be blank");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("agent_id", agentId);
        body.put("environment_id", environmentId);
        if (extraBody != null) {
            extraBody.forEach((key, value) -> {
                if (!"agent_id".equals(key) && !"environment_id".equals(key)) {
                    body.put(key, value);
                }
            });
        }
        return postJson("/v1/sessions", body);
    }

    /**
     * 列出 Sessions。
     * GET /v1/sessions
     */
    public String listSessions(Integer pageSize, String pageToken, String order, String agentId, Boolean includeArchived) {
        return getJson(paged("/v1/sessions", pageSize, pageToken, "order", order, "agent_id", agentId,
                "include_archived", includeArchived));
    }

    /**
     * 获取 Session（status：idle / running / stopping / terminated）。
     * GET /v1/sessions/{id}
     */
    public String getSession(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        return getJson("/v1/sessions/" + sessionId);
    }

    /**
     * 更新 Session（标题 / metadata / agent_overrides）。
     * PATCH /v1/sessions/{id}
     */
    public String updateSession(String sessionId, Map<String, Object> body) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notNull(body, "body must not be null");
        return patchJson("/v1/sessions/" + sessionId, body);
    }

    /**
     * 归档 Session（置为 terminated，不可逆，返回 204）。running 状态不能归档。
     * POST /v1/sessions/{id}/archive
     */
    public String archiveSession(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        return postNoContent("/v1/sessions/" + sessionId + "/archive");
    }

    /**
     * 删除 Session。只能删除已归档的会话（返回 204）。
     * DELETE /v1/sessions/{id}
     */
    public String deleteSession(String sessionId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        return deleteNoContent("/v1/sessions/" + sessionId);
    }

    // ────────────────────────────── Events ──────────────────────────────

    /**
     * 发送一条 user.message 文本事件（请求成功返回 202）。
     * POST /v1/sessions/{id}/events
     */
    public String sendUserMessage(String sessionId, String text) {
        Assert.hasText(text, "text must not be blank");
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "user.message");
        event.put("data", Map.of("content", List.of(Map.of("type", "text", "text", text))));
        return sendEvents(sessionId, List.of(event));
    }

    /**
     * 发送事件（user.message / user.interrupt / user.tool_confirmation / user.custom_tool_result）。
     * POST /v1/sessions/{id}/events
     */
    public String sendEvents(String sessionId, List<Map<String, Object>> events) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notEmpty(events, "events must not be empty");
        return postJson("/v1/sessions/" + sessionId + "/events", Map.of("events", events));
    }

    /**
     * 发送 user.interrupt，停止当前轮次。必须是请求中唯一的事件，不进入队列。
     * POST /v1/sessions/{id}/events
     */
    public String interrupt(String sessionId) {
        return sendEvents(sessionId, List.of(Map.of("type", "user.interrupt")));
    }

    /**
     * 分页读取历史事件。响应含 items（按 processed_at 排序）、next_page_token、stream_cursor。
     * GET /v1/sessions/{id}/events
     */
    public String listEvents(String sessionId, Integer pageSize, String pageToken, String order) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        return getJson(paged("/v1/sessions/" + sessionId + "/events", pageSize, pageToken, "order", order));
    }

    /**
     * 订阅会话实时事件流（SSE），按条回调原始 data 负载。
     * GET /v1/sessions/{id}/events/stream
     *
     * <p>
     * 服务端先发送一条 {@code event: control} 消息告知当前恢复游标，之后每 30 秒发送 {@code ": hb"} 保活。
     * 流在独立虚拟线程上读取，不阻塞调用线程。应在发送消息之前先订阅；使用完毕后应
     * {@link EventStream#close()} 释放底层连接。
     * </p>
     *
     * @param sessionId      会话 ID
     * @param cursor          可选，恢复游标；首次订阅传 "now" 表示只接收连接建立后的事件
     * @param lastEventId     可选，等价于 cursor 的 {@code Last-Event-ID} 请求头（cursor 优先）
     * @param includeDeltas   可选，true 时额外接收 agent.delta 增量事件
     * @param onData          每条 SSE data 的回调（已去掉 "data: " 前缀）
     * @param onError         异常回调（主动 close 不触发）
     */
    public EventStream streamEvents(
            String sessionId,
            String cursor,
            String lastEventId,
            Boolean includeDeltas,
            Consumer<String> onData,
            Consumer<Throwable> onError) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.notNull(onData, "onData must not be null");

        EventStream stream = new EventStream();
        Thread thread = Thread.startVirtualThread(() -> {
            try {
                if (!isAvailable()) {
                    throw new IllegalStateException("Kimi hosted-agent api key is not configured");
                }
                restClient.get()
                        .uri(uriBuilder -> {
                            var builder = uriBuilder.path("/v1/sessions/" + sessionId + "/events/stream");
                            if (StringUtils.hasText(cursor)) {
                                builder.queryParam("cursor", cursor);
                            }
                            if (Boolean.TRUE.equals(includeDeltas)) {
                                builder.queryParam("include_deltas", "true");
                            }
                            return builder.build();
                        })
                        .headers(headers -> {
                            applyAuthHeaders(headers);
                            headers.set(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE);
                            if (StringUtils.hasText(lastEventId) && !StringUtils.hasText(cursor)) {
                                headers.set("Last-Event-ID", lastEventId);
                            }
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
                    log.debug("Hosted agents SSE stream closed for session {}", sessionId);
                    return;
                }
                log.error("Error reading hosted agents SSE stream for session {}", sessionId, e);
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
         * 等待与服务端建立 HTTP 连接（响应头已返回）。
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
                    log.debug("Error closing hosted agents SSE response", e);
                }
            }
            Thread currentThread = thread;
            if (currentThread != null) {
                currentThread.interrupt();
            }
        }
    }

    /**
     * 读取 SSE 流：按空行分帧，仅把业务事件（KHA 事件对象）的 data 回调给调用方。
     * {@code event: control}（恢复游标通告）与 {@code ": hb"} 保活注释不回调；
     * {@code event: error} 表示流本身失败，服务端随后会关闭连接。
     */
    private void readSseStream(ClientHttpResponse response, EventStream stream, Consumer<String> onData)
            throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            String eventName = null;
            StringBuilder data = new StringBuilder();
            while (!stream.closed && (line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    dispatch(eventName, data, onData);
                    eventName = null;
                    continue;
                }
                if (line.startsWith(SSE_PING_PREFIX)) {
                    // 服务端保活注释帧 ": hb"，忽略
                    continue;
                }
                if (line.startsWith("event:")) {
                    eventName = line.substring(6).trim();
                    continue;
                }
                if (line.startsWith("data:")) {
                    data.append(line.substring(5).trim());
                }
                // id: / retry: 行此处不处理，SSE 消息 id 仅用于断线续读游标，由调用方自行从 data 外获取
            }
            if (!stream.closed) {
                dispatch(eventName, data, onData);
            }
        }
    }

    private static void dispatch(String eventName, StringBuilder data, Consumer<String> onData) {
        if (data.length() == 0) {
            return;
        }
        if ("control".equals(eventName)) {
            // 仅告知当前恢复游标，不是业务事件
            data.setLength(0);
            return;
        }
        if ("error".equals(eventName)) {
            String payload = data.toString();
            data.setLength(0);
            throw new IllegalStateException("Hosted agents event stream failed: " + payload);
        }
        onData.accept(data.toString());
        data.setLength(0);
    }

    /**
     * 订阅事件流并转发为 Spring SseEmitter，便于浏览器 / 前端直接消费。
     * 客户端断开、超时或上游出错时自动关闭上游订阅。
     */
    public SseEmitter streamEventsToEmitter(String sessionId, String cursor, String lastEventId,
            Boolean includeDeltas, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        AtomicBoolean clientGone = new AtomicBoolean(false);

        EventStream stream = streamEvents(
                sessionId,
                cursor,
                lastEventId,
                includeDeltas,
                data -> {
                    if (clientGone.get()) {
                        return;
                    }
                    try {
                        String type = extractEventType(data);
                        SseEmitter.SseEventBuilder builder = type != null
                                ? SseEmitter.event().name(type).data(data)
                                : SseEmitter.event().data(data);
                        emitter.send(builder);
                    } catch (IOException | IllegalStateException e) {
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
            log.warn("Hosted agents SSE connection timed out for session {}", sessionId);
            emitter.complete();
        });
        emitter.onError(e -> {
            log.warn("Hosted agents SSE connection error for session {}", sessionId, e);
            emitter.complete();
        });
        return emitter;
    }

    // ────────────────────────────── Artifacts / Session Files ──────────────────────────────

    /**
     * 列出会话产物（Artifact，智能体通过 save_artifact 登记的交付文件）。
     * GET /v1/artifacts?session_id={sessionId}
     */
    public String listArtifacts(String sessionId, Integer pageSize, String pageToken) {
        Assert.hasText(sessionId, "session_id must not be blank");
        return getJson(paged("/v1/artifacts", pageSize, pageToken, "session_id", sessionId));
    }

    /**
     * 下载产物内容。
     * GET /v1/artifacts/{id}/content
     */
    public byte[] downloadArtifactContent(String artifactId) {
        Assert.hasText(artifactId, "artifactId must not be blank");
        if (!isAvailable()) {
            throw new IllegalStateException("Kimi hosted-agent api key is not configured");
        }
        byte[] body = restClient.get()
                .uri("/v1/artifacts/" + artifactId + "/content")
                .retrieve()
                .body(byte[].class);
        if (body == null) {
            throw new IllegalStateException("Kimi artifact download returned an empty response");
        }
        return body;
    }

    /**
     * 列出会话文件系统（单层，不递归）。prefix 为相对会话文件根目录的路径，例如 "output"。
     * GET /v1/sessions/{id}/filesystem
     */
    public String listSessionFilesystem(String sessionId, String prefix) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        return getJson(paged("/v1/sessions/" + sessionId + "/filesystem", null, null, "prefix", prefix));
    }

    /**
     * 下载会话文件。path 取文件条目的 path 字段。
     * GET /v1/sessions/{id}/filesystem/raw?path={path}
     */
    public ResponseEntity<byte[]> downloadSessionFile(String sessionId, String path) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.hasText(path, "path must not be blank");
        if (!isAvailable()) {
            throw new IllegalStateException("Kimi hosted-agent api key is not configured");
        }
        return restClient.get()
                .uri(uriBuilder -> uriBuilder.path("/v1/sessions/" + sessionId + "/filesystem/raw")
                        .queryParam("path", path).build())
                .retrieve()
                .toEntity(byte[].class);
    }

    // ────────────────────────────── 会话资源（文件绑定） ──────────────────────────────

    /**
     * 向会话追加绑定一个已上传的文件。
     * POST /v1/sessions/{id}/resources
     */
    public String addSessionFileResource(String sessionId, String fileId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.hasText(fileId, "fileId must not be blank");
        return postJson("/v1/sessions/" + sessionId + "/resources",
                Map.of("type", "file", "file_id", fileId));
    }

    /**
     * 解绑会话资源（文件 / 凭据库 / 记忆库）。
     * DELETE /v1/sessions/{id}/resources/{resource_id}
     */
    public String removeSessionResource(String sessionId, String resourceId) {
        Assert.hasText(sessionId, "sessionId must not be blank");
        Assert.hasText(resourceId, "resourceId must not be blank");
        return deleteNoContent("/v1/sessions/" + sessionId + "/resources/" + resourceId);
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
     * 从分页列表响应中提取 items 下所有元素的 id
     */
    public static List<String> extractItemIds(String listJson) {
        List<String> ids = new ArrayList<>();
        JsonNode items = listJson == null ? null : parse(listJson).get("items");
        if (items != null && items.isArray()) {
            for (JsonNode item : items) {
                String id = textOrNull(item, "id");
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    /**
     * 从分页列表响应中提取 next_page_token；没有更多时返回 null
     */
    public static String extractNextPageToken(String listJson) {
        return textOrNull(parse(listJson), "next_page_token");
    }

    /**
     * 从历史事件分页响应中提取 stream_cursor，用于继续订阅实时事件
     */
    public static String extractStreamCursor(String listJson) {
        return textOrNull(parse(listJson), "stream_cursor");
    }

    /**
     * 从事件 JSON 中提取 type 字段
     */
    public static String extractEventType(String eventData) {
        return textOrNull(parse(eventData), "type");
    }

    /**
     * 从 session.status 事件中提取 status（idle / running / stopping / terminated）
     */
    public static String extractSessionStatus(String eventData) {
        JsonNode node = parse(eventData);
        return node == null ? null : textOrNull(node.get("data"), "status");
    }

    /**
     * 从 agent.message 事件中拼接出纯文本
     */
    public static String extractMessageText(String eventData) {
        JsonNode node = parse(eventData);
        JsonNode content = node == null ? null : node.get("data") == null ? null : node.get("data").get("content");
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
    public MoonshotHostedAgentProperties getProperties() {
        return properties;
    }

    // ────────────────────────────── 私有：URI 与 204 响应 ──────────────────────────────

    private static String paged(String base, Integer pageSize, String pageToken, Object... extraParams) {
        StringBuilder sb = new StringBuilder(base);
        char sep = '?';
        if (pageSize != null) {
            sb.append(sep).append("page_size=").append(pageSize);
            sep = '&';
        }
        if (StringUtils.hasText(pageToken)) {
            sb.append(sep).append("page_token=").append(encode(pageToken));
            sep = '&';
        }
        for (int i = 0; i + 1 < extraParams.length; i += 2) {
            Object value = extraParams[i + 1];
            if (value == null || (value instanceof String s && !StringUtils.hasText(s))
                    || Boolean.FALSE.equals(value)) {
                continue;
            }
            sb.append(sep).append(extraParams[i]).append('=').append(encode(value.toString()));
            sep = '&';
        }
        return sb.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String archivedJson(String uri) {
        return "{\"archived\":true,\"uri\":\"" + uri + "\"}";
    }

    private static String deletedJson(String uri) {
        return "{\"deleted\":true,\"uri\":\"" + uri + "\"}";
    }
}
