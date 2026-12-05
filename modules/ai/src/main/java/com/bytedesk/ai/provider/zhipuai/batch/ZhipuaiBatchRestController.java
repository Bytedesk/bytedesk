package com.bytedesk.ai.provider.zhipuai.batch;

import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/zhipuai/batch")
@RequiredArgsConstructor
public class ZhipuaiBatchRestController {

    private final ZhipuaiBatchService service;
    private final BytedeskProperties bytedeskProperties;

    @Operation(summary = "Create Zhipuai batch")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "create zhipuai batch")
    @PostMapping
    public ResponseEntity<JsonResult<ZhipuaiBatch>> create(@RequestBody ZhipuaiBatchCreateRequest request) {
        return execute(() -> service.create(request));
    }

    @Operation(summary = "Retrieve Zhipuai batch")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "retrieve zhipuai batch")
    @GetMapping("/{id}")
    public ResponseEntity<JsonResult<ZhipuaiBatch>> retrieve(@PathVariable String id) {
        return execute(() -> service.retrieve(id));
    }

    @Operation(summary = "List Zhipuai batches")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "list zhipuai batches")
    @GetMapping
    public ResponseEntity<JsonResult<ZhipuaiBatchListResponse>> list(
            @RequestParam(required = false) String after, @RequestParam(required = false) Integer limit) {
        return execute(() -> service.list(after, limit));
    }

    @Operation(summary = "Cancel Zhipuai batch")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_UPDATE, description = "cancel zhipuai batch")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<JsonResult<ZhipuaiBatch>> cancel(@PathVariable String id) {
        return execute(() -> service.cancel(id));
    }

    private <T> ResponseEntity<JsonResult<T>> execute(Supplier<T> operation) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai batch service is not available", 500, null));
        }
        if (!service.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(operation.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Zhipuai batch request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Zhipuai batch request failed", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
