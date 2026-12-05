/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:50:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.tts;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.llm_provider.LlmProviderPermissions;
import com.bytedesk.ai.provider.aliyun.AliyunControllerSupport;
import com.bytedesk.ai.provider.aliyun.AliyunSseSupport;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 阿里云百炼 DashScope 语音合成 / 音频生成接口（规划 N3 / N4 / N6）：{@code /api/v1/aliyun/dashscope/...}。
 *
 * <p>要求 {@code LLM_PROVIDER_READ} 权限；默认关闭（{@code spring.ai.aliyun.rest.enabled=false}）。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/dashscope")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun DashScope TTS", description = "Aliyun Bailian DashScope speech synthesis and audio generation APIs")
public class DashscopeTtsController {

    private final DashscopeTtsService ttsService;

    private final DashscopeAudioGenerationService audioGenerationService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/dashscope/tts */
    @Operation(summary = "TTS (Qwen-Audio-TTS / CosyVoice)", description = "Synthesize speech via /services/audio/tts/SpeechSynthesizer; all parameters live inside input. "
            + "stream=true returns SSE sentence events; sentence-synthesis carries base64 audio chunks that are passed through untouched.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope tts")
    @PostMapping("/tts")
    public Object synthesize(@RequestBody DashscopeTtsRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        if (request != null && Boolean.TRUE.equals(request.getStream())) {
            AliyunSseSupport.StreamHandle handle;
            try {
                handle = ttsService.synthesizeStream(request);
            } catch (Exception e) {
                return controllerSupport.error(e);
            }
            AliyunSseSupport.awaitConnected(handle);
            ResponseEntity<JsonResult<Object>> streamError = controllerSupport.streamError(handle);
            return streamError != null ? streamError : handle.emitter();
        }
        try {
            return ResponseEntity.ok(JsonResult.success(ttsService.synthesize(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/audio/generations */
    @Operation(summary = "Audio generation (qwen-audio-3.1-tts-next)", description = "Generate audio from a text prompt with optional reference clips. Output formats: wav | mp3 | pcm.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope audio generation")
    @PostMapping("/audio/generations")
    public ResponseEntity<?> generate(@RequestBody DashscopeAudioGenerationRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(audioGenerationService.generate(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
