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
package com.bytedesk.ai.provider.aliyun.dashscope.rerank;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
 * 阿里云百炼 DashScope 原生重排接口（E5）：{@code /api/v1/aliyun/dashscope/reranks}。
 */
@RestController
@RequestMapping("/api/v1/aliyun/dashscope")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun DashScope Rerank", description = "Aliyun Bailian DashScope native rerank API")
public class DashscopeRerankController {

    private final DashscopeRerankService rerankService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/dashscope/reranks */
    @Operation(summary = "DashScope Rerank", description = "Rerank documents via DashScope native API (supports multimodal rerank with qwen3-vl-rerank)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope rerank")
    @PostMapping("/reranks")
    public ResponseEntity<?> rerank(@RequestBody DashscopeRerankRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(rerankService.rerank(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
