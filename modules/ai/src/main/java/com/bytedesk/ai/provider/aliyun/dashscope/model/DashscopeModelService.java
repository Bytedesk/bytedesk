/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.model;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriBuilder;

import com.bytedesk.ai.provider.aliyun.AliyunAdminAccess;
import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DashScope 模型管理（E14–E18）：
 * <ul>
 * <li>E14 {@code GET /api/v1/models}：数组型参数（capabilities / features / providers / supports /
 *     deployment_methods / inference_providers）必须以<b>重复参数名</b>传递（{@code capabilities=TG&capabilities=Reasoning}），
 *     不能 join 成逗号；</li>
 * <li>E15/E16 {@code GET|POST /api/v1/models/limits}；</li>
 * <li>E17/E18 {@code GET|POST /api/v1/models/permissions}。</li>
 * </ul>
 *
 * <p>限流 / 授权的<b>修改</b>会改变共享上游账号的全局配置，仅组织管理员可用（规划 D11）。
 * 响应按上游结构透传。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/list-models
 * https://docs.bailian.console.aliyun.com/zh/model-studio/update-model-rate-limits
 * https://docs.bailian.console.aliyun.com/zh/model-studio/update-model-permissions
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeModelService {

    static final String MODELS_PATH = "/models";

    static final String LIMITS_PATH = "/models/limits";

    static final String PERMISSIONS_PATH = "/models/permissions";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    private final AliyunAdminAccess adminAccess;

    // ────────────────────────────── E14 模型列表 ──────────────────────────────

    public DashscopeModelRequests.Raw listModels(DashscopeModelRequests.ModelsQuery query) {
        AliyunConnection connection = require(query == null ? null : query.getProviderUid());
        String raw = get(connection, MODELS_PATH, uriBuilder -> {
            UriBuilder b = uriBuilder;
            b = text(b, "name", query == null ? null : query.getName());
            b = text(b, "model", query == null ? null : query.getModel());
            b = text(b, "language", query == null ? null : query.getLanguage());
            b = page(b, query == null ? null : query.getPageNo(), query == null ? null : query.getPageSize());
            if (query != null) {
                // repeated query parameter names: one "name=value" per element, never comma-joined
                b = repeated(b, "providers", query.getProviders());
                b = repeated(b, "capabilities", query.getCapabilities());
                b = repeated(b, "features", query.getFeatures());
                b = repeated(b, "inference_providers", query.getInferenceProviders());
                b = repeated(b, "supports", query.getSupports());
                b = repeated(b, "deployment_methods", query.getDeploymentMethods());
                if (query.getContextWindow() != null) {
                    b = b.queryParam("context_window", query.getContextWindow());
                }
                b = text(b, "service_site", query.getServiceSite());
            }
            return b.build();
        });
        return toRaw(raw);
    }

    // ────────────────────────────── E15 / E16 限流 ──────────────────────────────

    public DashscopeModelRequests.Raw listLimits(DashscopeModelRequests.LimitsQuery query) {
        AliyunConnection connection = require(query == null ? null : query.getProviderUid());
        String raw = get(connection, LIMITS_PATH, uriBuilder -> page(
                text(text(uriBuilder, "name", query == null ? null : query.getName()), "model",
                        query == null ? null : query.getModel()),
                query == null ? null : query.getPageNo(), query == null ? null : query.getPageSize()).build());
        return toRaw(raw);
    }

    /** 更新限流（管理员）。{@code models[]} 1~200 项；DELETE 时限流字段须全空。 */
    public DashscopeModelRequests.Raw updateLimits(DashscopeModelRequests.LimitUpdate request) {
        adminAccess.requireAdmin();
        if (request == null || request.getModels() == null || request.getModels().isEmpty()) {
            throw AliyunProviderException.invalid("models must contain 1~200 items");
        }
        if (request.getModels().size() > 200) {
            throw AliyunProviderException.invalid("models must contain at most 200 items");
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (DashscopeModelRequests.LimitItem item : request.getModels()) {
            if (item == null || !StringUtils.hasText(item.getModel())) {
                throw AliyunProviderException.invalid("models[].model must not be blank");
            }
            String operation = item.getOperationType();
            if (!"OVERLAY".equals(operation) && !"DELETE".equals(operation)) {
                throw AliyunProviderException.invalid("models[].operationType must be OVERLAY or DELETE");
            }
            if ("DELETE".equals(operation) && (item.getRequestLimit() != null || item.getUsageLimit() != null)) {
                throw AliyunProviderException.invalid("DELETE requires all rate limit fields to be empty");
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("model", item.getModel());
            map.put("operation_type", operation);
            putIfNonNull(map, "request_limit", item.getRequestLimit());
            putIfNonNull(map, "request_limit_period", item.getRequestLimitPeriod());
            putIfNonNull(map, "usage_limit", item.getUsageLimit());
            putIfNonNull(map, "usage_limit_period", item.getUsageLimitPeriod());
            items.add(map);
        }
        return post(require(request.getProviderUid()), LIMITS_PATH, Map.of("models", items));
    }

    // ────────────────────────────── E17 / E18 授权 ──────────────────────────────

    public DashscopeModelRequests.Raw listPermissions(DashscopeModelRequests.PermissionsQuery query) {
        AliyunConnection connection = require(query == null ? null : query.getProviderUid());
        String raw = get(connection, PERMISSIONS_PATH, uriBuilder -> {
            UriBuilder b = uriBuilder;
            b = text(b, "name", query == null ? null : query.getName());
            b = text(b, "model", query == null ? null : query.getModel());
            b = page(b, query == null ? null : query.getPageNo(), query == null ? null : query.getPageSize());
            b = text(b, "authorization_scope", query == null ? null : query.getAuthorizationScope());
            b = text(b, "action", query == null ? null : query.getAction());
            return b.build();
        });
        return toRaw(raw);
    }

    /**
     * 更新授权（管理员）。{@code models[]} 1~20 项 或 {@code access_all_entities} 为 OPEN / CLOSE / KEEP。
     * <b>注意</b>：微调授权字段官方参数表写 {@code finetune}、curl 示例写 {@code fine_tune}，本实现按参数表
     * 使用 {@code finetune}；接入时须用契约测试核验（规划 §2.2）。
     */
    public DashscopeModelRequests.Raw updatePermissions(DashscopeModelRequests.PermissionUpdate request) {
        adminAccess.requireAdmin();
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        boolean hasAll = StringUtils.hasText(request.getAccessAllEntities());
        boolean hasModels = request.getModels() != null && !request.getModels().isEmpty();
        if (!hasAll && !hasModels) {
            throw AliyunProviderException.invalid("either models (1~20 items) or accessAllEntities is required");
        }
        if (hasModels && request.getModels().size() > 20) {
            throw AliyunProviderException.invalid("models must contain at most 20 items");
        }
        if (hasAll && !List.of("OPEN", "CLOSE", "KEEP").contains(request.getAccessAllEntities())) {
            throw AliyunProviderException.invalid("accessAllEntities must be OPEN, CLOSE or KEEP");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (hasAll) {
            body.put("access_all_entities", request.getAccessAllEntities());
        }
        if (hasModels) {
            List<Map<String, Object>> items = new ArrayList<>();
            for (DashscopeModelRequests.PermissionItem item : request.getModels()) {
                if (item == null || !StringUtils.hasText(item.getModel())) {
                    throw AliyunProviderException.invalid("models[].model must not be blank");
                }
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("model", item.getModel());
                putIfNonNull(map, "inference", item.getInference());
                putIfNonNull(map, "finetune", item.getFinetune());
                putIfNonNull(map, "deploy", item.getDeploy());
                items.add(map);
            }
            body.put("models", items);
        }
        return post(require(request.getProviderUid()), PERMISSIONS_PATH, body);
    }

    // ────────────────────────────── 内部 ──────────────────────────────

    private AliyunConnection require(String providerUid) {
        return support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, providerUid, DashScopeBaseUrlSupport::normalize);
    }

    private static String get(AliyunConnection connection, String path,
            java.util.function.Function<UriBuilder, java.net.URI> uri) {
        try {
            return connection.restClient().get()
                    // baseUrl is already normalized to .../api/v1; the UriBuilder function must prepend the
                    // resource path itself (a bare query-only builder would drop it).
                    .uri(uriBuilder -> uri.apply(uriBuilder.path(path)))
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    private static DashscopeModelRequests.Raw post(AliyunConnection connection, String path, Map<String, Object> body) {
        try {
            String raw = connection.restClient().post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toRaw(raw);
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    static DashscopeModelRequests.Raw toRaw(String raw) {
        try {
            JsonNode root = MAPPER.readTree(raw);
            DashscopeModelRequests.Raw result = new DashscopeModelRequests.Raw();
            result.setRequestId(root.hasNonNull("request_id") ? root.get("request_id").asText() : null);
            if (root.has("output") && root.get("output").isObject()) {
                result.setOutput(MAPPER.convertValue(root.get("output"),
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
                        }));
            }
            if (root.has("data") && root.get("data").isArray()) {
                result.setData(MAPPER.convertValue(root.get("data"),
                        new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, Object>>>() {
                        }));
            }
            return result;
        } catch (Exception e) {
            throw new AliyunProviderException(AliyunProviderException.Kind.UPSTREAM_SERVER,
                    "Could not parse model management response", e);
        }
    }

    private static UriBuilder text(UriBuilder b, String name, String value) {
        return StringUtils.hasText(value) ? b.queryParam(name, value) : b;
    }

    private static UriBuilder page(UriBuilder b, Integer pageNo, Integer pageSize) {
        return b.queryParam("page_no", pageNo == null || pageNo < 1 ? 1 : pageNo)
                .queryParam("page_size", pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100));
    }

    /** 数组参数：每个元素一个同名 query 参数（官方 curl 用多个 -d）。 */
    static UriBuilder repeated(UriBuilder b, String name, List<String> values) {
        if (values == null) {
            return b;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                b = b.queryParam(name, value);
            }
        }
        return b;
    }

    private static void putIfNonNull(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }
}
