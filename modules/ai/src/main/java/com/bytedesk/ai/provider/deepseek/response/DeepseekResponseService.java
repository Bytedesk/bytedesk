/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.response;

import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.provider.deepseek.DeepseekSseForwarder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek Responses REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/create-response/
 * https://api-docs.deepseek.com/zh-cn/guides/responses_api
 *
 * <pre>
 * POST {base-url}/responses
 * Authorization: Bearer {api-key}
 * Content-Type: application/json
 * </pre>
 * <p>
 * 以 OpenAI Responses API 格式创建模型响应。<b>无状态</b>：服务端不存储响应与会话，
 * 多轮需客户端在 {@code input} 中回传完整历史；{@code store} / {@code previous_response_id} 不支持。
 * 流式时返回语义化 SSE 事件（带 {@code event:} 名与递增 {@code sequence_number}），
 * 以 {@code response.completed / incomplete / failed} 结束，<b>不发送</b> {@code data: [DONE]}；
 * 本服务原样透传每一行。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekResponseService {

    static final String RESPONSES_PATH = "/responses";

    /** 流终止事件名 */
    public static final Set<String> TERMINAL_EVENTS = Set.of(
            "response.completed", "response.incomplete", "response.failed");

    /** 默认 SSE 超时（毫秒），0 表示不超时 */
    public static final long DEFAULT_SSE_TIMEOUT_MILLIS = 0L;

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 同步创建（请求中 {@code stream} 应为 false 或缺省）。
     *
     * @param request 透传请求体，{@code model} 必填
     * @param providerUid 可选
     * @return 上游原始响应（JSON 树，不做映射）
     * @throws IllegalArgumentException model 为空
     * @throws DeepseekApiException 上游非 2xx
     */
    public JsonNode create(DeepseekResponseCreateRequest request, String providerUid) {
        validate(request);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);
        String body = write(request);

        String raw = restClient.post()
                .uri(RESPONSES_PATH)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        return parse(raw);
    }

    /**
     * 流式创建并转发为 {@link SseEmitter}。请求体会被强制设置为 {@code stream=true}。
     * 每条事件保留原始 {@code event:} 名与 {@code data:} 负载；读到终止事件后主动关闭上游；
     * 上游在终止事件前关闭连接视为不完整，emitter 以错误结束。
     *
     * @param request 透传请求体，{@code model} 必填
     * @param providerUid 可选
     * @param timeoutMillis SseEmitter 超时毫秒数，0 表示不超时
     */
    public SseEmitter createStreamToEmitter(DeepseekResponseCreateRequest request, String providerUid,
            long timeoutMillis) {
        validate(request);
        request.setStream(true);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);
        String body = write(request);
        log.debug("DeepSeek responses stream: model={}", request.getModel());
        return DeepseekSseForwarder.toEmitter(restClient, RESPONSES_PATH, body, null,
                DeepseekSseForwarder.TerminalPredicate.named(TERMINAL_EVENTS), timeoutMillis, null);
    }

    /**
     * 校验：仅要求 {@code model} 非空（其余字段透传，由上游校验）。
     */
    static void validate(DeepseekResponseCreateRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.notNull(request.getBody(), "request body must not be null");
        Assert.hasText(request.getModel(), "model must not be blank");
    }

    private String write(DeepseekResponseCreateRequest request) {
        try {
            return objectMapper.writeValueAsString(request.getBody());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize DeepSeek responses request", e);
        }
    }

    private JsonNode parse(String raw) {
        try {
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek responses body: {}", raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek responses body", e);
        }
    }
}
