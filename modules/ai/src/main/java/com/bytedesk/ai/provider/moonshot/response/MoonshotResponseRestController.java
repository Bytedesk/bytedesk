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
package com.bytedesk.ai.provider.moonshot.response;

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

/**
 * Kimi Responses API 接口
 * https://platform.kimi.com/docs/api/responses
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/moonshot/response")
@RequiredArgsConstructor
public class MoonshotResponseRestController {

    private final MoonshotResponseService responseService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 创建 Response
     * POST http://127.0.0.1:9003/moonshot/response
     *
     * <p>
     * {@code stream=false}（默认）时同步返回 {@code JsonResult<MoonshotResponse>}；
     * {@code stream=true} 时返回 {@code text/event-stream}，每条 SSE data 为 Kimi 原始事件 JSON，
     * 结束以 {@code response.completed / incomplete / failed / error} 为准。
     * </p>
     *
     * <pre>
     * {"model":"kimi-k3.1-pro","input":"用一句话解释什么是上下文缓存。"}
     * </pre>
     */
    @Operation(summary = "Moonshot Create Response", description = "Create a model response via Kimi Responses API (JSON or SSE when stream=true)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "moonshot create response")
    @PostMapping
    public Object create(@RequestBody MoonshotResponseCreateRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Moonshot response service is not available", 500, null));
        }
        if (!responseService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Moonshot api key is not configured", 500, null));
        }
        boolean streaming = request != null && Boolean.TRUE.equals(request.getStream());
        try {
            if (streaming) {
                // SseEmitter 由 Spring MVC 异步写出；参数校验在 createStream 内完成，失败时以 500 结束流
                return responseService.createStreamToEmitter(request, 0L);
            }
            return ResponseEntity.ok(JsonResult.success(responseService.create(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid moonshot response request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling moonshot response", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
