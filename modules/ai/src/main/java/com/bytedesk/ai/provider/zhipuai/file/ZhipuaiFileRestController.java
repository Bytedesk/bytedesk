package com.bytedesk.ai.provider.zhipuai.file;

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

@Slf4j
@RestController
@RequestMapping("/zhipuai/file")
@RequiredArgsConstructor
public class ZhipuaiFileRestController {

    private final ZhipuaiFileService service;
    private final BytedeskProperties bytedeskProperties;

    @Operation(summary = "Upload Zhipuai file")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "upload zhipuai file")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<ZhipuaiFileObject>> upload(
            @RequestPart("file") MultipartFile file, @RequestParam("purpose") String purpose) {
        return execute(() -> service.upload(file.getResource(), file.getOriginalFilename(), purpose));
    }

    @Operation(summary = "List Zhipuai files")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list zhipuai files")
    @GetMapping
    public ResponseEntity<JsonResult<ZhipuaiFileListResponse>> list(@RequestParam String purpose,
            @RequestParam(required = false) Integer limit, @RequestParam(required = false) String order,
            @RequestParam(required = false) String after) {
        return execute(() -> service.list(purpose, limit, order, after));
    }

    @Operation(summary = "Download Zhipuai batch file")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "download zhipuai file")
    @GetMapping("/{id}/content")
    public ResponseEntity<byte[]> download(@PathVariable String id) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug()) || !service.isAvailable()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            ResponseEntity<byte[]> response = service.download(id);
            return ResponseEntity.status(response.getStatusCode())
                    .contentType(response.getHeaders().getContentType() != null
                            ? response.getHeaders().getContentType() : MediaType.APPLICATION_OCTET_STREAM)
                    .body(response.getBody());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Zhipuai file download request: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error("Zhipuai file download failed", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @Operation(summary = "Delete Zhipuai file")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "delete zhipuai file")
    @DeleteMapping("/{id}")
    public ResponseEntity<JsonResult<ZhipuaiFileDeleted>> delete(@PathVariable String id) {
        return execute(() -> service.delete(id));
    }

    private <T> ResponseEntity<JsonResult<T>> execute(Supplier<T> operation) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai file service is not available", 500, null));
        }
        if (!service.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(operation.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Zhipuai file request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Zhipuai file request failed", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
