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
package com.bytedesk.ai.provider.aliyun.openai.file;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.ai.llm_provider.LlmProviderPermissions;
import com.bytedesk.ai.provider.aliyun.AliyunControllerSupport;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 阿里云百炼 OpenAI 兼容文件接口（E13）：{@code /api/v1/aliyun/openai/files}。
 *
 * <p>位于受认证保护的 {@code /api/**} 下，要求 {@code LLM_PROVIDER_READ} 权限，
 * 并默认关闭（{@code spring.ai.aliyun.rest.enabled=false}）。按 ID 读取 / 删除仅组织管理员可用（共享上游账号）。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/openai")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun OpenAI Compatible Files", description = "Aliyun Bailian OpenAI-compatible file APIs")
public class AliyunOpenaiFileController {

    private final AliyunOpenaiFileService fileService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/openai/files (multipart) */
    @Operation(summary = "OpenAI-compatible Upload File", description = "Upload a persistent file via /compatible-mode/v1/files. purpose: file-extract | batch. Max 500MB; upload QPS 3.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "aliyun openai upload file")
    @PostMapping(value = "/files", consumes = "multipart/form-data")
    public ResponseEntity<?> uploadFile(
            @RequestPart("file") MultipartFile file,
            @RequestParam("purpose") String purpose,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(fileService.upload(file, purpose, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/openai/files?after=&limit=&purpose=&createBefore=&createAfter=&providerUid= */
    @Operation(summary = "OpenAI-compatible List Files", description = "List files via /compatible-mode/v1/files (cursor pagination, limit 1~2000)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "aliyun openai list files")
    @GetMapping("/files")
    public ResponseEntity<?> listFiles(
            @RequestParam(value = "after", required = false) String after,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "purpose", required = false) String purpose,
            @RequestParam(value = "createBefore", required = false) String createBefore,
            @RequestParam(value = "createAfter", required = false) String createAfter,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(
                    fileService.list(after, limit, purpose, createBefore, createAfter, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/openai/files/{fileId}?providerUid=  (admin only) */
    @Operation(summary = "OpenAI-compatible Get File", description = "Retrieve a file. Restricted to organization administrators (shared upstream account).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "aliyun openai get file")
    @GetMapping("/files/{fileId}")
    public ResponseEntity<?> getFile(
            @PathVariable String fileId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(fileService.get(fileId, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** DELETE /api/v1/aliyun/openai/files/{fileId}?providerUid=  (admin only) */
    @Operation(summary = "OpenAI-compatible Delete File", description = "Delete a file. Restricted to organization administrators (shared upstream account).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "aliyun openai delete file")
    @DeleteMapping("/files/{fileId}")
    public ResponseEntity<?> deleteFile(
            @PathVariable String fileId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(fileService.delete(fileId, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
