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
package com.bytedesk.ai.provider.aliyun.dashscope.asr;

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
 * 阿里云百炼 DashScope 非实时语音识别接口（规划 N1 / N2 / N5）：{@code /api/v1/aliyun/dashscope/...}。
 *
 * <p>要求 {@code LLM_PROVIDER_READ} 权限；默认关闭（{@code spring.ai.aliyun.rest.enabled=false}）。
 * 异步任务按 ID 查询须通过任务归属校验（同一组织）或管理员门禁。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/dashscope")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun DashScope ASR", description = "Aliyun Bailian DashScope speech recognition APIs")
public class DashscopeAsrController {

    private final DashscopeAsrService asrService;

    private final DashscopeAsrFiletransService filetransService;

    private final DashscopeCaptionerService captionerService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/dashscope/asr */
    @Operation(summary = "Qwen-Audio-ASR", description = "Recognize speech from a public URL or base64 data URI via /services/aigc/multimodal-generation/generation. "
            + "stream=true returns SSE (sentence events; take the last update when sentence_end=false).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope asr")
    @PostMapping("/asr")
    public Object recognize(@RequestBody DashscopeAsrRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        if (request != null && Boolean.TRUE.equals(request.getStream())) {
            AliyunSseSupport.StreamHandle handle;
            try {
                handle = asrService.recognizeStream(request);
            } catch (Exception e) {
                return controllerSupport.error(e);
            }
            AliyunSseSupport.awaitConnected(handle);
            ResponseEntity<JsonResult<Object>> streamError = controllerSupport.streamError(handle);
            return streamError != null ? streamError : handle.emitter();
        }
        try {
            return ResponseEntity.ok(JsonResult.success(asrService.recognize(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/asr/filetrans */
    @Operation(summary = "ASR-Filetrans submit", description = "Submit an async audio/file transcription task (X-DashScope-Async). parameters is always sent ({} when unused).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope asr filetrans")
    @PostMapping("/asr/filetrans")
    public ResponseEntity<?> submitFiletrans(@RequestBody DashscopeAsrFiletransRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(filetransService.submit(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/dashscope/asr/filetrans/tasks/{taskId}?providerUid= */
    @Operation(summary = "ASR-Filetrans task", description = "Query a transcription task. Requires task ownership (same organization) or organization-admin rights; "
            + "allSubtasksSucceeded is false when any file subtask failed.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope asr filetrans task")
    @GetMapping("/asr/filetrans/tasks/{taskId}")
    public ResponseEntity<?> getFiletransTask(
            @PathVariable String taskId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(filetransService.get(taskId, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/audio/captioner */
    @Operation(summary = "Audio captioner submit", description = "Submit an async audio captioning task (sound / speech / background segments).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope audio captioner")
    @PostMapping("/audio/captioner")
    public ResponseEntity<?> submitCaptioner(@RequestBody DashscopeCaptionerRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(captionerService.submit(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/dashscope/audio/captioner/tasks/{taskId}?providerUid= */
    @Operation(summary = "Audio captioner task", description = "Query a captioning task. Requires task ownership (same organization) or organization-admin rights.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope audio captioner task")
    @GetMapping("/audio/captioner/tasks/{taskId}")
    public ResponseEntity<?> getCaptionerTask(
            @PathVariable String taskId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(captionerService.get(taskId, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
