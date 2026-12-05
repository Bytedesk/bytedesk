/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.intent;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.llm_provider.LlmProviderPermissions;
import com.bytedesk.ai.provider.aliyun.AliyunControllerSupport;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 意图理解 REST 入口（规划 P1）：{@code POST /api/v1/aliyun/openai/intent}。
 *
 * <p>要求 {@code LLM_PROVIDER_READ} 权限；默认关闭（{@code spring.ai.aliyun.rest.enabled=false}）；
 * provider 租户校验在 Service 层完成。独立于机器人意图链路 {@code IntentRecognitionHelper}。</p>
 */
@RestController
@RequestMapping("/api/v1/aliyun/openai")
@RequiredArgsConstructor
@PreAuthorize(LlmProviderPermissions.HAS_LLM_PROVIDER_READ)
@Tag(name = "Aliyun OpenAI Intent", description = "Aliyun Bailian intent detection (tongyi-intent-detect-v3) via OpenAI-compatible API")
public class AliyunOpenaiIntentController {

    private final AliyunOpenaiIntentService intentService;

    private final AliyunControllerSupport controllerSupport;

    /** POST /api/v1/aliyun/openai/intent */
    @Operation(summary = "Intent Detection", description = "Detect intent and/or tool calls via tongyi-intent-detect-v3 through /compatible-mode/v1/chat/completions. "
            + "mode=intent returns the chosen tag; mode=tool_call and mode=intent_and_tool_call parse <tags>/<tool_call>/<content>. "
            + "parseError=true means the model output could not be parsed; raw is always returned.")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH, description = "aliyun openai intent detection")
    @PostMapping("/intent")
    public ResponseEntity<?> detect(@RequestBody AliyunOpenaiIntentRequest request) {
        ResponseEntity<?> gate = controllerSupport.requireEnabled();
        if (gate != null) {
            return gate;
        }
        try {
            return ResponseEntity.ok(JsonResult.success(intentService.detect(request)));
        } catch (Exception e) {
            return controllerSupport.error(e);
        }
    }
}
