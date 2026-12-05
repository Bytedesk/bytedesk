/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.file;

import java.util.List;
import java.util.Map;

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
 * 阿里云百炼 DashScope 文件接口（E11 / E12）：{@code /api/v1/aliyun/dashscope/files...}。
 *
 * <p>临时文件（E11）默认关闭、仅共享域名、服务端中转、不返回 policy；持久文件（E12）的详情 / 删除仅管理员。
 * 列表返回该 provider 上游账号下的全部文件，调用方须已通过 provider 租户校验。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/dashscope/files")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun DashScope Files", description = "Aliyun Bailian DashScope file APIs")
public class DashscopeFileController {

    private final DashscopeFileService fileService;

    private final DashscopeTempFileService tempFileService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/dashscope/files (multipart, multiple files) */
    @Operation(summary = "DashScope Upload Files", description = "Upload persistent files via /api/v1/files (Beijing region only). purpose: fine-tune | file-extract | batch. Max 500MB each.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope upload files")
    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<?> upload(
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam("purpose") String purpose,
            @RequestParam(value = "descriptions", required = false) List<String> descriptions,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(fileService.upload(files, purpose, descriptions, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/dashscope/files?pageNo=&pageSize=&providerUid= */
    @Operation(summary = "DashScope List Files", description = "List persistent files under the provider's upstream account")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope list files")
    @GetMapping
    public ResponseEntity<?> list(
            @RequestParam(value = "pageNo", required = false) Integer pageNo,
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(fileService.list(pageNo, pageSize, providerUid)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }

    /** GET /api/v1/aliyun/dashscope/files/{fileId}?providerUid=  (admin only) */
    @Operation(summary = "DashScope Get File", description = "Retrieve a persistent file. Restricted to organization administrators (shared upstream account).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "dashscope get file")
    @GetMapping("/{fileId}")
    public ResponseEntity<?> get(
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

    /** DELETE /api/v1/aliyun/dashscope/files/{fileId}?providerUid=  (admin only) */
    @Operation(summary = "DashScope Delete File", description = "Delete a persistent file. Restricted to organization administrators (shared upstream account).")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "dashscope delete file")
    @DeleteMapping("/{fileId}")
    public ResponseEntity<?> delete(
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

    /** POST /api/v1/aliyun/dashscope/files/temp (multipart) — disabled by default */
    @Operation(summary = "DashScope Temporary File Upload", description = "Server-side relay to temporary OSS storage (oss:// url, 48h, bound to model). Disabled by default; not for production. Never returns the upload policy.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "dashscope temp file upload")
    @PostMapping(value = "/temp", consumes = "multipart/form-data")
    public ResponseEntity<?> uploadTemp(
            @RequestPart("file") MultipartFile file,
            @RequestParam("model") String model,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            String url = tempFileService.upload(file, model, providerUid);
            return ResponseEntity.ok(JsonResult.success(Map.of(
                    "url", url,
                    "expiresIn", "48h",
                    "requiredModel", model,
                    "note", "Set X-DashScope-OssResourceResolve: enable when calling a model that supports oss:// input")));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
