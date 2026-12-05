/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.tts;

import java.io.IOException;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 文本转语音（TTS）接口
 * https://docs.bigmodel.cn/api-reference/模型-api/文本转语音
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/tts")
@RequiredArgsConstructor
public class ZhipuaiTtsRestController {

    private final ZhipuaiTtsService ttsService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 同步文本转语音，直接返回音频二进制（wav / pcm）
     * POST http://127.0.0.1:9003/zhipuai/tts
     *
     * <pre>
     * curl --request POST 'http://127.0.0.1:9003/zhipuai/tts' \
     *   --header 'Content-Type: application/json' \
     *   --data '{"input":"你好，今天天气怎么样","voice":"tongtong","response_format":"wav"}' \
     *   --output speech.wav
     * </pre>
     *
     * <p>
     * 请求体中 {@code model} / {@code voice} 为空时分别默认 {@code glm-tts} / {@code tongtong}；
     * {@code response_format} 为空时默认 {@code wav}（便于浏览器直接播放）；{@code stream} 字段被忽略。
     * 参数/配置/上游错误时返回 {@code JsonResult} 错误体（HTTP 200，code=400/500），与仓库其他接口一致。
     * </p>
     *
     * @param request 合成请求，{@code input} 必填（≤ 1024 字符）
     */
    @Operation(summary = "Zhipuai TTS", description = "Synthesize speech from text via Zhipuai GLM-TTS and return the audio bytes (wav/pcm)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai tts")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> synthesize(@RequestBody ZhipuaiTtsRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai TTS service is not available", 500, null));
        }
        if (!ttsService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            ZhipuaiTtsService.AudioResult result = ttsService.synthesize(request);
            String extension = result.getContentType() != null
                    && ZhipuaiTtsRequest.FORMAT_PCM.equals(result.getContentType().getSubtype())
                            ? ZhipuaiTtsRequest.FORMAT_PCM
                            : ZhipuaiTtsRequest.FORMAT_WAV;
            // 采样率放在自定义响应头中，便于客户端按正确采样率播放 pcm
            return ResponseEntity.ok()
                    .contentType(result.getContentType())
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename("speech." + extension).build().toString())
                    .header("X-Audio-Sample-Rate", Integer.toString(result.getSampleRate()))
                    .body(result.getAudio());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai TTS request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai TTS", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 流式文本转语音（SSE），pcm 分片以 base64 / hex 编码逐帧下发
     * POST http://127.0.0.1:9003/zhipuai/tts/stream
     *
     * <p>
     * 每帧 {@code data} 为 JSON：
     * {@code {"choices":[{"index":0,"delta":{"role":"assistant","return_sample_rate":24000,"content":"<base64 pcm>"}}]}}，
     * 结束帧为 {@code {"choices":[{"finish_reason":"stop","index":N}]}}，随后连接关闭。
     * 上游<b>不发送</b> {@code [DONE]}，客户端应以 {@code finish_reason=stop} 判断结束。
     * 官方限制：流式仅支持 {@code pcm} 格式，{@code response_format} 会被强制为 {@code pcm}。
     * </p>
     *
     * <pre>
     * curl --no-buffer --request POST 'http://127.0.0.1:9003/zhipuai/tts/stream' \
     *   --header 'Content-Type: application/json' \
     *   --data '{"input":"你好，今天天气怎么样","voice":"tongtong"}'
     * </pre>
     *
     * @param request 合成请求，{@code input} 必填（≤ 1024 字符）
     */
    @Operation(summary = "Zhipuai TTS Stream", description = "Synthesize speech in streaming mode via Zhipuai GLM-TTS; SSE frames carry base64/hex-encoded pcm chunks (SSE)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai tts stream")
    @PostMapping(value = "/stream", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter synthesizeStream(@RequestBody ZhipuaiTtsRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return errorEmitter("Zhipuai TTS service is not available");
        }
        if (!ttsService.isAvailable()) {
            return errorEmitter("Zhipuai api key is not configured");
        }
        try {
            return ttsService.synthesizeStreamToEmitter(request, ZhipuaiTtsService.DEFAULT_SSE_TIMEOUT_MILLIS);
        } catch (Exception e) {
            log.error("Error calling zhipuai TTS stream", e);
            return errorEmitter(e.getMessage());
        }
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
