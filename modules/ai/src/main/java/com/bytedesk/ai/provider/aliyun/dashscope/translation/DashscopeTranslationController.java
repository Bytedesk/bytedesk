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

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
 * 阿里云百炼 DashScope 翻译接口（E7 / E9）：{@code /api/v1/aliyun/dashscope/...}。
 *
 * <p>文本翻译 {@code stream=true} 时返回 {@code text/event-stream}，每条 data 为上游原始 JSON
 * （qwen-mt-plus 为累积文本，flash/lite 可增量）；若上游在首字节前返回错误，仍以正常 HTTP 错误响应。
 * 图像翻译要求显式 {@code async}：false → 同步返回图片 URL，true → 返回任务；按 ID 查询任务仅管理员。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/dashscope")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun DashScope Translation", description = "Aliyun Bailian DashScope translation APIs")
public class DashscopeTranslationController {

    private final DashscopeTranslationService translationService;

    private final DashscopeImageTranslationService imageTranslationService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/dashscope/translations */
    @Operation(summary = "DashScope Text Translation", description = "Translate text via Qwen-MT (DashScope native). stream=true returns SSE with raw upstream chunks.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope text translation")
    @PostMapping("/translations")
    public Object translate(@RequestBody DashscopeTranslationRequest request) {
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

    /** POST /api/v1/aliyun/dashscope/image-translations (async=false) */
    @Operation(summary = "DashScope Image Translation (sync)", description = "Translate text inside an image; returns the translated image URL (valid 24h). qwen-mt-image requires the async endpoint.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope image translation")
    @PostMapping("/image-translations")
    public ResponseEntity<?> translateImage(@RequestBody DashscopeImageTranslationRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            String imageUrl = imageTranslationService.translateSync(request);
            return ResponseEntity.ok(JsonResult.success(Map.of("imageUrl", imageUrl, "expiresIn", "24h")));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/image-translations/tasks (async=true) */
    @Operation(summary = "DashScope Image Translation (async)", description = "Create an async image translation task; poll the task endpoint (admin only). Task and result are valid 24h.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope image translation task")
    @PostMapping("/image-translations/tasks")
    public ResponseEntity<?> createImageTask(@RequestBody DashscopeImageTranslationRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            if (request != null) {
                request.setAsync(true);
            }
            return ResponseEntity.ok(JsonResult.success(imageTranslationService.translateAsync(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/dashscope/image-translations/tasks/{taskId}?providerUid=  (admin only) */
    @Operation(summary = "DashScope Image Translation Task", description = "Query an async image translation task. Restricted to organization administrators (shared upstream account).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope image translation task")
    @GetMapping("/image-translations/tasks/{taskId}")
    public ResponseEntity<?> getImageTask(
            @PathVariable String taskId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(imageTranslationService.getTask(taskId, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
