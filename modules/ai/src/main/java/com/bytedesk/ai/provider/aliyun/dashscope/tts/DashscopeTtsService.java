/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.tts;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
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
 * 语音合成（规划 N3 / N4）：Qwen-Audio-TTS 与 CosyVoice 同端点，按 {@code model} 区分。
 *
 * <p>流式：{@code X-DashScope-SSE: enable}，事件 {@code sentence-begin / sentence-synthesis / sentence-end}
 * 原样透传；{@code sentence-synthesis} 的 {@code output.audio.data} 为 base64 音频块，不聚合；
 * {@code output.finish_reason=stop} 结束，usage 以最后一个事件为准（不相加）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-tts-http-api
 * https://docs.bailian.console.aliyun.com/zh/model-studio/cosyvoice-tts-http-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeTtsService {

    public static final String PATH = "/services/audio/tts/SpeechSynthesizer";

    public static final long SSE_TIMEOUT_MILLIS = 10 * 60 * 1000L;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Set<String> FORMATS = Set.of("mp3", "pcm", "wav", "opus");

    private static final Set<Integer> OPUS_SAMPLE_RATES = Set.of(8000, 12000, 16000, 24000, 48000);

    private final AliyunRestClientSupport support;

    public DashscopeTtsResponse synthesize(DashscopeTtsRequest request) {
        validate(request);
        AliyunConnection connection = require(request);
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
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

    public AliyunSseSupport.StreamHandle synthesizeStream(DashscopeTtsRequest request) {
        return synthesizeStream(request, null);
    }

    /** Same as {@link #synthesizeStream(DashscopeTtsRequest)} with a pre-registered observer. */
    public AliyunSseSupport.StreamHandle synthesizeStream(DashscopeTtsRequest request, Consumer<String> observer) {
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

    static void validate(DashscopeTtsRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (!StringUtils.hasText(request.getText())) {
            throw AliyunProviderException.invalid("text must not be blank");
        }
        if (!StringUtils.hasText(request.getVoice())) {
            throw AliyunProviderException.invalid("voice must not be blank");
        }
        if (request.getFormat() != null && !FORMATS.contains(request.getFormat().toLowerCase())) {
            throw AliyunProviderException.invalid("format must be one of mp3 | pcm | wav | opus");
        }
        if (request.getSampleRate() != null && "opus".equalsIgnoreCase(request.getFormat())
                && !OPUS_SAMPLE_RATES.contains(request.getSampleRate())) {
            throw AliyunProviderException.invalid("opus sampleRate must be one of 8000 | 12000 | 16000 | 24000 | 48000");
        }
        if (request.getBitRate() != null && (request.getBitRate() < 6 || request.getBitRate() > 510)) {
            throw AliyunProviderException.invalid("bitRate must be within [6, 510]");
        }
        if (request.getVolume() != null && (request.getVolume() < 0 || request.getVolume() > 100)) {
            throw AliyunProviderException.invalid("volume must be within [0, 100]");
        }
        if (request.getRate() != null && (request.getRate() < 0.5 || request.getRate() > 2.0)) {
            throw AliyunProviderException.invalid("rate must be within [0.5, 2.0]");
        }
        if (request.getPitch() != null && (request.getPitch() < 0.5 || request.getPitch() > 2.0)) {
            throw AliyunProviderException.invalid("pitch must be within [0.5, 2.0]");
        }
        if (request.getSeed() != null && (request.getSeed() < 0 || request.getSeed() > 65535)) {
            throw AliyunProviderException.invalid("seed must be within [0, 65535]");
        }
        if (request.getBitRate() != null && !"opus".equalsIgnoreCase(request.getFormat())) {
            throw AliyunProviderException.invalid("bitRate is only valid with format=opus");
        }
        if (request.getLanguageHints() != null && request.getLanguageHints().size() > 1) {
            throw AliyunProviderException.invalid("languageHints accepts a single value; only the first takes effect");
        }
    }

    static DashscopeTtsResponse toResponse(JsonNode root) {
        DashscopeTtsResponse response = new DashscopeTtsResponse();
        response.setRequestId(root.path("request_id").asText(null));
        JsonNode output = root.path("output");
        response.setFinishReason(output.path("finish_reason").asText(null));
        JsonNode audio = output.path("audio");
        response.setUrl(audio.path("url").asText(null));
        response.setAudioId(audio.path("id").asText(null));
        response.setExpiresAt(audio.path("expires_at").isNumber() ? audio.path("expires_at").asLong() : null);
        response.setDuration(audio.path("duration").isNumber() ? audio.path("duration").asDouble() : null);
        JsonNode usage = root.get("usage");
        if (usage != null && usage.isObject()) {
            response.setUsage(MAPPER.convertValue(usage, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
            }));
        }
        return response;
    }

    private AliyunConnection require(DashscopeTtsRequest request) {
        return support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(),
                DashScopeBaseUrlSupport::normalize);
    }
}
