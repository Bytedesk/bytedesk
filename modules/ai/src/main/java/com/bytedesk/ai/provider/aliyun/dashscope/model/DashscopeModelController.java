/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.model;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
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
 * 阿里云百炼模型管理（E14–E18）：{@code /api/v1/aliyun/dashscope/models...}。
 *
 * <p>查询需要 {@code LLM_PROVIDER_READ}；限流 / 授权的修改会改变共享上游账号的全局配置，仅管理员可用。
 * 数组型查询参数以重复参数名传递（{@code ?capabilities=TG&capabilities=Reasoning}）。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/dashscope/models")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun DashScope Models", description = "Aliyun Bailian DashScope model management APIs")
public class DashscopeModelController {

    private final DashscopeModelService modelService;

    private final AliyunControllerSupport controllerSupport;

    /** GET /api/v1/aliyun/dashscope/models */
    @Operation(summary = "DashScope List Models", description = "List models. Array parameters are repeated query names, e.g. capabilities=TG&capabilities=Reasoning.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope list models")
    @GetMapping
    public ResponseEntity<?> listModels(@ModelAttribute DashscopeModelRequests.ModelsQuery query) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(modelService.listModels(query)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/dashscope/models/limits */
    @Operation(summary = "DashScope List Model Rate Limits", description = "Query current model rate limits (QPM / TPM)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope list model limits")
    @GetMapping("/limits")
    public ResponseEntity<?> listLimits(@ModelAttribute DashscopeModelRequests.LimitsQuery query) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(modelService.listLimits(query)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/models/limits  (admin only) */
    @Operation(summary = "DashScope Update Model Rate Limits", description = "Overlay or delete model rate limits. Restricted to organization administrators. Setting TPM without an existing QPM may be rejected upstream.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "dashscope update model limits")
    @PostMapping("/limits")
    public ResponseEntity<?> updateLimits(@RequestBody DashscopeModelRequests.LimitUpdate request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(modelService.updateLimits(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/dashscope/models/permissions */
    @Operation(summary = "DashScope List Model Permissions", description = "Query model authorization (inference / finetune / deploy) for business spaces")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope list model permissions")
    @GetMapping("/permissions")
    public ResponseEntity<?> listPermissions(@ModelAttribute DashscopeModelRequests.PermissionsQuery query) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(modelService.listPermissions(query)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** POST /api/v1/aliyun/dashscope/models/permissions  (admin only) */
    @Operation(summary = "DashScope Update Model Permissions", description = "Grant or revoke model authorization. Restricted to organization administrators. The finetune field name is under verification (finetune vs fine_tune).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "dashscope update model permissions")
    @PostMapping("/permissions")
    public ResponseEntity<?> updatePermissions(@RequestBody DashscopeModelRequests.PermissionUpdate request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(modelService.updatePermissions(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
