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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.AliyunSseSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.translation.DashscopeTranslationService;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiResponseUrlUtils;

/**
 * Qwen-LiveTranslate 全模态翻译（E10）：{@code POST /compatible-mode/v1/chat/completions}，<b>仅流式</b>。
 *
 * <p>请求体：{@code messages[0].content[]} 为 {@code input_audio} 或 {@code video_url} 元素，
 * {@code stream=true} 必填，{@code translation_options.target_lang} 必填；{@code modalities} 含 audio 时
 * 需 {@code audio.{voice, format=wav}}。响应 chunk 中 {@code choices[0].delta.content} 为文本、
 * {@code delta.audio.data} 为 base64 音频，本服务原样透传，不聚合（规划 D4 / D12）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen3-livetranslate-flash-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunOpenaiLiveTranslateService {

    public static final String PATH = "/chat/completions";

    public static final long SSE_TIMEOUT_MILLIS = 10 * 60 * 1000L;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    public AliyunSseSupport.StreamHandle translate(AliyunOpenaiLiveTranslateRequest request) {
        return translate(request, null);
    }

    /** 同上，可预注册事件观察者（测试 / 诊断）。 */
    public AliyunSseSupport.StreamHandle translate(AliyunOpenaiLiveTranslateRequest request,
            java.util.function.Consumer<String> observer) {
        validate(request);
        AliyunConnection connection = support.require(AliyunRestClientSupport.PROTOCOL_OPENAI, request.getProviderUid(),
                AliyunOpenaiResponseUrlUtils::normalizeBaseUrl);
        String body;
        try {
            body = MAPPER.writeValueAsString(toBody(request));
        } catch (Exception e) {
            throw AliyunProviderException.invalid("could not serialize request: " + e.getMessage());
        }
        return AliyunSseSupport.start(connection.restClient(), PATH, body, AliyunSseSupport.Variant.OPENAI, null,
                SSE_TIMEOUT_MILLIS, observer);
    }

    static void validate(AliyunOpenaiLiveTranslateRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        boolean hasAudio = request.getInputAudio() != null && StringUtils.hasText(request.getInputAudio().getData());
        boolean hasVideo = StringUtils.hasText(request.getInputVideo());
        if (hasAudio == hasVideo) {
            throw AliyunProviderException.invalid("exactly one of inputAudio or inputVideo is required");
        }
        if (request.getInputAudio() != null && !StringUtils.hasText(request.getInputAudio().getFormat())) {
            throw AliyunProviderException.invalid("inputAudio.format must not be blank");
        }
        if (request.getTranslationOptions() == null
                || !StringUtils.hasText(request.getTranslationOptions().getTargetLang())) {
            throw AliyunProviderException.invalid("translationOptions.targetLang must not be blank");
        }
        List<String> modalities = request.getModalities();
        if (modalities != null) {
            if (modalities.isEmpty() || !(modalities.contains("text") || modalities.contains("audio"))) {
                throw AliyunProviderException.invalid("modalities must contain text and/or audio");
            }
            if (modalities.contains("audio")) {
                if (request.getOutputAudio() == null || !StringUtils.hasText(request.getOutputAudio().getVoice())) {
                    throw AliyunProviderException.invalid("outputAudio.voice is required when modalities includes audio");
                }
                if (!"wav".equalsIgnoreCase(request.getOutputAudio().getFormat())) {
                    throw AliyunProviderException.invalid("outputAudio.format only supports wav");
                }
            }
        }
        if (request.getSpeechRate() != null && (request.getSpeechRate() < 0.5 || request.getSpeechRate() > 2.0)) {
            throw AliyunProviderException.invalid("speechRate must be within [0.5, 2.0]");
        }
    }

    static Map<String, Object> toBody(AliyunOpenaiLiveTranslateRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        List<Map<String, Object>> content = new ArrayList<>();
        if (request.getInputAudio() != null) {
            Map<String, Object> audio = new LinkedHashMap<>();
            audio.put("data", request.getInputAudio().getData());
            audio.put("format", request.getInputAudio().getFormat());
            content.add(Map.of("type", "input_audio", "input_audio", audio));
        } else {
            content.add(Map.of("type", "video_url", "video_url", Map.of("url", request.getInputVideo())));
        }
        body.put("messages", List.of(Map.of("role", "user", "content", content)));
        body.put("stream", true);
        body.put("translation_options", DashscopeTranslationService.toTranslationOptions(request.getTranslationOptions()));
        if (request.getModalities() != null) {
            body.put("modalities", request.getModalities());
        }
        if (request.getOutputAudio() != null) {
            Map<String, Object> audio = new LinkedHashMap<>();
            if (StringUtils.hasText(request.getOutputAudio().getVoice())) {
                audio.put("voice", request.getOutputAudio().getVoice());
            }
            audio.put("format", StringUtils.hasText(request.getOutputAudio().getFormat())
                    ? request.getOutputAudio().getFormat() : "wav");
            body.put("audio", audio);
        }
        if (request.getSpeechRate() != null) {
            body.put("speech_rate", request.getSpeechRate());
        }
        if (request.getMaxTokens() != null) {
            body.put("max_tokens", request.getMaxTokens());
        }
        if (Boolean.TRUE.equals(request.getIncludeUsage())) {
            body.put("stream_options", Map.of("include_usage", true));
        }
        return body;
    }
}
