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
package com.bytedesk.ai.provider.moonshot.files;

import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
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

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Kimi 文件接口
 * https://platform.kimi.com/docs/api/files-upload
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/moonshot/file")
@RequiredArgsConstructor
public class MoonshotFileRestController {

    private final MoonshotFileService service;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 上传文件
     * POST http://127.0.0.1:9003/moonshot/file
     *
     * <pre>
     * curl -X POST http://127.0.0.1:9003/moonshot/file \
     *   -H "Content-Type: multipart/form-data" \
     *   -F purpose="file-extract" \
     *   -F file="@xlnet.pdf"
     * </pre>
     */
    @Operation(summary = "Upload Moonshot file", description = "Upload a file via Kimi /v1/files (purpose=file-extract / image / video / batch)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "upload moonshot file")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<MoonshotFileObject>> upload(
            @RequestPart("file") MultipartFile file, @RequestParam("purpose") String purpose) {
        return execute(() -> service.upload(file.getResource(), file.getOriginalFilename(), purpose));
    }

    /**
     * 列出文件
     * GET http://127.0.0.1:9003/moonshot/file
     */
    @Operation(summary = "List Moonshot files", description = "List uploaded files via Kimi /v1/files")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list moonshot files")
    @GetMapping
    public ResponseEntity<JsonResult<MoonshotFileListResponse>> list() {
        return execute(service::list);
    }

    /**
     * 获取文件信息
     * GET http://127.0.0.1:9003/moonshot/file/{fileId}
     */
    @Operation(summary = "Retrieve Moonshot file", description = "Retrieve file metadata via Kimi /v1/files/{file_id}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "retrieve moonshot file")
    @GetMapping("/{fileId}")
    public ResponseEntity<JsonResult<MoonshotFileObject>> retrieve(@PathVariable String fileId) {
        return execute(() -> service.retrieve(fileId));
    }

    /**
     * 获取文件内容（仅 file-extract 用途，返回 Markdown 文本，原样透传 Content-Type）
     * GET http://127.0.0.1:9003/moonshot/file/{fileId}/content
     */
    @Operation(summary = "Get Moonshot file content", description = "Get extracted Markdown content of a file-extract file via Kimi /v1/files/{file_id}/content")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "get moonshot file content")
    @GetMapping("/{fileId}/content")
    public ResponseEntity<byte[]> content(@PathVariable String fileId) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug()) || !service.isAvailable()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            ResponseEntity<byte[]> response = service.content(fileId);
            return ResponseEntity.status(response.getStatusCode())
                    .contentType(response.getHeaders().getContentType() != null
                            ? response.getHeaders().getContentType() : MediaType.TEXT_PLAIN)
                    .body(response.getBody());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Moonshot file content request: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error("Moonshot file content failed", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 删除文件
     * DELETE http://127.0.0.1:9003/moonshot/file/{fileId}
     */
    @Operation(summary = "Delete Moonshot file", description = "Delete a file via Kimi /v1/files/{file_id}")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "delete moonshot file")
    @DeleteMapping("/{fileId}")
    public ResponseEntity<JsonResult<MoonshotFileDeleted>> delete(@PathVariable String fileId) {
        return execute(() -> service.delete(fileId));
    }

    private <T> ResponseEntity<JsonResult<T>> execute(Supplier<T> operation) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Moonshot file service is not available", 500, null));
        }
        if (!service.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Moonshot api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(operation.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Moonshot file request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Moonshot file request failed", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
