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
 * DeepSeek 网页搜索接口
 * https://api-docs.deepseek.com/zh-cn/api/search/
 *
 * <p>
 * 仅在 {@code bytedesk.debug=true} 时可用；上游 {@code POST /v1/tools/search}。
 * 参数错误 code=400，上游错误透传状态码（402 余额不足、429 QPS 限制等）。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/deepseek/tools/search")
@RequiredArgsConstructor
public class DeepseekSearchRestController {

    private final DeepseekSearchService searchService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 网页搜索
     * POST http://127.0.0.1:9003/deepseek/tools/search
     *
     * <pre>
     * curl --request POST 'http://127.0.0.1:9003/deepseek/tools/search' \
     *   --header 'Content-Type: application/json' \
     *   --data '{"query":"DeepSeek API documentation","count":5,"need_content":false}'
     * </pre>
     *
     * @param request {@code query} 必填（1~128 字符，支持 site:/lang:/after:/before: 语法）；
     *                {@code count} 1~50 默认 10；{@code need_content} 是否返回正文
     * @param providerUid 可选，后台 provider 记录 uid
     */
    @Operation(summary = "Deepseek Web Search", description = "Search the web via DeepSeek /v1/tools/search")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "deepseek web search")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<JsonResult<DeepseekSearchResponse>> search(
            @RequestBody DeepseekSearchRequest request,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Deepseek search service is not available", 500, null));
        }
        if (!searchService.isAvailable() && providerUid == null) {
            return ResponseEntity.ok(JsonResult.error("Deepseek api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(searchService.search(request, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid deepseek search request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (DeepseekApiException e) {
            log.warn("DeepSeek search failed: status={}, message={}", e.getStatus(), e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), e.getStatus(), null));
        } catch (Exception e) {
            log.error("Error calling deepseek search", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
