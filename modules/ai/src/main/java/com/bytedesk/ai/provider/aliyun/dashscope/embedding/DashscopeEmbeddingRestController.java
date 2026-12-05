/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.embedding;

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
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 阿里云百炼 DashScope 原生向量接口（E1 / E3 / E4）：{@code /api/v1/aliyun/dashscope/...}。
 *
 * <p>默认关闭（{@code spring.ai.aliyun.rest.enabled=false}）；要求 {@code LLM_PROVIDER_READ} 权限，
 * provider 租户校验在 Service 层完成。按 ID 查询任务仅管理员可用（规划 D11）。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/dashscope")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun DashScope Embeddings", description = "Aliyun Bailian DashScope native embedding APIs")
public class DashscopeEmbeddingRestController {

    private final DashscopeTextEmbeddingService textEmbeddingService;

    private final DashscopeTextEmbeddingBatchService batchService;

    private final DashscopeMultimodalEmbeddingService multimodalEmbeddingService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/dashscope/embeddings */
    @Operation(summary = "DashScope Text Embedding", description = "Create text embeddings via DashScope native API (supports output_type=sparse / dense&sparse)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope text embedding")
    @PostMapping("/embeddings")
    public ResponseEntity<?> embed(@RequestBody DashscopeTextEmbeddingRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(textEmbeddingService.embed(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/embeddings/tasks */
    @Operation(summary = "DashScope Text Embedding Batch", description = "Create an async batch embedding task (X-DashScope-Async). Result url is valid for 24h.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope text embedding batch")
    @PostMapping("/embeddings/tasks")
    public ResponseEntity<?> createBatch(@RequestBody DashscopeTextEmbeddingBatchRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(batchService.create(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/dashscope/embeddings/tasks/{taskId}?providerUid=  (admin only) */
    @Operation(summary = "DashScope Text Embedding Batch Task", description = "Query a batch embedding task. Restricted to organization administrators (shared upstream account).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope text embedding batch task")
    @GetMapping("/embeddings/tasks/{taskId}")
    public ResponseEntity<?> getBatchTask(
            @PathVariable String taskId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(batchService.get(taskId, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/multimodal-embeddings */
    @Operation(summary = "DashScope Multimodal Embedding", description = "Create multimodal (text/image/video) embeddings via DashScope native API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope multimodal embedding")
    @PostMapping("/multimodal-embeddings")
    public ResponseEntity<?> multimodal(@RequestBody DashscopeMultimodalEmbeddingRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(multimodalEmbeddingService.embed(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
