/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.tts;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 语音合成接口
 * https://api-docs.deepseek.com/zh-cn/api/tts/
 *
 * <p>
 * 仅在 {@code bytedesk.debug=true} 时可用。上游音频以流式返回，本接口通过
 * {@link StreamingResponseBody} 逐块透传，<b>不在内存中聚合</b>（单次最长 30 分钟）。
 * 成功时响应体为音频二进制（{@code audio/wav} 或 {@code audio/pcm}）；
 * 参数 / 配置 / 上游错误时返回 {@code JsonResult} 错误体（HTTP 200，code=400/500）。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/tools/tts")
@RequiredArgsConstructor
public class DeepseekTtsRestController {

    private final DeepseekTtsService ttsService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 文本转语音，直接返回音频二进制流
     * POST http://127.0.0.1:9003/deepseek/tools/tts
     *
     * <pre>
     * curl --request POST 'http://127.0.0.1:9003/deepseek/tools/tts' \
     *   --header 'Content-Type: application/json' \
     *   --data '{"text":"Hello from DeepSeek.","voice_id":"stella"}' \
     *   --output speech.wav
     * </pre>
     *
     * <p>
     * {@code voice_id} 为空时默认 {@code stella}；{@code format} 为空时默认 {@code wav}。
     * pcm 为 24 kHz / 16 bit / 单声道裸 PCM，采样率放在响应头 {@code X-Audio-Sample-Rate}。
     * </p>
     *
     * @param request {@code text} 必填（请求体 ≤64 KiB）
     * @param providerUid 可选
     */
    @Operation(summary = "Deepseek TTS", description = "Synthesize speech via DeepSeek /v1/tools/tts and stream the audio bytes (wav/pcm)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "deepseek tts")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> synthesize(@RequestBody DeepseekTtsRequest request,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek TTS service is not available", 500, null));
        }
        if (!ttsService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        DeepseekTtsService.AudioStream audio;
        try {
            audio = ttsService.synthesize(request, providerUid);
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek TTS request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek TTS failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error calling deepseek TTS", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }

        MediaType contentType = audio.getContentType();
        boolean pcm = DeepseekTtsRequest.FORMAT_PCM.equalsIgnoreCase(
                contentType != null ? contentType.getSubtype() : null);
        String extension = pcm ? DeepseekTtsRequest.FORMAT_PCM : DeepseekTtsRequest.FORMAT_WAV;
        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("speech." + extension).build().toString())
                .header("X-Audio-Sample-Rate", Integer.toString(audio.getSampleRate()))
                .body((StreamingResponseBody) output -> copy(audio, output));
    }

    private static void copy(DeepseekTtsService.AudioStream audio, OutputStream output) throws IOException {
        try (InputStream input = audio.getBody()) {
            input.transferTo(output);
        } finally {
            audio.close();
        }
    }
}
