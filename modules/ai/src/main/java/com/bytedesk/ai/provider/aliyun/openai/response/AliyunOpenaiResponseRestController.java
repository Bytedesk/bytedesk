/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.response;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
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
 * 阿里云百炼 OpenAI 兼容 Responses API 接口（{@code /aliyun/openai/response/**}）。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-api-via-openai-responses
 * https://docs.bailian.console.aliyun.com/zh/model-studio/retrieve-a-response
 * https://docs.bailian.console.aliyun.com/zh/model-studio/delete-a-response
 * https://docs.bailian.console.aliyun.com/zh/model-studio/list-input-items
 *
 * <p>所有接口仅在 {@code bytedesk.debug=true} 时可用；{@code providerUid} 为空时走全局
 * {@code spring.ai.aliyun_openai.*} 配置，指定时按 {@code LlmProvider} 取 apiKey / baseUrl。
 * 业务侧请直接注入 {@link AliyunOpenaiResponseService}。</p>
 */
@Slf4j
@RestController
@RequestMapping("/aliyun/openai/response")
@RequiredArgsConstructor
public class AliyunOpenaiResponseRestController {

    private final AliyunOpenaiResponseService responseService;

    private final BytedeskProperties bytedeskProperties;

    /**
     * 创建 Response
     * POST http://127.0.0.1:9003/aliyun/openai/response
     *
     * <p>{@code stream=false}（默认）时同步返回 {@code JsonResult<AliyunOpenaiResponse>}；
     * {@code stream=true} 时返回 {@code text/event-stream}，每条 SSE data 为百炼原始事件 JSON，
     * 结束以 {@code response.completed / failed / incomplete / cancelled / error} 为准。</p>
     *
     * <pre>
     * {"model":"qwen3.8-flash","input":"你好","store":true}
     * </pre>
     */
    @Operation(summary = "Aliyun Openai Create Response", description = "Create a model response via Aliyun Bailian OpenAI-compatible Responses API (JSON or SSE when stream=true)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE, description = "aliyun openai create response")
    @PostMapping
    public Object create(@RequestBody AliyunOpenaiResponseCreateRequest request) {
        if (!isDebugEnabled()) {
            return serviceUnavailable();
        }
        String providerUid = request != null ? request.getProviderUid() : null;
        if (!responseService.isAvailable(providerUid)) {
            return notConfigured(providerUid);
        }
        boolean streaming = request != null && Boolean.TRUE.equals(request.getStream());
        try {
            if (streaming) {
                // SseEmitter 由 Spring MVC 异步写出；参数校验在 createStream 内完成，失败时以 500 结束流
                return responseService.createStreamToEmitter(request, 0L);
            }
            return ResponseEntity.ok(JsonResult.success(responseService.create(request)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid aliyun openai response request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error calling aliyun openai response", e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 检索 Response（创建时须 store=true）
     * GET http://127.0.0.1:9003/aliyun/openai/response/{responseId}?providerUid=
     */
    @Operation(summary = "Aliyun Openai Retrieve Response", description = "Retrieve a stored response by id via Aliyun Bailian Responses API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "aliyun openai retrieve response")
    @GetMapping("/{responseId}")
    public ResponseEntity<JsonResult<AliyunOpenaiResponse>> retrieve(
            @PathVariable String responseId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!isDebugEnabled()) {
            return serviceUnavailable();
        }
        if (!responseService.isAvailable(providerUid)) {
            return notConfigured(providerUid);
        }
        try {
            return ResponseEntity.ok(JsonResult.success(responseService.retrieve(responseId, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid aliyun openai response id: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error retrieving aliyun openai response {}", responseId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 获取输入项列表（创建时须 store=true）
     * GET http://127.0.0.1:9003/aliyun/openai/response/{responseId}/input-items?order=desc&limit=20&after=xxx
     *
     * @param order 排序方式 desc（默认）/ asc
     * @param limit 单页条数 1~100，默认 20
     * @param after 分页游标，取上一页 last_id；首页留空
     */
    @Operation(summary = "Aliyun Openai List Response Input Items", description = "List input items of a stored response via Aliyun Bailian Responses API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "aliyun openai list response input items")
    @GetMapping("/{responseId}/input-items")
    public ResponseEntity<JsonResult<AliyunOpenaiResponseInputItemList>> listInputItems(
            @PathVariable String responseId,
            @RequestParam(value = "providerUid", required = false) String providerUid,
            @RequestParam(value = "order", required = false) String order,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "after", required = false) String after) {
        if (!isDebugEnabled()) {
            return serviceUnavailable();
        }
        if (!responseService.isAvailable(providerUid)) {
            return notConfigured(providerUid);
        }
        try {
            return ResponseEntity.ok(JsonResult.success(
                    responseService.listInputItems(responseId, providerUid, order, limit, after)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid aliyun openai response input items request: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error listing aliyun openai response input items {}", responseId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 删除 Response（创建时须 store=true）
     * DELETE http://127.0.0.1:9003/aliyun/openai/response/{responseId}?providerUid=
     */
    @Operation(summary = "Aliyun Openai Delete Response", description = "Delete a stored response by id via Aliyun Bailian Responses API")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_DELETE, description = "aliyun openai delete response")
    @DeleteMapping("/{responseId}")
    public ResponseEntity<JsonResult<AliyunOpenaiResponseDeleted>> delete(
            @PathVariable String responseId,
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!isDebugEnabled()) {
            return serviceUnavailable();
        }
        if (!responseService.isAvailable(providerUid)) {
            return notConfigured(providerUid);
        }
        try {
            return ResponseEntity.ok(JsonResult.success(responseService.delete(responseId, providerUid)));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid aliyun openai response id: {}", e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (Exception e) {
            log.error("Error deleting aliyun openai response {}", responseId, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    /**
     * 当前生效的 Responses 端点与凭据来源，便于排查 provider / base-url 配置。
     * GET http://127.0.0.1:9003/aliyun/openai/response/config?providerUid=
     */
    @Operation(summary = "Aliyun Openai Response Config", description = "Show the effective Aliyun Bailian Responses API endpoint")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL, description = "aliyun openai response config")
    @GetMapping("/config")
    public ResponseEntity<JsonResult<Map<String, Object>>> config(
            @RequestParam(value = "providerUid", required = false) String providerUid) {
        if (!isDebugEnabled()) {
            return serviceUnavailable();
        }
        Map<String, Object> config = Map.of(
                "provider", "aliyun_openai",
                "providerUid", String.valueOf(providerUid),
                "endpoint", String.valueOf(responseService.resolveEndpoint(providerUid)),
                "available", responseService.isAvailable(providerUid));
        return ResponseEntity.ok(JsonResult.<Map<String, Object>>success(config));
    }

    private boolean isDebugEnabled() {
        return Boolean.TRUE.equals(bytedeskProperties.getDebug());
    }

    private <T> ResponseEntity<JsonResult<T>> serviceUnavailable() {
        return ResponseEntity.ok(JsonResult.error("Aliyun openai response service is not available", 500, null));
    }

    private <T> ResponseEntity<JsonResult<T>> notConfigured(String providerUid) {
        String message = StringUtils.hasText(providerUid)
                ? "aliyun_openai apiKey is not configured for provider " + providerUid
                : "aliyun_openai apiKey is not configured";
        return ResponseEntity.ok(JsonResult.error(message, 500, null));
    }
}
