/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.tool;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.provider.deepseek.DeepseekApiException;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek 网页抓取接口
 * https://api-docs.deepseek.com/zh-cn/api/fetch/
 *
 * <p>
 * 仅在 {@code bytedesk.debug=true} 时可用；上游 {@code POST /v1/tools/fetch}，
 * 返回页面标题与 Markdown 正文。抓不到可用正文时上游 404，透传到 {@code JsonResult.code}。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/tools/fetch")
@RequiredArgsConstructor
public class DeepseekFetchRestController {

    private final DeepseekFetchService fetchService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 网页抓取
     * POST http://127.0.0.1:9003/deepseek/tools/fetch
     *
     * <pre>
     * curl --request POST 'http://127.0.0.1:9003/deepseek/tools/fetch' \
     *   --header 'Content-Type: application/json' \
     *   --data '{"url":"https://api-docs.deepseek.com/zh-cn/"}'
     * </pre>
     *
     * @param request {@code url} 必填（含 host 的 http/https，≤8192，不含用户名密码）
     * @param providerUid 可选
     */
    @Operation(summary = "Deepseek Web Fetch", description = "Fetch a web page as Markdown via DeepSeek /v1/tools/fetch")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "deepseek web fetch")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<JsonResult<DeepseekFetchResponse>> fetch(
            @RequestBody DeepseekFetchRequest request,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek fetch service is not available", 500, null));
        }
        if (!fetchService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(fetchService.fetch(request, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek fetch request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek fetch failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error calling deepseek fetch", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
