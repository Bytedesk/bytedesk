/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.file;

import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.ai.provider.volcengine.file.ArkFileObject.Deleted;
import com.bytedesk.ai.provider.volcengine.file.ArkFileObject.FilePage;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;
import com.volcengine.ark.runtime.exception.ArkHttpException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 Files API 调试接口：{@code /volcengine/files/*}，仅在 {@code bytedesk.debug=true} 时可用。
 *
 * <ul>
 * <li>POST /volcengine/files            上传（multipart：file 或 url）</li>
 * <li>GET  /volcengine/files/{id}       查询详情</li>
 * <li>GET  /volcengine/files            分页列表</li>
 * <li>DELETE /volcengine/files/{id}     删除</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/volcengine/files")
@RequiredArgsConstructor
@Tag(name = "Volcengine Files", description = "Volcengine Ark Files API: upload / retrieve / list / delete")
public class ArkFileController {

    private final ArkFileService fileService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 上传文件（multipart）。
     *
     * <p>两种方式：{@code file}（本地文件）或 {@code url}（公网 URL，服务端拉取），二选一。</p>
     *
     * @param file     本地文件
     * @param url      公网 URL（http/https/tos://）
     * @param purpose  user_data / agent / voice
     * @param model    音色注册模型 ID（仅 purpose=voice，为空时使用默认模型）
     * @param expireAt 过期时间（Unix 秒）
     * @param videoFps 视频抽帧频率
     */
    @Operation(summary = "Upload file", description = "Upload via multipart file or public url (mutually exclusive)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine upload file")
    @PostMapping(consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<ArkFileObject>> upload(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "url", required = false) String url,
            @RequestParam(value = "purpose", required = false, defaultValue = ArkFileService.PURPOSE_USER_DATA) String purpose,
            @RequestParam(value = "model", required = false) String model,
            @RequestParam(value = "expire_at", required = false) Long expireAt,
            @RequestParam(value = "video_fps", required = false) Double videoFps) throws java.io.IOException {
        // Supplier 不允许受检异常，先在 lambda 外读取文件内容
        final byte[] content = file != null && !file.isEmpty() ? file.getBytes() : null;
        final String filename = file != null ? file.getOriginalFilename() : null;
        final String contentType = file != null ? file.getContentType() : null;
        return handle("volcengine upload file", () -> {
            ArkFileService.UploadCommand command = new ArkFileService.UploadCommand()
                    .setPurpose(purpose).setModel(model).setExpireAt(expireAt).setVideoFps(videoFps);
            if (content != null) {
                command.setContent(content).setFilename(filename).setContentType(contentType);
            } else {
                command.setUrl(url);
            }
            return fileService.upload(command);
        });
    }

    /** 通过 URL 上传（JSON 便捷接口）。 */
    @Operation(summary = "Upload file by url", description = "Server-side fetch from a public url")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine upload file by url")
    @PostMapping("/url")
    public ResponseEntity<JsonResult<ArkFileObject>> uploadByUrl(@RequestBody UrlUploadRequest request) {
        return handle("volcengine upload file by url", () -> fileService.uploadByUrl(
                request.getUrl(), request.getPurpose(), request.getExpireAt()));
    }

    /** 查询文件详情：GET /volcengine/files/{fileId} */
    @Operation(summary = "Retrieve file", description = "Retrieve file metadata; poll until status=active")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine retrieve file")
    @GetMapping("/{fileId}")
    public ResponseEntity<JsonResult<ArkFileObject>> retrieve(@PathVariable String fileId) {
        return handle("volcengine retrieve file", () -> fileService.retrieve(fileId));
    }

    /** 阻塞等待文件变为 active：GET /volcengine/files/{fileId}/wait */
    @Operation(summary = "Wait until active", description = "Poll until status=active, failed or timeout")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine wait file active")
    @GetMapping("/{fileId}/wait")
    public ResponseEntity<JsonResult<ArkFileObject>> waitUntilActive(
            @PathVariable String fileId,
            @RequestParam(required = false, defaultValue = "60000") Long timeoutMillis,
            @RequestParam(required = false, defaultValue = "2000") Long intervalMillis) {
        return handle("volcengine wait file", () -> fileService.waitUntilActive(fileId, timeoutMillis, intervalMillis));
    }

    /** 分页列表：GET /volcengine/files */
    @Operation(summary = "List files", description = "Paginated file list")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list files")
    @GetMapping
    public ResponseEntity<JsonResult<FilePage>> list(
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String purpose,
            @RequestParam(required = false) String order) {
        return handle("volcengine list files", () -> fileService.list(limit, after, purpose, order));
    }

    /** 删除：DELETE /volcengine/files/{fileId} */
    @Operation(summary = "Delete file", description = "Delete a file by id")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE,
            description = "volcengine delete file")
    @DeleteMapping("/{fileId}")
    public ResponseEntity<JsonResult<Deleted>> delete(@PathVariable String fileId) {
        return handle("volcengine delete file", () -> fileService.delete(fileId));
    }

    /** URL 上传请求 */
    @lombok.Data
    public static class UrlUploadRequest {
        private String url;
        private String purpose;
        @com.fasterxml.jackson.annotation.JsonProperty("expire_at")
        private Long expireAt;
    }

    private <T> ResponseEntity<JsonResult<T>> handle(String action, Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine files service is not available", 500, null));
        }
        if (!fileService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Volcengine api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(supplier.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid {} request: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (IllegalStateException e) {
            log.warn("{} failed: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        } catch (ArkHttpException e) {
            log.error("Error calling {}: statusCode={}, requestId={}", action, e.statusCode, e.requestId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        } catch (Exception e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
