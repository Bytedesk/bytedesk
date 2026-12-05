/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.rerank;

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
 * 智谱 文本重排序 接口
 * https://docs.bigmodel.cn/api-reference/模型-api/文本重排序
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/rerank")
@RequiredArgsConstructor
public class ZhipuaiRerankRestController {

    private final ZhipuaiRerankService rerankService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 文本重排序
     * POST http://127.0.0.1:9003/zhipuai/rerank
     *
     * <pre>
     * {"model":"rerank","query":"查询候选文本A","top_n":4,"documents":["需要打分的候选文本A","需要打分的候选文本B"],"return_documents":true}
     * </pre>
     */
    @Operation(summary = "Zhipuai Rerank", description = "Rerank documents by relevance to the query using Zhipuai API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai rerank")
    @PostMapping
    public ResponseEntity<JsonResult<ZhipuaiRerankResponse>> rerank(@RequestBody ZhipuaiRerankRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai rerank service is not available", 500, null));
        }
        if (!rerankService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(rerankService.rerank(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai rerank request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai rerank", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
