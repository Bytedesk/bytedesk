/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.model;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import com.bytedesk.ai.provider.volcengine.model.ArkModelCatalog.Model;
import com.bytedesk.ai.provider.volcengine.model.ArkModelCatalog.OpenApiResponse;
import com.bytedesk.core.annotation.ActionAnnotation;
import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.constant.I18Consts;
import com.bytedesk.core.utils.JsonResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 方舟模型查询调试接口：{@code /volcengine/models/*}，仅在 {@code bytedesk.debug=true} 时可用。
 *
 * <p>目录查询公开无需鉴权；{@code /openapi/*} 管控面接口需配置
 * {@code spring.ai.volcengine.openapi.access-key / secret-key}。</p>
 */
@Slf4j
@RestController
@RequestMapping("/volcengine/models")
@RequiredArgsConstructor
@Tag(name = "Volcengine Model", description = "Volcengine Ark model catalog + control-plane OpenAPI (AK/SK)")
public class ArkModelController {

    private final ArkModelService modelService;

    private final BytedeskProperties bytedeskProperties;

    /** 完整目录：GET /volcengine/models/catalog */
    @Operation(summary = "Model catalog", description = "Public model catalog from ark.volcengine.com/models.json (cached 1h)")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine model catalog")
    @GetMapping("/catalog")
    public ResponseEntity<JsonResult<ArkModelCatalog>> catalog(
            @RequestParam(required = false, defaultValue = "false") boolean refresh) {
        return handle("volcengine model catalog", () -> modelService.getCatalog(refresh));
    }

    /** 搜索：GET /volcengine/models?domain=LLM&taskType=Chat&vendor=字节跳动&keyword=seed */
    @Operation(summary = "Search models", description = "Filter catalog by domain / taskType / vendor / keyword")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine search models")
    @GetMapping
    public ResponseEntity<JsonResult<List<Model>>> search(
            @RequestParam(required = false) String domain,
            @RequestParam(required = false) String taskType,
            @RequestParam(required = false) String vendor,
            @RequestParam(required = false) String keyword) {
        return handle("volcengine search models", () -> modelService.search(domain, taskType, vendor, keyword));
    }

    /** 按 ID 查询：GET /volcengine/models/{modelName} */
    @Operation(summary = "Get model", description = "Look up a single model by id in the catalog")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get model")
    @GetMapping("/{modelName}")
    public ResponseEntity<JsonResult<Model>> get(@PathVariable String modelName) {
        return handle("volcengine get model", () -> modelService.getModel(modelName));
    }

    // =====================================================================================
    // 管控面 OpenAPI（需 AK/SK）
    // =====================================================================================

    /** 推理接入点列表：GET /volcengine/models/openapi/endpoints */
    @Operation(summary = "List endpoints (OpenAPI)", description = "ListEndpoints via control-plane OpenAPI; requires AK/SK")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list endpoints")
    @GetMapping("/openapi/endpoints")
    public ResponseEntity<JsonResult<OpenApiResponse>> listEndpoints(
            @RequestParam(required = false) Integer pageNumber,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String filterName) {
        return handleOpenApi("volcengine list endpoints",
                () -> modelService.listEndpoints(pageNumber, pageSize, filterName));
    }

    /** 推理接入点详情：GET /volcengine/models/openapi/endpoints/{endpointId} */
    @Operation(summary = "Get endpoint (OpenAPI)", description = "GetEndpoint via control-plane OpenAPI; requires AK/SK")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_QUERY_DETAIL,
            description = "volcengine get endpoint")
    @GetMapping("/openapi/endpoints/{endpointId}")
    public ResponseEntity<JsonResult<OpenApiResponse>> getEndpoint(@PathVariable String endpointId) {
        return handleOpenApi("volcengine get endpoint", () -> modelService.getEndpoint(endpointId));
    }

    /** API Key 列表：GET /volcengine/models/openapi/api-keys */
    @Operation(summary = "List API keys (OpenAPI)", description = "ListApiKey via control-plane OpenAPI; requires AK/SK")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list api keys")
    @GetMapping("/openapi/api-keys")
    public ResponseEntity<JsonResult<OpenApiResponse>> listApiKeys(
            @RequestParam(required = false) Integer pageNumber,
            @RequestParam(required = false) Integer pageSize) {
        return handleOpenApi("volcengine list api keys", () -> modelService.listApiKeys(pageNumber, pageSize));
    }

    /** 批量推理任务：GET /volcengine/models/openapi/batch-inference-tasks */
    @Operation(summary = "List batch inference tasks (OpenAPI)",
            description = "ListBatchInferenceTasks via control-plane OpenAPI; requires AK/SK")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine list batch inference tasks")
    @GetMapping("/openapi/batch-inference-tasks")
    public ResponseEntity<JsonResult<OpenApiResponse>> listBatchInferenceTasks(
            @RequestParam(required = false) Integer pageNumber,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String filterStatus) {
        return handleOpenApi("volcengine list batch inference tasks",
                () -> modelService.listBatchInferenceTasks(pageNumber, pageSize, filterStatus));
    }

    /** 通用 GET：GET /volcengine/models/openapi?action=ListEndpoints */
    @Operation(summary = "Generic OpenAPI GET", description = "Pass-through any control-plane Action with query params")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_SEARCH,
            description = "volcengine openapi get")
    @GetMapping("/openapi")
    public ResponseEntity<JsonResult<OpenApiResponse>> openApiGet(
            @RequestParam String action,
            @RequestParam Map<String, String> params) {
        Map<String, String> query = new java.util.HashMap<>(params);
        query.remove("action");
        return handleOpenApi("volcengine openapi " + action, () -> modelService.call(action, query));
    }

    /** 通用 POST：POST /volcengine/models/openapi/{action} */
    @Operation(summary = "Generic OpenAPI POST", description = "Pass-through any control-plane Action with JSON body")
    @ActionAnnotation(title = I18Consts.I18N_LLM_PROVIDER, action = I18Consts.I18N_ACTION_CREATE,
            description = "volcengine openapi post")
    @PostMapping("/openapi/{action}")
    public ResponseEntity<JsonResult<OpenApiResponse>> openApiPost(
            @PathVariable String action,
            @RequestBody(required = false) Map<String, Object> body) {
        return handleOpenApi("volcengine openapi " + action, () -> modelService.callPost(action, body));
    }

    // =====================================================================================
    // 内部辅助
    // =====================================================================================

    private <T> ResponseEntity<JsonResult<T>> handle(String action, Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine model service is not available", 500, null));
        }
        try {
            return ResponseEntity.ok(JsonResult.success(supplier.get()));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid {} request: {}", action, e.getMessage());
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 400, null));
        } catch (RestClientException e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        } catch (Exception e) {
            log.error("Error calling {}", action, e);
            return ResponseEntity.ok(JsonResult.error(e.getMessage(), 500, null));
        }
    }

    private <T> ResponseEntity<JsonResult<T>> handleOpenApi(String action, Supplier<T> supplier) {
        if (!Boolean.TRUE.equals(bytedeskProperties.getDebug())) {
            return ResponseEntity.ok(JsonResult.error("Volcengine model service is not available", 500, null));
        }
        if (!modelService.isOpenApiAvailable()) {
            return ResponseEntity.ok(JsonResult.error(
                    "Volcengine OpenAPI access-key / secret-key are not configured", 500, null));
        }
        return handle(action, supplier);
    }
}
