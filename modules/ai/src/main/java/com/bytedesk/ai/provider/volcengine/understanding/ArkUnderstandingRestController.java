/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.understanding;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.utils.JsonResult;
import com.volcengine.ark.runtime.exception.ArkHttpException;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 多模态理解 接口（图片 / 视频 / 文档 / 音频）
 *
 * <ul>
 * <li>图片理解：https://console.volcengine.com/ark/region:cn-beijing/docs/image-understanding</li>
 * <li>视频理解：https://console.volcengine.com/ark/region:cn-beijing/docs/video-understanding</li>
 * <li>文档理解：https://console.volcengine.com/ark/region:cn-beijing/docs/document-understanding</li>
 * <li>音频理解：https://console.volcengine.com/ark/region:cn-beijing/docs/audio-understanding</li>
 * </ul>
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。Files API（{@code /volcengine/files/*}）由
 * {@code ArkFileController} 单独提供。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/volcengine")
@RequiredArgsConstructor
public class ArkUnderstandingRestController {

    private final ArkUnderstandingService understandingService;

    private final BytedeskProperties bytedeskProperties;

    // =====================================================================================
    // 统一入口（任意混合）
    // =====================================================================================

    /**
     * 多模态理解（图片 / 视频 / 文档 / 音频可任意混合）
     * POST http://127.0.0.1:9003/volcengine/understanding
     *
     * <pre>
     * {"model":"doubao-seed-2-1-pro-260915","prompt":"描述这张图片","images":[{"url":"https://x/a.png","detail":"high"}]}
     * </pre>
     */
    @Operation(summary = "Volcengine Multimodal Understanding",
            description = "Understand mixed image / video / document / audio inputs using the Volcengine Ark Responses API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine multimodal understanding")
    @PostMapping("/understanding")
    public ResponseEntity<JsonResult<ArkUnderstandingResponse>> understand(@RequestBody ArkUnderstandingRequest request) {
        return handle("volcengine understanding", () -> understandingService.understand(request));
    }

    /**
     * 图片理解
     * POST http://127.0.0.1:9003/volcengine/understanding/image
     *
     * <pre>
     * {"prompt":"表格中列出了多少颗行星？","images":[{"url":"https://x/planet.png"}]}
     * </pre>
     */
    @Operation(summary = "Volcengine Image Understanding", description = "Analyze images using the Volcengine Ark Responses API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine image understanding")
    @PostMapping("/understanding/image")
    public ResponseEntity<JsonResult<ArkUnderstandingResponse>> image(@RequestBody ArkUnderstandingRequest request) {
        return handle("volcengine image understanding", () -> {
            requireImages(request);
            return understandingService.understand(request);
        });
    }

    /**
     * 视频理解
     * POST http://127.0.0.1:9003/volcengine/understanding/video
     *
     * <pre>
     * {"prompt":"描述视频中人物的动作","videos":[{"url":"https://x/demo.mp4","fps":1}]}
     * </pre>
     */
    @Operation(summary = "Volcengine Video Understanding", description = "Analyze videos using the Volcengine Ark Responses API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine video understanding")
    @PostMapping("/understanding/video")
    public ResponseEntity<JsonResult<ArkUnderstandingResponse>> video(@RequestBody ArkUnderstandingRequest request) {
        return handle("volcengine video understanding", () -> {
            requireVideos(request);
            return understandingService.understand(request);
        });
    }

    /**
     * 文档理解（PDF）
     * POST http://127.0.0.1:9003/volcengine/understanding/document
     *
     * <pre>
     * {"prompt":"按段落给出文档中的文字内容","documents":[{"url":"https://x/demo.pdf"}]}
     * </pre>
     */
    @Operation(summary = "Volcengine Document Understanding", description = "Analyze PDF documents using the Volcengine Ark Responses API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine document understanding")
    @PostMapping("/understanding/document")
    public ResponseEntity<JsonResult<ArkUnderstandingResponse>> document(@RequestBody ArkUnderstandingRequest request) {
        return handle("volcengine document understanding", () -> {
            requireDocuments(request);
            return understandingService.understand(request);
        });
    }

    /**
     * 音频理解
     * POST http://127.0.0.1:9003/volcengine/understanding/audio
     *
     * <pre>
     * {"prompt":"转写这段音频","audios":[{"url":"https://x/demo.mp3"}]}
     * </pre>
     */
    @Operation(summary = "Volcengine Audio Understanding", description = "Analyze audio using the Volcengine Ark Responses API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine audio understanding")
    @PostMapping("/understanding/audio")
    public ResponseEntity<JsonResult<ArkUnderstandingResponse>> audio(@RequestBody ArkUnderstandingRequest request) {
        return handle("volcengine audio understanding", () -> {
            requireAudios(request);
            return understandingService.understand(request);
        });
    }

    // =====================================================================================
    // 内部辅助
    // =====================================================================================

    private static void requireImages(ArkUnderstandingRequest request) {
        org.springframework.util.Assert.isTrue(request != null && request.getImages() != null
                && !request.getImages().isEmpty(), "images must not be empty");
    }

    private static void requireVideos(ArkUnderstandingRequest request) {
        org.springframework.util.Assert.isTrue(request != null && request.getVideos() != null
                && !request.getVideos().isEmpty(), "videos must not be empty");
    }

    private static void requireDocuments(ArkUnderstandingRequest request) {
        org.springframework.util.Assert.isTrue(request != null && request.getDocuments() != null
                && !request.getDocuments().isEmpty(), "documents must not be empty");
    }

    private static void requireAudios(ArkUnderstandingRequest request) {
        org.springframework.util.Assert.isTrue(request != null && request.getAudios() != null
                && !request.getAudios().isEmpty(), "audios must not be empty");
    }

    /**
     * 统一处理：debug 开关 → api key → 调用 → 异常映射。
     */
    private <T> ResponseEntity<JsonResult<T>> handle(String action, java.util.function.Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine understanding service is not available", 500, null));
        }
        if (!understandingService.isAvailable()) {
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
}
