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
import java.util.Set;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 音频生成（规划 N6）：与 TTS 同端点，{@code model=qwen-audio-3.1-tts-next}，
 * {@code input.text_prompt} + 可选 {@code references[]}；输出不支持 opus。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/audio-generation-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeAudioGenerationService {

    public static final String PATH = DashscopeTtsService.PATH;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Set<String> FORMATS = Set.of("wav", "mp3", "pcm");

    private static final Set<Integer> SAMPLE_RATES = Set.of(8000, 16000, 24000, 44100, 48000);

    private static final int MAX_PROMPT_CHARS = 3000;

    private static final int MAX_REFERENCES = 3;

    private final AliyunRestClientSupport support;

    public DashscopeTtsResponse generate(DashscopeAudioGenerationRequest request) {
        validate(request);
        AliyunConnection connection = support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(),
                DashScopeBaseUrlSupport::normalize);
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request.toBody())
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return DashscopeTtsService.toResponse(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    static void validate(DashscopeAudioGenerationRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (!StringUtils.hasText(request.getTextPrompt())) {
            throw AliyunProviderException.invalid("textPrompt must not be blank");
        }
        if (request.getTextPrompt().length() > MAX_PROMPT_CHARS) {
            throw AliyunProviderException.invalid("textPrompt must not exceed " + MAX_PROMPT_CHARS + " characters");
        }
        if (request.getReferences() != null && request.getReferences().size() > MAX_REFERENCES) {
            throw AliyunProviderException.invalid("references must contain at most " + MAX_REFERENCES + " clips");
        }
        if (request.getReferences() != null) {
            for (DashscopeAudioGenerationRequest.Reference reference : request.getReferences()) {
                if (reference == null) {
                    throw AliyunProviderException.invalid("references must not contain null entries");
                }
                boolean hasUrl = StringUtils.hasText(reference.getAudioUrl());
                boolean hasData = StringUtils.hasText(reference.getAudioData());
                if (hasUrl == hasData) {
                    throw AliyunProviderException.invalid("each reference needs exactly one of audioUrl or audioData");
                }
            }
        }
        if (request.getFormat() != null && !FORMATS.contains(request.getFormat().toLowerCase())) {
            throw AliyunProviderException.invalid("format must be one of wav | mp3 | pcm (opus is not supported)");
        }
        if (request.getSampleRate() != null && !SAMPLE_RATES.contains(request.getSampleRate())) {
            throw AliyunProviderException.invalid("sampleRate must be one of 8000 | 16000 | 24000 | 44100 | 48000");
        }
        if (request.getChannels() != null && request.getChannels() != 1 && request.getChannels() != 2) {
            throw AliyunProviderException.invalid("channels must be 1 or 2");
        }
        if (request.getVolume() != null && (request.getVolume() < 0 || request.getVolume() > 100)) {
            throw AliyunProviderException.invalid("volume must be within [0, 100]");
        }
        if (request.getQuality() != null && (request.getQuality() < 0 || request.getQuality() > 9)) {
            throw AliyunProviderException.invalid("quality must be within [0, 9]");
        }
        if (request.getRate() != null && (request.getRate() < 0.5 || request.getRate() > 2.0)) {
            throw AliyunProviderException.invalid("rate must be within [0.5, 2.0]");
        }
    }
}
