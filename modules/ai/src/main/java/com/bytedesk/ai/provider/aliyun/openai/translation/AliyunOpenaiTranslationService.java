/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 18:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.translation;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.AliyunSseSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationResponse;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiResponseUrlUtils;

/**
 * OpenAI 兼容文本翻译（E8）：{@code POST /compatible-mode/v1/chat/completions}。
 *
 * <p>{@code translation_options} 放顶层（HTTP 形态，不是 SDK 的 extra_body）；响应为
 * {@code choices[0].message.content}，流式以 {@code data: [DONE]} 结束。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-mt-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunOpenaiTranslationService {

    public static final String PATH = "/chat/completions";

    public static final long SSE_TIMEOUT_MILLIS = 5 * 60 * 1000L;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    public DashscopeTranslationResponse translate(AliyunOpenaiTranslationRequest request) {
        validate(request);
        AliyunConnection connection = require(request);
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toBody(request, false))
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toResponse(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    public AliyunSseSupport.StreamHandle translateStream(AliyunOpenaiTranslationRequest request) {
        return translateStream(request, null);
    }

    /** 同上，可预注册事件观察者（测试 / 诊断）。 */
    public AliyunSseSupport.StreamHandle translateStream(AliyunOpenaiTranslationRequest request,
            java.util.function.Consumer<String> observer) {
        validate(request);
        AliyunConnection connection = require(request);
        String body;
        try {
            body = MAPPER.writeValueAsString(toBody(request, true));
        } catch (Exception e) {
            throw AliyunProviderException.invalid("could not serialize request: " + e.getMessage());
        }
        return AliyunSseSupport.start(connection.restClient(), PATH, body, AliyunSseSupport.Variant.OPENAI, null,
                SSE_TIMEOUT_MILLIS, observer);
    }

    private AliyunConnection require(AliyunOpenaiTranslationRequest request) {
        return support.require(AliyunRestClientSupport.PROTOCOL_OPENAI, request.getProviderUid(),
                AliyunOpenaiResponseUrlUtils::normalizeBaseUrl);
    }

    static void validate(AliyunOpenaiTranslationRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (!StringUtils.hasText(request.getText())) {
            throw AliyunProviderException.invalid("text must not be blank");
        }
        if (request.getTranslationOptions() == null
                || !StringUtils.hasText(request.getTranslationOptions().getTargetLang())) {
            throw AliyunProviderException.invalid("translationOptions.targetLang must not be blank");
        }
    }

    static Map<String, Object> toBody(AliyunOpenaiTranslationRequest request, boolean stream) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("messages", List.of(Map.of("role", "user", "content", request.getText())));
        body.put("translation_options", DashscopeTranslationService.toTranslationOptions(request.getTranslationOptions()));
        if (stream) {
            body.put("stream", true);
        }
        return body;
    }

    /** OpenAI 非流式响应：{@code choices[0].message.content}、{@code choices[0].finish_reason}、{@code usage}。 */
    static DashscopeTranslationResponse toResponse(JsonNode root) {
        DashscopeTranslationResponse response = new DashscopeTranslationResponse();
        response.setRequestId(text(root, "request_id"));
        JsonNode choice = root.path("choices").path(0);
        response.setContent(text(choice.path("message"), "content"));
        response.setFinishReason(text(choice, "finish_reason"));
        JsonNode usage = root.get("usage");
        if (usage != null && usage.isObject()) {
            response.setUsage(MAPPER.convertValue(usage,
                    new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
                    }));
        }
        return response;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
