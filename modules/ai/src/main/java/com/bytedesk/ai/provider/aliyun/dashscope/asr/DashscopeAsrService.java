/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:35:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.asr;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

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
 * Qwen-Audio-ASR（规划 N1）：同步 JSON 或 SSE 流式。
 *
 * <p>流式时上游 {@code X-DashScope-SSE: enable}，按响应 {@code Content-Type} 决定解析方式：
 * {@code text/event-stream} 逐事件透传，否则按单个 JSON 处理。SSE 事件 {@code output.sentence.sentence_end=false}
 * 表示该句尚未结束，后续事件会更新文本，消费端以最后一次为准。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-asr-http-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeAsrService {

    public static final String PATH = "/services/aigc/multimodal-generation/generation";

    public static final long SSE_TIMEOUT_MILLIS = 10 * 60 * 1000L;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    public DashscopeAsrResponse recognize(DashscopeAsrRequest request) {
        validate(request);
        AliyunConnection connection = require(request);
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-DashScope-SSE", "disable")
                    .body(request.toBody())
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

    public AliyunSseSupport.StreamHandle recognizeStream(DashscopeAsrRequest request) {
        return recognizeStream(request, null);
    }

    /** Same as {@link #recognizeStream(DashscopeAsrRequest)} with a pre-registered observer (tests / diagnostics). */
    public AliyunSseSupport.StreamHandle recognizeStream(DashscopeAsrRequest request, Consumer<String> observer) {
        validate(request);
        AliyunConnection connection = require(request);
        String body;
        try {
            body = MAPPER.writeValueAsString(request.toBody());
        } catch (Exception e) {
            throw AliyunProviderException.invalid("could not serialize request: " + e.getMessage());
        }
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-DashScope-SSE", "enable");
        return AliyunSseSupport.start(connection.restClient(), PATH, body, AliyunSseSupport.Variant.DASHSCOPE, headers,
                SSE_TIMEOUT_MILLIS, observer);
    }

    static void validate(DashscopeAsrRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        DashscopeAsrRequest.AudioInput audio = request.getAudio();
        if (audio == null) {
            throw AliyunProviderException.invalid("audio is required");
        }
        boolean hasUrl = StringUtils.hasText(audio.getUrl());
        boolean hasData = StringUtils.hasText(audio.getData());
        if (hasUrl == hasData) {
            throw AliyunProviderException.invalid("exactly one of audio.url or audio.data is required");
        }
        if (!StringUtils.hasText(audio.getFormat())) {
            throw AliyunProviderException.invalid("audio.format must not be blank");
        }
        if (request.getLanguageHints() != null && request.getLanguageHints().size() > 4) {
            throw AliyunProviderException.invalid("languageHints must contain at most 4 values");
        }
        validateContext(request.getContext());
    }

    static void validateContext(List<DashscopeAsrRequest.ContextMessage> context) {
        if (context == null) {
            return;
        }
        int userCount = 0;
        int assistantCount = 0;
        for (DashscopeAsrRequest.ContextMessage message : context) {
            if (message == null || !StringUtils.hasText(message.getRole()) || !StringUtils.hasText(message.getContent())) {
                throw AliyunProviderException.invalid("context entries must have role and content");
            }
            if ("user".equals(message.getRole())) {
                userCount++;
            } else if ("assistant".equals(message.getRole())) {
                assistantCount++;
            } else {
                throw AliyunProviderException.invalid("context role must be user or assistant");
            }
        }
        if (userCount > 5 || assistantCount > 5) {
            throw AliyunProviderException.invalid("context allows at most 5 user and 5 assistant messages");
        }
    }

    static DashscopeAsrResponse toResponse(JsonNode root) {
        DashscopeAsrResponse response = new DashscopeAsrResponse();
        response.setRequestId(root.path("request_id").asText(null));
        JsonNode output = root.path("output");
        response.setText(output.path("text").asText(null));
        response.setSentence(toMap(output.get("sentence")));
        response.setSentences(toMapList(output.get("sentences")));
        response.setUsage(toMap(root.get("usage")));
        return response;
    }

    private static Map<String, Object> toMap(JsonNode node) {
        return node == null || node.isNull() ? null : MAPPER.convertValue(node, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
        });
    }

    private static List<Map<String, Object>> toMapList(JsonNode node) {
        return node == null || node.isNull() ? null
                : MAPPER.convertValue(node, new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, Object>>>() {
                });
    }

    private AliyunConnection require(DashscopeAsrRequest request) {
        return support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(),
                DashScopeBaseUrlSupport::normalize);
    }
}
