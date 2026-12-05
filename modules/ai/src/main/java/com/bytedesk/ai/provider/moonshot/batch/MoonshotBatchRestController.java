/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.batch;

import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Kimi 批处理任务接口
 * https://platform.kimi.com/docs/api/batch-create
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/moonshot/batch")
@RequiredArgsConstructor
public class MoonshotBatchRestController {

    private final MoonshotBatchService service;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 创建批处理任务
     * POST http://127.0.0.1:9003/moonshot/batch
     *
     * <pre>
     * {"input_file_id":"file_xxx","endpoint":"/v1/chat/completions","completion_window":"24h"}
     * </pre>
     */
    @Operation(summary = "Create Moonshot batch", description = "Create a batch job via Kimi /v1/batches")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "create moonshot batch")
    @PostMapping
    public ResponseEntity<JsonResult<MoonshotBatch>> create(@RequestBody MoonshotBatchCreateRequest request) {
        return execute(() -> service.create(request));
    }

    /**
     * 列出批处理任务
     * GET http://127.0.0.1:9003/moonshot/batch?after=batch_xxx&limit=20
     */
    @Operation(summary = "List Moonshot batches", description = "List batch jobs via Kimi /v1/batches")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list moonshot batches")
    @GetMapping
    public ResponseEntity<JsonResult<MoonshotBatchListResponse>> list(
            @RequestParam(required = false) String after, @RequestParam(required = false) Integer limit) {
        return execute(() -> service.list(after, limit));
    }

    /**
     * 获取批处理任务详情
     * GET http://127.0.0.1:9003/moonshot/batch/{batchId}
     */
    @Operation(summary = "Retrieve Moonshot batch", description = "Retrieve a batch job via Kimi /v1/batches/{batch_id}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "retrieve moonshot batch")
    @GetMapping("/{batchId}")
    public ResponseEntity<JsonResult<MoonshotBatch>> retrieve(@PathVariable String batchId) {
        return execute(() -> service.retrieve(batchId));
    }

    /**
     * 取消批处理任务
     * POST http://127.0.0.1:9003/moonshot/batch/{batchId}/cancel
     */
    @Operation(summary = "Cancel Moonshot batch", description = "Cancel a batch job via Kimi /v1/batches/{batch_id}/cancel")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "cancel moonshot batch")
    @PostMapping("/{batchId}/cancel")
    public ResponseEntity<JsonResult<MoonshotBatch>> cancel(@PathVariable String batchId) {
        return execute(() -> service.cancel(batchId));
    }

    private <T> ResponseEntity<JsonResult<T>> execute(Supplier<T> operation) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Moonshot batch service is not available", 500, null));
        }
        if (!service.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Moonshot api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(operation.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Moonshot batch request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Moonshot batch request failed", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
