/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.asr;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 语音识别接口
 * https://api-docs.deepseek.com/zh-cn/api/asr/
 *
 * <p>
 * 仅在 {@code bytedesk.debug=true} 时可用。整段音频一次上传并返回完整转写，
 * 不支持流式识别。参数错误 code=400；上游 400（格式）/ 408（上传超时）/ 413（>8 MiB）透传状态码。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/tools/asr")
@RequiredArgsConstructor
public class DeepseekAsrRestController {

    private final DeepseekAsrService asrService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 语音识别（multipart/form-data）
     * POST http://127.0.0.1:9003/deepseek/tools/asr
     *
     * <pre>
     * curl --request POST 'http://127.0.0.1:9003/deepseek/tools/asr' --form 'file=@speech.wav'
     * </pre>
     *
     * @param file 音频文件：16 位 PCM WAV（8k~48k）或 Ogg Opus，≤8 MiB，≤120 秒；必填
     * @param providerUid 可选，后台 provider 记录 uid
     */
    @Operation(summary = "Deepseek ASR", description = "Transcribe audio via DeepSeek /v1/tools/asr (16-bit PCM WAV or Ogg Opus, max 8 MiB / 120 s)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "deepseek asr")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<DeepseekAsrResponse>> recognize(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek ASR service is not available", 500, null));
        }
        if (!asrService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        try {
            ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            };
            return ResponseEntity.ok(
                    JsonResult.success(asrService.recognize(resource, file.getOriginalFilename(), providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek ASR request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek ASR failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error calling deepseek ASR", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
