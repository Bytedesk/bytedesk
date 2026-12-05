/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.response;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 Response API 接口
 * https://docs.bigmodel.cn/api-reference/response/创建-response
 * https://docs.bigmodel.cn/cn/guide/develop/responses/introduction
 *
 * <p>
 * 所有接口仅在 {@code bytedesk.debug=true} 时可用。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/zhipuai/response")
@RequiredArgsConstructor
public class ZhipuaiResponseRestController {

    private final ZhipuaiResponseService responseService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 创建 Response
     * POST http://127.0.0.1:9003/zhipuai/response
     *
     * <p>
     * {@code stream=false}（默认）时同步返回 {@code JsonResult<ZhipuaiResponse>}；
     * {@code stream=true} 时返回 {@code text/event-stream}，每条 SSE data 为智谱原始事件 JSON，
     * 结束以 {@code response.completed / failed / incomplete / error} 为准，不发送 {@code data: [DONE]}。
     * </p>
     *
     * <pre>
     * {"model":"glm-5.3","input":"用一句话介绍智谱 GLM。","store":true}
     * </pre>
     */
    @Operation(summary = "Zhipuai Create Response", description = "Create a model response via Zhipuai Response API (JSON or SSE when stream=true)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "zhipuai create response")
    @PostMapping
    public Object create(@RequestBody ZhipuaiResponseCreateRequest request) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai response service is not available", 500, null));
        }
        if (!responseService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        boolean streaming = request != null && Boolean.TRUE.equals(request.getStream());
        try {
            if (streaming) {
                // SseEmitter 由 Spring MVC 异步写出；参数校验在 createStream 内完成，失败时以 500 结束流
                return responseService.createStreamToEmitter(request, 0L);
            }
            return ResponseEntity.ok(JsonResult.success(responseService.create(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai response request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling zhipuai response", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 查询 Response（创建时须 store=true）
     * GET http://127.0.0.1:9003/zhipuai/response/{responseId}
     */
    @Operation(summary = "Zhipuai Retrieve Response", description = "Retrieve a stored response by id via Zhipuai Response API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai retrieve response")
    @GetMapping("/{responseId}")
    public ResponseEntity<JsonResult<ZhipuaiResponse>> retrieve(@PathVariable String responseId) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai response service is not available", 500, null));
        }
        if (!responseService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(responseService.retrieve(responseId)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai response id: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error retrieving zhipuai response {}", responseId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 查询输入项列表（创建时须 store=true）
     * GET http://127.0.0.1:9003/zhipuai/response/{responseId}/input-items?order=desc&limit=20&after=xxx
     *
     * @param order 排序方式 desc（默认）/ asc
     * @param limit 单页条数 1~100，默认 20
     * @param after 分页游标，取上一页 last_id；首页留空
     */
    @Operation(summary = "Zhipuai List Response Input Items", description = "List input items of a stored response via Zhipuai Response API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "zhipuai list response input items")
    @GetMapping("/{responseId}/input-items")
    public ResponseEntity<JsonResult<ZhipuaiResponseInputItemList>> listInputItems(
            @PathVariable String responseId,
            @RequestParam(value = "order", required = false) String order,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "after", required = false) String after) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai response service is not available", 500, null));
        }
        if (!responseService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(responseService.listInputItems(responseId, order, limit, after)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai response input items request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error listing zhipuai response input items {}", responseId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 删除 Response（创建时须 store=true）
     * DELETE http://127.0.0.1:9003/zhipuai/response/{responseId}
     */
    @Operation(summary = "Zhipuai Delete Response", description = "Delete a stored response by id via Zhipuai Response API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "zhipuai delete response")
    @DeleteMapping("/{responseId}")
    public ResponseEntity<JsonResult<ZhipuaiResponseDeleted>> delete(@PathVariable String responseId) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai response service is not available", 500, null));
        }
        if (!responseService.isAvailable()) {
            return ResponseEntity.ok(JsonResult.error("Zhipuai api key is not configured", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(responseService.delete(responseId)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid zhipuai response id: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error deleting zhipuai response {}", responseId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }
}
