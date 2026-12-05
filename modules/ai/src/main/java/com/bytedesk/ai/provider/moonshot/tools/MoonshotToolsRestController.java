/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.tools;

import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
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
 * Kimi 工具接口（联网搜索 / 网页抓取 / 模型列表 / Token 估算 / 余额）
 * https://platform.kimi.com/docs/api/overview
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/moonshot/tools")
@RequiredArgsConstructor
public class MoonshotToolsRestController {

    private final MoonshotToolsService toolsService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 联网搜索 Basic
     * POST http://127.0.0.1:9003/moonshot/tools/search
     *
     * <pre>
     * {"text_query":"Kimi K2 模型 发布","limit":5,"timeout_seconds":10,"include_content":false}
     * </pre>
     */
    @Operation(summary = "Moonshot Web Search", description = "Search the web via Kimi /v1/tools/search (Basic)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "moonshot web search")
    @PostMapping("/search")
    public ResponseEntity<JsonResult<MoonshotSearchResponse>> search(@RequestBody MoonshotSearchRequest request) {
        return execute(() -> toolsService.search(request));
    }

    /**
     * 联网搜索 Pro
     * POST http://127.0.0.1:9003/moonshot/tools/search-pro
     *
     * <pre>
     * {"text_query":"Kimi K2 模型 发布","limit":5,"sites":["moonshot.cn","kimi.com"],"time_window":{"start":"2026-01","end":"2026-09"}}
     * </pre>
     */
    @Operation(summary = "Moonshot Web Search Pro", description = "Search the web via Kimi /v1/tools/search_pro with site and time-window constraints")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "moonshot web search pro")
    @PostMapping("/search-pro")
    public ResponseEntity<JsonResult<MoonshotSearchResponse>> searchPro(@RequestBody MoonshotSearchRequest request) {
        return execute(() -> toolsService.searchPro(request));
    }

    /**
     * 网页抓取
     * POST http://127.0.0.1:9003/moonshot/tools/fetch
     *
     * <pre>
     * {"url":"https://platform.kimi.com/docs/api/overview"}
     * </pre>
     */
    @Operation(summary = "Moonshot Fetch", description = "Fetch a web page as Markdown via Kimi /v1/tools/fetch")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "moonshot fetch")
    @PostMapping("/fetch")
    public ResponseEntity<JsonResult<MoonshotFetchRequest.FetchResponse>> fetch(@RequestBody MoonshotFetchRequest request) {
        return execute(() -> toolsService.fetch(request.getUrl()));
    }

    /**
     * 列出模型
     * GET http://127.0.0.1:9003/moonshot/tools/models
     */
    @Operation(summary = "Moonshot List Models", description = "List available Kimi models via /v1/models")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "moonshot list models")
    @GetMapping("/models")
    public ResponseEntity<JsonResult<MoonshotModelListResponse>> listModels() {
        return execute(toolsService::listModels);
    }

    /**
     * 计算 Token
     * POST http://127.0.0.1:9003/moonshot/tools/estimate-token-count
     *
     * <pre>
     * {"model":"kimi-k3.1-pro","messages":[{"role":"user","content":"你好，1+1等于多少？"}]}
     * </pre>
     */
    @Operation(summary = "Moonshot Estimate Token Count", description = "Estimate token count via Kimi /v1/tokenizers/estimate-token-count")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "moonshot estimate token count")
    @PostMapping("/estimate-token-count")
    public ResponseEntity<JsonResult<MoonshotEstimateTokenRequest.EstimateTokenResponse>> estimateTokenCount(
            @RequestBody MoonshotEstimateTokenRequest request) {
        return execute(() -> toolsService.estimateTokenCount(request));
    }

    /**
     * 查询余额
     * GET http://127.0.0.1:9003/moonshot/tools/balance
     */
    @Operation(summary = "Moonshot Balance", description = "Query account balance via Kimi /v1/users/me/balance")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "moonshot balance")
    @GetMapping("/balance")
    public ResponseEntity<JsonResult<MoonshotBalanceResponse>> balance() {
        return execute(toolsService::balance);
    }

    private <T> ResponseEntity<JsonResult<T>> execute(Supplier<T> operation) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Moonshot tools service is not available", 500, null));
        }
        if (!toolsService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Moonshot api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(operation.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid Moonshot tools request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Moonshot tools request failed", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
