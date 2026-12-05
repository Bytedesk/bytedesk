/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.message;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek Messages 接口（Anthropic Messages API 格式）
 * https://api-docs.deepseek.com/zh-cn/api/create-message/
 *
 * <p>
 * 仅在 {@code bytedesk.debug=true} 时可用。请求体原样透传（仅校验 {@code model} 与 {@code messages}）：
 * {@code stream=false}（默认）同步返回 {@code JsonResult<JsonNode>}；{@code stream=true} 返回
 * {@code text/event-stream}，每条事件保留上游 {@code event:} 名与 {@code data:}，以 {@code message_stop} 结束，
 * <b>不发送</b> {@code data: [DONE]}。可选透传 {@code anthropic-version} / {@code anthropic-beta} 请求头
 * （后者在使用 {@code source.type=file} 的图片时需为 {@code files-api-2025-04-14}）。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/messages")
@RequiredArgsConstructor
public class DeepseekMessageRestController {

    private final DeepseekMessageService messageService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 创建 Message（同步或流式）
     * POST http://127.0.0.1:9003/deepseek/messages
     *
     * <pre>
     * {"model":"deepseek-flash","max_tokens":1024,"messages":[{"role":"user","content":"Hello!"}]}
     * </pre>
     *
     * @param body 上游请求体原样透传，{@code model} 与 {@code messages} 必填
     * @param anthropicVersion 可选，透传
     * @param anthropicBeta    可选，透传
     * @param providerUid      可选
     */
    @Operation(summary = "Deepseek Create Message", description = "Create a model response via DeepSeek Messages API (Anthropic format; JSON or SSE when stream=true); request body is passed through")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "deepseek create message")
    @PostMapping
    public Object create(
            @RequestBody ObjectNode body,
            @RequestHeader(value = "anthropic-version", required = false) String anthropicVersion,
            @RequestHeader(value = "anthropic-beta", required = false) String anthropicBeta,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek message service is not available", 500, null));
        }
        if (!messageService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        DeepseekMessageRequest request = new DeepseekMessageRequest(body);
        try {
            if (request.isStream()) {
                return messageService.createStreamToEmitter(request, anthropicVersion, anthropicBeta, providerUid,
                        DeepseekMessageService.DEFAULT_SSE_TIMEOUT_MILLIS);
            }
            return ResponseEntity.ok(
                    JsonResult.success(messageService.create(request, anthropicVersion, anthropicBeta, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek messages request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek messages failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error calling deepseek messages", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
