/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.ocr;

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
 * DeepSeek OCR 接口
 * https://api-docs.deepseek.com/zh-cn/api/ocr/
 *
 * <p>
 * 仅在 {@code bytedesk.debug=true} 时可用。识别 PDF / Word / PowerPoint / 图片中的文字，按页返回；
 * 文件不存入 Files API，也不交给对话模型。参数错误 code=400；上游 400（无法解析）/ 408（上传过慢）/
 * 413（>100 MiB）透传状态码。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/tools/ocr")
@RequiredArgsConstructor
public class DeepseekOcrRestController {

    private final DeepseekOcrService ocrService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * OCR 识别（multipart/form-data）
     * POST http://127.0.0.1:9003/deepseek/tools/ocr
     *
     * <pre>
     * curl --request POST 'http://127.0.0.1:9003/deepseek/tools/ocr' \
     *   --form 'purpose=text_recognition' --form 'file=@document.pdf'
     * </pre>
     *
     * @param file 文件，必填（PDF / Word / PPT / 图片，≤100 MiB，≤1000 页），需带文件名
     * @param purpose text_recognition / rich_layout_recognition，必填
     * @param providerUid 可选
     */
    @Operation(summary = "Deepseek OCR", description = "Recognize text in PDF/Word/PowerPoint/images via DeepSeek /v1/tools/ocr, page by page")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "deepseek ocr")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JsonResult<DeepseekOcrResponse>> recognize(
            @RequestPart("file") MultipartFile file,
            @RequestParam("purpose") String purpose,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek OCR service is not available", 500, null));
        }
        if (!ocrService.isAvailable() && providerUid == null) {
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
                    JsonResult.success(ocrService.recognize(resource, file.getOriginalFilename(), purpose, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek OCR request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek OCR failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error calling deepseek OCR", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
