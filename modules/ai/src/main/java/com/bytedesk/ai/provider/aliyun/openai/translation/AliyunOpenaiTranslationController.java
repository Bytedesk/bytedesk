/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.translation;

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
 * 阿里云百炼 OpenAI 兼容翻译接口（E8 / E10）：{@code /api/v1/aliyun/openai/translations}、
 * {@code /live-translations}。
 *
 * <p>位于受认证保护的 {@code /api/**} 下，要求 {@code LLM_PROVIDER_READ} 权限，
 * 并默认关闭（{@code spring.ai.aliyun.rest.enabled=false}）。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/openai")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun OpenAI Compatible Translation", description = "Aliyun Bailian OpenAI-compatible translation APIs (text / audio / video)")
public class AliyunOpenaiTranslationController {

    private final AliyunOpenaiTranslationService translationService;

    private final AliyunOpenaiLiveTranslateService liveTranslateService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/openai/translations */
    @Operation(summary = "OpenAI-compatible Text Translation", description = "Translate text via Qwen-MT through /compatible-mode/v1/chat/completions. stream=true returns SSE ending with [DONE].")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "aliyun openai translation")
    @PostMapping("/translations")
    public Object translate(@RequestBody AliyunOpenaiTranslationRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        if (request != null && Boolean.TRUE.equals(request.getStream())) {
            AliyunSseSupport.StreamHandle handle;
            try {
                handle = translationService.translateStream(request);
            } catch (Exception e) {
                return controllerSupport.error(e);
            }
            AliyunSseSupport.awaitConnected(handle);
            ResponseEntity<JsonResult<Object>> streamError = controllerSupport.streamError(handle);
            return streamError != null ? streamError : handle.emitter();
        }
        try {
            return ResponseEntity.ok(JsonResult.success(translationService.translate(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/openai/live-translations (SSE only) */
    @Operation(summary = "Qwen LiveTranslate (audio/video)", description = "Translate audio or video with qwen3-livetranslate-flash via /chat/completions. SSE only; chunks are passed through (text delta or base64 audio).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "aliyun openai live translate")
    @PostMapping("/live-translations")
    public Object liveTranslate(@RequestBody AliyunOpenaiLiveTranslateRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        AliyunSseSupport.StreamHandle handle;
        try {
            handle = liveTranslateService.translate(request);
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
        AliyunSseSupport.awaitConnected(handle);
        ResponseEntity<JsonResult<Object>> streamError = controllerSupport.streamError(handle);
        return streamError != null ? streamError : handle.emitter();
    }
}
