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
package com.bytedesk.ai.provider.aliyun.openai.rerank;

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
 * 阿里云百炼 OpenAI 兼容 Rerank 接口（E6）：{@code POST /api/v1/aliyun/openai/reranks}。
 *
 * <p>位于受认证保护的 {@code /api/**} 下，要求 {@code LLM_PROVIDER_READ} 权限，
 * 并默认关闭（{@code spring.ai.aliyun.rest.enabled=false}）。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/openai")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun OpenAI Compatible Rerank", description = "Aliyun Bailian OpenAI-compatible rerank API")
public class AliyunOpenaiRerankController {

    private final AliyunOpenaiRerankService rerankService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/openai/reranks */
    @Operation(summary = "OpenAI-compatible Rerank", description = "Rerank documents via /compatible-api/v1/reranks (text rerank models only)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "aliyun openai rerank")
    @PostMapping("/reranks")
    public ResponseEntity<?> rerank(@RequestBody AliyunOpenaiRerankRequest request) {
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
