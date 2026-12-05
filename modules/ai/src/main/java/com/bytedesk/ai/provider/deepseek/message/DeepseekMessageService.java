/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.message;

import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpHeaders;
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
 * DeepSeek Messages REST 服务（Anthropic Messages API 格式）
 * https://api-docs.deepseek.com/zh-cn/api/create-message/
 * https://api-docs.deepseek.com/zh-cn/guides/anthropic_api
 *
 * <pre>
 * POST {base-url}/anthropic/v1/messages
 * Authorization: Bearer {api-key}      （或 x-api-key，二选一，Authorization 优先）
 * anthropic-version: ...              （上游忽略，可选透传）
 * anthropic-beta: ...                 （file 图片需 files-api-2025-04-14，可选透传）
 * Content-Type: application/json
 * </pre>
 * <p>
 * 流式为 {@code message_start → content_block_* → message_delta → message_stop}，
 * 期间可能穿插 {@code ping} 事件与保活注释，<b>不发送</b> {@code data: [DONE]}。
 * 等待生成开始超时时，服务端可能发送一个<b>无名</b> {@code data:{"error":{"message":...}}} 帧
 * （无 {@code event:} 名、无顶层 {@code type}）后关闭连接——本服务把这种帧视为错误并以错误结束 emitter，
 * 而不是当成普通事件透传后静默完成。在收到 {@code message_stop} 前连接关闭同样视为不完整。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekMessageService {

    static final String MESSAGES_PATH = "/anthropic/v1/messages";

    /** 流终止事件名 */
    public static final Set<String> TERMINAL_EVENTS = Set.of("message_stop");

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
     * @param request 透传请求体，{@code model} 与 {@code messages} 必填
     * @param anthropicVersion 可选，透传 {@code anthropic-version}
     * @param anthropicBeta    可选，透传 {@code anthropic-beta}
     * @param providerUid      可选
     * @return 上游原始响应（JSON 树）
     * @throws IllegalArgumentException 参数缺失
     * @throws DeepseekApiException 上游非 2xx（Anthropic 格式错误体已解析）
     */
    public JsonNode create(DeepseekMessageRequest request, String anthropicVersion, String anthropicBeta,
            String providerUid) {
        validate(request);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);
        var spec = restClient.post()
                .uri(MESSAGES_PATH)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .headers(headers -> applyAnthropicHeaders(headers, anthropicVersion, anthropicBeta))
                .body(write(request));
        return parse(spec.retrieve().body(String.class));
    }

    /**
     * 流式创建并转发为 {@link SseEmitter}。请求体会被强制设置为 {@code stream=true}。
     *
     * @param anthropicVersion 可选，透传 {@code anthropic-version}
     * @param anthropicBeta    可选，透传 {@code anthropic-beta}
     * @param timeoutMillis SseEmitter 超时毫秒数，0 表示不超时
     */
    public SseEmitter createStreamToEmitter(DeepseekMessageRequest request, String anthropicVersion,
            String anthropicBeta, String providerUid, long timeoutMillis) {
        validate(request);
        request.setStream(true);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);
        String body = write(request);
        log.debug("DeepSeek messages stream: model={}", request.getModel());

        return DeepseekSseForwarder.toEmitter(restClient, MESSAGES_PATH, body,
                anthropicHeaders(anthropicVersion, anthropicBeta),
                // 正常终止：message_stop；异常终止：Messages 特有的无名 error 帧（等待生成超时等）
                // 用 lambda 而非 SseEvent::isUnnamedError：方法引用经 Predicate 描述符传入未标注参数，
                // 接收者无法保证 @NonNull，触发 null type safety 告警
                DeepseekSseForwarder.TerminalPredicate.named(TERMINAL_EVENTS, event -> event.isUnnamedError()),
                timeoutMillis,
                null);
    }

    /**
     * 校验：要求 {@code model} 非空且 {@code messages} 为非空数组（其余字段透传，由上游校验）。
     */
    static void validate(DeepseekMessageRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.notNull(request.getBody(), "request body must not be null");
        Assert.hasText(request.getModel(), "model must not be blank");
        JsonNode messages = request.getBody().get("messages");
        Assert.isTrue(messages != null && messages.isArray() && messages.size() > 0,
                "messages must be a non-empty array");
    }

    static Map<String, String> anthropicHeaders(String version, String beta) {
        java.util.Map<String, String> headers = new java.util.LinkedHashMap<>();
        if (StringUtils.hasText(version)) {
            headers.put("anthropic-version", version);
        }
        if (StringUtils.hasText(beta)) {
            headers.put("anthropic-beta", beta);
        }
        return headers;
    }

    private static void applyAnthropicHeaders(HttpHeaders headers, String version, String beta) {
        if (StringUtils.hasText(version)) {
            headers.set("anthropic-version", version);
        }
        if (StringUtils.hasText(beta)) {
            headers.set("anthropic-beta", beta);
        }
    }

    private String write(DeepseekMessageRequest request) {
        try {
            return objectMapper.writeValueAsString(request.getBody());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize DeepSeek messages request", e);
        }
    }

    private JsonNode parse(String raw) {
        try {
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek messages body: {}", raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek messages body", e);
        }
    }
}
