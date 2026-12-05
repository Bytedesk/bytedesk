package com.bytedesk.ai.provider.zhipuai.reader;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
@RequestMapping("/zhipuai/web-reader")
@RequiredArgsConstructor
public class ZhipuaiWebReaderRestController {

    private final ZhipuaiWebReaderService service;
    private final BytedeskProperties bytedeskProperties;

    @Operation(summary = "Zhipuai Web Reader")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai web reader")
    @PostMapping
    public ResponseEntity<JsonResult<ZhipuaiWebReaderResponse>> read(@RequestBody ZhipuaiWebReaderRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai web reader service is not available", 500, null));
        }
        if (!service.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(service.read(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Zhipuai web reader request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Zhipuai web reader request failed", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
