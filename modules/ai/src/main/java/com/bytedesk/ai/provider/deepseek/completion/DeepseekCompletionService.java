/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:55:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.completion;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.bytedesk.ai.provider.deepseek.DeepseekSseForwarder;
import com.bytedesk.ai.provider.deepseek.DeepseekSseForwarder.SseEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek FIM（Fill In the Middle）补全 REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/create-completion/
 *
 * <pre>
 * POST {base-url}/beta/completions
 * Authorization: Bearer {api-key}
 * Content-Type: application/json
 * </pre>
 * <p>
 * 与 Chat Completions 不同，这里服务地址带 {@code /beta} 前缀，且响应为 {@code text_completion} 对象
 * （{@code choices[].text}）。流式为纯 {@code data:} 帧（无 {@code event:} 名），以 {@code data: [DONE]} 结尾；
 * 与 Responses / Messages 不同，<b>这里官方会发送</b> {@code [DONE]}，本服务原样透传并在其后关闭上游。
 * 最后一个内容块携带 {@code usage}（若请求 {@code stream_options.include_usage=true}）。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekCompletionService {

    static final String COMPLETIONS_PATH = "/beta/completions";

    /** 官方 SSE 结束标记 */
    static final String DONE_MARKER = "[DONE]";

    /** 官方：stop 最多 16 个 */
    public static final int MAX_STOP = 16;

    /** 默认 SSE 超时（毫秒），0 表示不超时 */
    public static final long DEFAULT_SSE_TIMEOUT_MILLIS = 0L;

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 同步补全（请求中 {@code stream} 应为 false 或缺省）。
     *
     * @param request 补全请求，{@code model} 与 {@code prompt} 必填
     * @param providerUid 可选
     * @throws IllegalArgumentException 参数不满足官方约束（如 echo 与 suffix / logprobs 同用）
     * @throws DeepseekApiException 上游非 2xx
     */
    public DeepseekCompletionResponse complete(DeepseekCompletionRequest request, String providerUid) {
        validate(request);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        String raw = restClientFactory.create(credentials)
                .post()
                .uri(COMPLETIONS_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .body(write(request))
                .retrieve()
                .body(String.class);
        return parse(raw);
    }

    /**
     * 流式补全并转发为 {@link SseEmitter}。请求体会被强制设置为 {@code stream=true}。
     * 每条上游 {@code data:} 帧原样写出（无 {@code event:} 名）；读到 {@code data: [DONE]} 后关闭上游并完成 emitter。
     *
     * @param timeoutMillis SseEmitter 超时毫秒数，0 表示不超时
     */
    public SseEmitter completeStreamToEmitter(DeepseekCompletionRequest request, String providerUid,
            long timeoutMillis) {
        request.setStream(true);
        validate(request);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        String body = write(request);
        log.debug("DeepSeek completion stream: model={}", request.getModel());
        return DeepseekSseForwarder.toEmitter(restClientFactory.create(credentials), COMPLETIONS_PATH, body, null,
                DeepseekCompletionService::isDone, timeoutMillis, null);
    }

    /**
     * 终止判定：data 为字面量 [DONE]。
     */
    static boolean isDone(SseEvent event) {
        return event.getData() != null && DONE_MARKER.equals(event.getData().trim());
    }

    /**
     * 按官方文档约束校验。
     * https://api-docs.deepseek.com/zh-cn/api/create-completion/
     */
    static void validate(DeepseekCompletionRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getModel(), "model must not be blank");
        Assert.notNull(request.getPrompt(), "prompt must not be null");
        if (request.getLogprobs() != null) {
            Assert.isTrue(request.getLogprobs() >= 0 && request.getLogprobs() <= DeepseekCompletionRequest.MAX_LOGPROBS,
                    "logprobs must be between 0 and 20");
        }
        if (request.getMaxTokens() != null) {
            Assert.isTrue(request.getMaxTokens() >= 0, "max_tokens must be >= 0");
        }
        // 官方：echo 不能与 suffix 或 logprobs 一起使用
        if (Boolean.TRUE.equals(request.getEcho())) {
            Assert.isTrue(!StringUtils.hasText(request.getSuffix()), "echo cannot be used together with suffix");
            Assert.isTrue(request.getLogprobs() == null, "echo cannot be used together with logprobs");
        }
        if (request.getStop() != null) {
            List<String> stop = request.stopList();
            Assert.isTrue(stop.size() <= MAX_STOP, "stop must contain at most 16 items");
            for (String s : stop) {
                // 官方仅要求"不能为空"；纯空白（如 "\n\n"，FIM 常用的空行停止符）是合法值，不能用 hasText
                Assert.notNull(s, "stop sequences must not contain null");
                Assert.isTrue(!s.isEmpty(), "stop sequences must not be empty");
            }
        }
        if (request.getStreamOptions() != null && !request.isStreamEnabled()) {
            // 由 Service 在流式路径强制 stream=true；同步请求携带 stream_options 会被上游 400，这里提前拦截
            throw new IllegalArgumentException("stream_options requires stream=true");
        }
        if (request.getTemperature() != null) {
            Assert.isTrue(request.getTemperature() >= 0 && request.getTemperature() <= 2,
                    "temperature must be between 0 and 2");
        }
        if (request.getTopP() != null) {
            Assert.isTrue(request.getTopP() > 0 && request.getTopP() <= 1, "top_p must be > 0 and <= 1");
        }
    }

    private String write(DeepseekCompletionRequest request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize DeepSeek completion request", e);
        }
    }

    private DeepseekCompletionResponse parse(String raw) {
        try {
            return objectMapper.readValue(raw, DeepseekCompletionResponse.class);
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek completion response: {}", raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek completion response", e);
        }
    }
}
