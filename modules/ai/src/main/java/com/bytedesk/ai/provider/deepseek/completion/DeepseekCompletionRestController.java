/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:55:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.completion;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek FIM 补全接口
 * https://api-docs.deepseek.com/zh-cn/api/create-completion/
 *
 * <p>
 * 仅在 {@code bytedesk.debug=true} 时可用。{@code stream=false}（默认）同步返回
 * {@code JsonResult<DeepseekCompletionResponse>}；{@code stream=true} 返回 {@code text/event-stream}，
 * 每条上游 {@code data:} 帧原样写出，以 {@code data: [DONE]} 结尾（官方行为，与 Responses / Messages 不同）。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/completions")
@RequiredArgsConstructor
public class DeepseekCompletionRestController {

    private final DeepseekCompletionService completionService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * FIM 补全（同步或流式）
     * POST http://127.0.0.1:9003/deepseek/completions
     *
     * <pre>
     * {"model":"deepseek-flash","prompt":"def add(a, b):\n    ","suffix":"\n    return a + b"}
     * </pre>
     *
     * @param request {@code model} 与 {@code prompt} 必填
     * @param providerUid 可选
     */
    @Operation(summary = "Deepseek FIM Completion", description = "Fill-in-the-middle completion via DeepSeek /beta/completions (JSON or SSE ending with data: [DONE])")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "deepseek fim completion")
    @PostMapping
    public Object create(@RequestBody DeepseekCompletionRequest request,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek completion service is not available", 500, null));
        }
        if (!completionService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        boolean streaming = request != null && request.isStreamEnabled();
        try {
            if (streaming) {
                return completionService.completeStreamToEmitter(request, providerUid,
                        DeepseekCompletionService.DEFAULT_SSE_TIMEOUT_MILLIS);
            }
            return ResponseEntity.ok(JsonResult.success(completionService.complete(request, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek completion request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek completion failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error calling deepseek completion", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
