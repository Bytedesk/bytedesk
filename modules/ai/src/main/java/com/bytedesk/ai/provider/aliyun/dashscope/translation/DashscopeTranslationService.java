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
package com.bytedesk.ai.provider.aliyun.dashscope.translation;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.AliyunSseSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DashScope 原生文本翻译（E7）：{@code POST /api/v1/services/aigc/text-generation/generation}。
 *
 * <p>非流式响应为 {@code output.choices[0].message.content} + {@code usage}；流式需 {@code X-DashScope-SSE: enable}，
 * 每条 data 为完整 JSON，以 EOF 结束（无 {@code [DONE]}）。{@code qwen-mt-plus} 流式返回累积全文，
 * flash/lite 可增量返回——本服务只透传，不做拼接（规划 D4）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-mt-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeTranslationService {

    public static final String PATH = "/services/aigc/text-generation/generation";

    /** 默认 SSE 超时：5 分钟，超时后关闭上游。 */
    public static final long SSE_TIMEOUT_MILLIS = 5 * 60 * 1000L;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    public DashscopeTranslationResponse translate(DashscopeTranslationRequest request) {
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

    /**
     * 流式翻译：返回 {@link AliyunSseSupport.StreamHandle}，Controller 先 {@code awaitConnected} 再交出 emitter。
     */
    public AliyunSseSupport.StreamHandle translateStream(DashscopeTranslationRequest request) {
        return translateStream(request, null);
    }

    /** 同上，可预注册事件观察者（测试 / 诊断）。 */
    public AliyunSseSupport.StreamHandle translateStream(DashscopeTranslationRequest request,
            java.util.function.Consumer<String> observer) {
        validate(request);
        AliyunConnection connection = require(request);
        String body;
        try {
            body = MAPPER.writeValueAsString(toBody(request, true));
        } catch (Exception e) {
            throw AliyunProviderException.invalid("could not serialize request: " + e.getMessage());
        }
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-DashScope-SSE", "enable");
        return AliyunSseSupport.start(connection.restClient(), PATH, body, AliyunSseSupport.Variant.DASHSCOPE,
                headers, SSE_TIMEOUT_MILLIS, observer);
    }

    // ==================== 内部 ====================

    private AliyunConnection require(DashscopeTranslationRequest request) {
        return support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(),
                DashScopeBaseUrlSupport::normalize);
    }

    static void validate(DashscopeTranslationRequest request) {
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

    static Map<String, Object> toBody(DashscopeTranslationRequest request, boolean stream) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("input", Map.of("messages", java.util.List.of(Map.of("role", "user", "content", request.getText()))));
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("translation_options", toTranslationOptions(request.getTranslationOptions()));
        if (stream) {
            parameters.put("stream", true);
            if (Boolean.TRUE.equals(request.getIncrementalOutput())) {
                parameters.put("incremental_output", true);
            }
        }
        body.put("parameters", parameters);
        return body;
    }

    public static Map<String, Object> toTranslationOptions(DashscopeTranslationOptions options) {
        Map<String, Object> map = new LinkedHashMap<>();
        putIfText(map, "source_lang", options.getSourceLang());
        map.put("target_lang", options.getTargetLang());
        if (options.getTerms() != null && !options.getTerms().isEmpty()) {
            map.put("terms", options.getTerms());
        }
        if (options.getTmList() != null && !options.getTmList().isEmpty()) {
            map.put("tm_list", options.getTmList());
        }
        putIfText(map, "domains", options.getDomains());
        return map;
    }

    /** 非流式响应：{@code output.choices[0].message.content}、{@code usage.{input,output,total}_tokens}。 */
    public static DashscopeTranslationResponse toResponse(JsonNode root) {
        DashscopeTranslationResponse response = new DashscopeTranslationResponse();
        response.setRequestId(text(root, "request_id"));
        JsonNode choice = root.path("output").path("choices").path(0);
        response.setContent(text(choice.path("message"), "content"));
        response.setFinishReason(text(choice, "finish_reason"));
        JsonNode usage = root.path("output").path("usage");
        if (usage.isMissingNode()) {
            usage = root.get("usage");
        }
        if (usage != null && usage.isObject()) {
            response.setUsage(MAPPER.convertValue(usage, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
            }));
        }
        return response;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static void putIfText(Map<String, Object> map, String key, String value) {
        if (StringUtils.hasText(value)) {
            map.put(key, value);
        }
    }
}
