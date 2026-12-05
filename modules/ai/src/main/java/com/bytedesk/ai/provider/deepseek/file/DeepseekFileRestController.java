/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.file;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek Files 接口
 * https://api-docs.deepseek.com/zh-cn/guides/files_api
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用；不受 {@code spring.ai.deepseek.chat.enabled} 约束。
 * 每个接口均可通过可选 {@code providerUid} 指定后台配置的 deepseek provider，缺省使用全局 api-key。
 * 参数错误返回 code=400，上游错误透传其 HTTP 状态码，其它异常返回 code=500（HTTP 始终为 200）。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/files")
@RequiredArgsConstructor
public class DeepseekFileRestController {

    private final DeepseekFileService fileService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 上传文件（multipart/form-data）
     * POST http://127.0.0.1:9003/deepseek/files
     *
     * <pre>
     * curl --request POST 'http://127.0.0.1:9003/deepseek/files' \
     *   --form 'purpose=user_data' \
     *   --form 'file=@image.jpg'
     * </pre>
     *
     * @param file                文件，必填（图片 ≤64 MiB；文档 ≤100 MiB；纯文本 ≤32 MiB）
     * @param purpose             用途，必填：user_data / text_recognition / rich_layout_recognition
     * @param expiresAfterSeconds 有效期（秒）3600~2592000，可选，不传则永久有效
     * @param providerUid         可选，后台 provider 记录 uid
     */
    @Operation(summary = "Deepseek Upload File", description = "Upload a file to DeepSeek Files API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "deepseek upload file")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<DeepseekFileObject>> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam("purpose") String purpose,
            @RequestParam(value = "expires_after_seconds", required = false) Long expiresAfterSeconds,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek file service is not available", 500, null));
        }
        if (!fileService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        try {
            ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            };
            return ResponseEntity.ok(JsonResult.success(
                    fileService.upload(resource, file.getOriginalFilename(), purpose, expiresAfterSeconds, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek file upload request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek file upload failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error uploading deepseek file", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 列出文件（游标分页）
     * GET http://127.0.0.1:9003/deepseek/files?limit=20&order=desc&purpose=user_data&after=file-api-xxx
     */
    @Operation(summary = "Deepseek List Files", description = "List files from DeepSeek Files API (cursor pagination)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "deepseek list files")
    @GetMapping
    public ResponseEntity<JsonResult<DeepseekFileListResponse>> list(
            @RequestParam(value = "after", required = false) String after,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "order", required = false) String order,
            @RequestParam(value = "purpose", required = false) String purpose,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek file service is not available", 500, null));
        }
        if (!fileService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(
                    JsonResult.success(fileService.list(after, limit, order, purpose, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek file list request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek file list failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error listing deepseek files", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 查询文件
     * GET http://127.0.0.1:9003/deepseek/files/{fileId}
     */
    @Operation(summary = "Deepseek Retrieve File", description = "Retrieve a file from DeepSeek Files API by id")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "deepseek retrieve file")
    @GetMapping("/{fileId}")
    public ResponseEntity<JsonResult<DeepseekFileObject>> retrieve(
            @PathVariable String fileId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek file service is not available", 500, null));
        }
        if (!fileService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(fileService.retrieve(fileId, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek retrieve file request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek retrieve file failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error retrieving deepseek file {}", fileId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 删除文件
     * DELETE http://127.0.0.1:9003/deepseek/files/{fileId}
     */
    @Operation(summary = "Deepseek Delete File", description = "Delete a file from DeepSeek Files API by id")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "deepseek delete file")
    @DeleteMapping("/{fileId}")
    public ResponseEntity<JsonResult<DeepseekFileDeletedResponse>> delete(
            @PathVariable String fileId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek file service is not available", 500, null));
        }
        if (!fileService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(fileService.delete(fileId, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek delete file request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek delete file failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error deleting deepseek file {}", fileId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
