/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.websearch;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 网络搜索 接口
 * https://docs.bigmodel.cn/api-reference/工具-api/网络搜索
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/web-search")
@RequiredArgsConstructor
public class ZhipuaiWebSearchRestController {

    private final ZhipuaiWebSearchService webSearchService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 网络搜索
     * POST http://127.0.0.1:9003/zhipuai/web-search
     *
     * <pre>
     * {"search_engine":"search_pro","search_query":"搜索2025年4月的财经新闻","count":15,"search_domain_filter":"www.sohu.com","search_recency_filter":"noLimit","content_size":"high"}
     * </pre>
     */
    @Operation(summary = "Zhipuai Web Search", description = "Search the web via Zhipuai Web Search API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai web search")
    @PostMapping
    public ResponseEntity<JsonResult<ZhipuaiWebSearchResponse>> search(@RequestBody ZhipuaiWebSearchRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai web search service is not available", 500, null));
        }
        if (!webSearchService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(webSearchService.search(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai web search request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai web search", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
