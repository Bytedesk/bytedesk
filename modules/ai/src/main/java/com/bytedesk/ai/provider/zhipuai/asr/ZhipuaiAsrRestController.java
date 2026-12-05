/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.asr;

import java.io.IOException;
import java.util.List;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 语音转文本（ASR）接口
 * https://docs.bigmodel.cn/api-reference/模型-api/语音转文本
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/asr")
@RequiredArgsConstructor
public class ZhipuaiAsrRestController {

    private final ZhipuaiAsrService asrService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 同步语音转文本（multipart/form-data）
     * POST http://127.0.0.1:9003/zhipuai/asr
     *
     * <pre>
     * curl --request POST 'http://127.0.0.1:9003/zhipuai/asr' \
     *   --form 'file=@example.wav' \
     *   --form 'prompt=之前的转录结果' \
     *   --form 'hotwords=人名,地名'
     * </pre>
     *
     * @param file      音频文件（WAV / MP3，≤ 25MB，时长 ≤ 30 秒），必填
     * @param prompt    可选，之前的转录结果作为上下文
     * @param hotwords  可选，热词表，逗号分隔
     * @param requestId 可选，请求唯一标识
     * @param userId    可选，终端用户 ID
     */
    @Operation(summary = "Zhipuai ASR", description = "Transcribe an audio file to text via Zhipuai GLM-ASR")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai asr")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<ZhipuaiAsrResponse>> transcribe(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "prompt", required = false) String prompt,
            @RequestParam(value = "hotwords", required = false) List<String> hotwords,
            @RequestParam(value = "request_id", required = false) String requestId,
            @RequestParam(value = "user_id", required = false) String userId) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai ASR service is not available", 500, null));
        }
        if (!asrService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            ByteArrayResource resource = toResource(file);
            return ResponseEntity.ok(JsonResult.success(
                    asrService.transcribe(resource, file.getOriginalFilename(), prompt, hotwords, requestId, userId)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai ASR request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai ASR", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 流式语音转文本（SSE）
     * POST http://127.0.0.1:9003/zhipuai/asr/stream
     *
     * <p>
     * 每帧 {@code data} 为 JSON：{@code {"type":"transcript.text.delta","delta":"..."}}
     * 或 {@code {"type":"transcript.text.done",...}}；结束时为 {@code data: [DONE]}。
     * </p>
     *
     * <pre>
     * curl --no-buffer --request POST 'http://127.0.0.1:9003/zhipuai/asr/stream' \
     *   --form 'file=@example.wav'
     * </pre>
     */
    @Operation(summary = "Zhipuai ASR Stream", description = "Transcribe an audio file to text in streaming mode via Zhipuai GLM-ASR (SSE)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai asr stream")
    @PostMapping(value = "/stream", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter transcribeStream(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "prompt", required = false) String prompt,
            @RequestParam(value = "hotwords", required = false) List<String> hotwords,
            @RequestParam(value = "request_id", required = false) String requestId,
            @RequestParam(value = "user_id", required = false) String userId) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return errorEmitter("Zhipuai ASR service is not available");
        }
        if (!asrService.isAvailable()) {
            return errorEmitter("Zhipuai api key is not configured");
        }
        try {
            ByteArrayResource resource = toResource(file);
            return asrService.transcribeStreamToEmitter(resource, file.getOriginalFilename(), prompt, hotwords,
                    requestId, userId, ZhipuaiAsrService.DEFAULT_SSE_TIMEOUT_MILLIS);
        } catch (Exception e) {
            log.error("Error calling zhipuai ASR stream", e);
            return errorEmitter(e.getMessage());
        }
    }

    private static ByteArrayResource toResource(MultipartFile file) throws IOException {
        return new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return file.getOriginalFilename();
            }
        };
    }

    /**
     * 参数/配置错误时返回一个只含一条 error 事件随即结束的 emitter，避免返回 null 导致 404/空响应。
     */
    private static SseEmitter errorEmitter(String message) {
        SseEmitter emitter = new SseEmitter(0L);
        try {
            emitter.send(SseEmitter.event().name("error").data(message));
        } catch (IOException ignored) {
            // 客户端已断开，无需处理
        }
        emitter.complete();
        return emitter;
    }
}
