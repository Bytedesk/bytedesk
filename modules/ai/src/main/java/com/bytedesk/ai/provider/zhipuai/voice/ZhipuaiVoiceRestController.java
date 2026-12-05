/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:34:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.voice;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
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
import io.swagger.v3.oas.annotations.Parameter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 音色复刻 接口
 * https://docs.bigmodel.cn/api-reference/模型-api/音色复刻
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/voice")
@RequiredArgsConstructor
public class ZhipuaiVoiceRestController {

    private final ZhipuaiVoiceService voiceService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 音色复刻
     * POST http://127.0.0.1:9003/zhipuai/voice/clone
     *
     * <pre>
     * {"voice_name":"my_custom_voice_001","input":"欢迎使用我们的音色复刻服务。","file_id":"file_abc123def456ghi789"}
     * </pre>
     */
    @Operation(summary = "Zhipuai Voice Clone", description = "Clone a custom voice from a sample audio file using Zhipuai API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "zhipuai voice clone")
    @PostMapping("/clone")
    public ResponseEntity<JsonResult<ZhipuaiVoiceCloneResponse>> cloneVoice(@RequestBody ZhipuaiVoiceCloneRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai voice service is not available", 500, null));
        }
        if (!voiceService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(voiceService.cloneVoice(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai voice clone request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai voice clone", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 音色列表
     * GET http://127.0.0.1:9003/zhipuai/voice/list
     *
     * <pre>
     * GET /zhipuai/voice/list?voiceName=my_custom_voice_001&voiceType=PRIVATE
     * </pre>
     */
    @Operation(summary = "Zhipuai Voice List", description = "List voices (official and cloned) via Zhipuai API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai voice list")
    @GetMapping("/list")
    public ResponseEntity<JsonResult<ZhipuaiVoiceListResponse>> listVoices(
            @Parameter(description = "音色名称，模糊搜索；中文需 URL 编码") @RequestParam(required = false) String voiceName,
            @Parameter(description = "音色类型：OFFICIAL / PRIVATE") @RequestParam(required = false) String voiceType) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai voice service is not available", 500, null));
        }
        if (!voiceService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(voiceService.listVoices(voiceName, voiceType)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai voice list request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai voice list", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 删除音色
     * POST http://127.0.0.1:9003/zhipuai/voice/delete
     *
     * <pre>
     * {"voice":"voice_clone_20240315_143052_001"}
     * </pre>
     */
    @Operation(summary = "Zhipuai Voice Delete", description = "Delete a custom voice via Zhipuai API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "zhipuai voice delete")
    @PostMapping("/delete")
    public ResponseEntity<JsonResult<ZhipuaiVoiceDeleteResponse>> deleteVoice(@RequestBody ZhipuaiVoiceDeleteRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai voice service is not available", 500, null));
        }
        if (!voiceService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(voiceService.deleteVoice(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai voice delete request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai voice delete", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
