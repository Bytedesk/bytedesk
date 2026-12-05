/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:51:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.ocr;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 OCR 接口
 * https://docs.bigmodel.cn/api-reference/工具-api/ocr-服务
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/ocr")
@RequiredArgsConstructor
public class ZhipuaiOcrRestController {

    private final ZhipuaiOcrService ocrService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * OCR 识别（multipart/form-data）
     * POST http://127.0.0.1:9003/zhipuai/ocr
     *
     * <pre>
     * curl --location --request POST 'http://127.0.0.1:9003/zhipuai/ocr' \
     *   --form 'file=@example.png' \
     *   --form 'tool_type=hand_write' \
     *   --form 'language_type=CHN_ENG' \
     *   --form 'probability=true'
     * </pre>
     *
     * @param file         待识别图片（PNG / JPG / JPEG / BMP，8M 内），必填
     * @param toolType     识别工具类型，固定 hand_write，必填
     * @param languageType 语言类型，可选，默认 CHN_ENG
     * @param probability  是否返回置信度，可选，默认 false
     */
    @Operation(summary = "Zhipuai OCR", description = "Recognize text in an image via Zhipuai OCR API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai ocr")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<ZhipuaiOcrResponse>> recognize(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "tool_type", required = false) String toolType,
            @RequestParam(value = "language_type", required = false) String languageType,
            @RequestParam(value = "probability", required = false) Boolean probability) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai OCR service is not available", 500, null));
        }
        if (!ocrService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            };
            return ResponseEntity.ok(JsonResult.success(
                    ocrService.recognize(resource, file.getOriginalFilename(), toolType, languageType, probability)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai OCR request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai OCR", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
