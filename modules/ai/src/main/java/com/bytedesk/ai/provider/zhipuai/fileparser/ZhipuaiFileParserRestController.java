package com.bytedesk.ai.provider.zhipuai.fileparser;

import java.util.function.Supplier;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/zhipuai/file-parser")
@RequiredArgsConstructor
public class ZhipuaiFileParserRestController {

    private final ZhipuaiFileParserService service;
    private final BytedeskProperties bytedeskProperties;

    @Operation(summary = "Create Zhipuai file parsing task")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "create zhipuai file parsing task")
    @PostMapping(value = "/create", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<ZhipuaiFileParserCreateResponse>> create(@RequestPart("file") MultipartFile file,
            @RequestParam("tool_type") String toolType, @RequestParam(value = "file_type", required = false) String fileType) {
        return execute(() -> service.create(file.getResource(), file.getOriginalFilename(), toolType, fileType));
    }

    @Operation(summary = "Parse Zhipuai file synchronously")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "parse zhipuai file")
    @PostMapping(value = "/sync", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<ZhipuaiFileParserResultResponse>> parseSync(@RequestPart("file") MultipartFile file,
            @RequestParam(value = "file_type", required = false) String fileType) {
        return execute(() -> service.parseSync(file.getResource(), file.getOriginalFilename(), fileType));
    }

    @Operation(summary = "Retrieve Zhipuai file parsing result")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "retrieve zhipuai file parsing result")
    @GetMapping("/result/{taskId}/{formatType}")
    public ResponseEntity<JsonResult<ZhipuaiFileParserResultResponse>> result(@PathVariable String taskId,
            @PathVariable String formatType) {
        return execute(() -> service.result(taskId, formatType));
    }

    private <T> ResponseEntity<JsonResult<T>> execute(Supplier<T> operation) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai file parser service is not available", 500, null));
        }
        if (!service.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(operation.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Zhipuai file parser request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Zhipuai file parser request failed", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
