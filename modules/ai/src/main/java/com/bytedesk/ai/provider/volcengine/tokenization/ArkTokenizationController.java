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
package com.bytedesk.ai.provider.volcengine.tokenization;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
 * 火山引擎方舟分词 API 调试接口：{@code POST /volcengine/tokenization}，仅在 {@code bytedesk.debug=true} 时可用。
 */
@Slf4j
@RestController
@RequestMapping("/volcengine/tokenization")
@RequiredArgsConstructor
@Tag(name = "Volcengine Tokenization", description = "Volcengine Ark Tokenization API")
public class ArkTokenizationController {

    private final ArkTokenizationService tokenizationService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 分词：POST http://127.0.0.1:9003/volcengine/tokenization
     *
     * <pre>
     * {"model":"doubao-seed-2-1-pro-260915","text":["天空为什么这么蓝","花儿为什么这么香"]}
     * </pre>
     */
    @Operation(summary = "Tokenize text", description = "Tokenize one or more texts; returns token ids and char offsets")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine tokenization")
    @PostMapping
    public ResponseEntity<JsonResult<ArkTokenizationResult>> tokenize(@RequestBody TokenizationRequest request) {
        return handle("volcengine tokenization", () -> tokenizationService.tokenize(
                request.getModel(), toTexts(request.getText()), request.getUser()));
    }

    /** 分词请求 */
    @lombok.Data
    public static class TokenizationRequest {
        private String model;
        /** 字符串或字符串列表 */
        private Object text;
        private String user;
    }

    private <T> ResponseEntity<JsonResult<T>> handle(String action, Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine tokenization service is not available", 500, null));
        }
        if (!tokenizationService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Volcengine api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(supplier.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid {} request: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (ArkHttpException e) {
            log.error("Error calling {}: statusCode={}, requestId={}", action, e.statusCode, e.requestId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        } catch (Exception e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /** 将 {@code text}（字符串或列表）统一为列表。 */
    static List<String> toTexts(Object text) {
        if (text == null) {
            return List.of();
        }
        if (text instanceof String s) {
            return List.of(s);
        }
        if (text instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        throw new IllegalArgumentException("text must be a string or an array of strings");
    }
}
