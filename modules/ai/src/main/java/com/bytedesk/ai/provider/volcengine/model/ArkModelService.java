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

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.volcengine.model.ArkModelCatalog.Model;
import com.bytedesk.ai.provider.volcengine.model.ArkModelCatalog.OpenApiResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 方舟模型查询服务
 *
 * <p>两部分能力：</p>
 * <ol>
 * <li><b>公开模型目录</b>：抓取 {@code https://ark.volcengine.com/models.json}（无需鉴权），本地缓存 1 小时，
 *     支持按 domain / taskType / vendor / 关键字过滤；</li>
 * <li><b>管控面 OpenAPI</b>（需 AK/SK）：推理接入点 / API Key / 批量推理任务等，经 {@link ArkOpenApiClient} V4 签名调用，
 *     未配置时 {@link #isOpenApiAvailable()} 为 false。</li>
 * </ol>
 *
 * <p>文档：模型列表 https://console.volcengine.com/ark/region:cn-beijing/docs/model-list ，
 * 管理模型单元 https://console.volcengine.com/ark/region:cn-beijing/docs/manage-model-units 。</p>
 */
@Slf4j
@Service
public class ArkModelService {

    /** 公开模型目录地址 */
    public static final String CATALOG_URL = "https://ark.volcengine.com/models.json";

    /** 目录缓存有效期 */
    static final Duration CATALOG_TTL = Duration.ofHours(1);

    private final RestClient restClient;

    private final ObjectMapper objectMapper;

    private final ArkOpenApiClient openApiClient;

    /** 缓存：目录 + 抓取时间戳 */
    private volatile ArkModelCatalog cachedCatalog;

    private volatile long cachedAtMillis;

    public ArkModelService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.volcengine.openapi.access-key:}") String accessKey,
            @Value("${spring.ai.volcengine.openapi.secret-key:}") String secretKey,
            @Value("${spring.ai.volcengine.openapi.host:}") String openApiHost) {
        this.objectMapper = new ObjectMapper();
        this.restClient = restClientBuilder
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.openApiClient = StringUtils.hasText(openApiHost)
                ? new ArkOpenApiClient(accessKey, secretKey, openApiHost)
                : new ArkOpenApiClient(accessKey, secretKey);
    }

    /** 管控面 OpenAPI 是否可用（已配置 AK/SK） */
    public boolean isOpenApiAvailable() {
        return openApiClient.isAvailable();
    }

    // =====================================================================================
    // 公开模型目录
    // =====================================================================================

    /** 获取完整模型目录（带缓存）。 */
    public ArkModelCatalog getCatalog() {
        return getCatalog(false);
    }

    /**
     * 获取模型目录。
     *
     * @param refresh 是否强制刷新缓存
     */
    public ArkModelCatalog getCatalog(boolean refresh) {
        long now = System.currentTimeMillis();
        ArkModelCatalog cached = cachedCatalog;
        if (!refresh && cached != null && now - cachedAtMillis < CATALOG_TTL.toMillis()) {
            return cached;
        }
        synchronized (this) {
            cached = cachedCatalog;
            if (!refresh && cached != null && now - cachedAtMillis < CATALOG_TTL.toMillis()) {
                return cached;
            }
            String raw = restClient.get().uri(CATALOG_URL).retrieve().body(String.class);
            try {
                ArkModelCatalog catalog = objectMapper.readValue(raw, ArkModelCatalog.class);
                cachedCatalog = catalog;
                cachedAtMillis = System.currentTimeMillis();
                log.debug("Volcengine model catalog refreshed: {} models, generatedAt={}",
                        catalog.getModels() != null ? catalog.getModels().size() : 0, catalog.getGeneratedAt());
                return catalog;
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Failed to parse volcengine model catalog", e);
            }
        }
    }

    /**
     * 按条件过滤模型。
     *
     * @param domain   领域：LLM / Embedding / Audio / ComputerVision（大小写不敏感），可为空
     * @param taskType 任务类型：Chat / TextEmbedding / TextToImage / TextToVideo / SpeechToText ...，可为空
     * @param vendor   厂商（大小写不敏感、支持包含匹配），可为空
     * @param keyword  关键字，匹配 name / displayName / summary / tags，可为空
     */
    public List<Model> search(String domain, String taskType, String vendor, String keyword) {
        ArkModelCatalog catalog = getCatalog();
        if (catalog.getModels() == null) {
            return List.of();
        }
        String d = lower(domain);
        String t = lower(taskType);
        String v = lower(vendor);
        String k = lower(keyword);
        return catalog.getModels().stream()
                .filter(m -> d == null || (m.getDomains() != null
                        && m.getDomains().stream().anyMatch(x -> x.toLowerCase(Locale.ROOT).equals(d))))
                .filter(m -> t == null || (m.getTaskTypes() != null
                        && m.getTaskTypes().stream().anyMatch(x -> x.toLowerCase(Locale.ROOT).equals(t))))
                .filter(m -> v == null || (m.getVendor() != null && m.getVendor().toLowerCase(Locale.ROOT).contains(v)))
                .filter(m -> k == null || matchesKeyword(m, k))
                .toList();
    }

    /** 按 ID 查询单个模型（目录视角）。 */
    public Model getModel(String modelName) {
        Assert.hasText(modelName, "modelName must not be blank");
        ArkModelCatalog catalog = getCatalog();
        if (catalog.getModels() == null) {
            return null;
        }
        return catalog.getModels().stream()
                .filter(m -> modelName.equals(m.getName())
                        || (m.getName() != null && m.getName().equalsIgnoreCase(modelName)))
                .findFirst()
                .orElse(null);
    }

    private static boolean matchesKeyword(Model m, String k) {
        return contains(m.getName(), k) || contains(m.getDisplayName(), k) || contains(m.getSummary(), k)
                || (m.getTags() != null && m.getTags().stream().anyMatch(tag -> contains(tag, k)));
    }

    private static boolean contains(String value, String k) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(k);
    }

    private static String lower(String value) {
        return StringUtils.hasText(value) ? value.trim().toLowerCase(Locale.ROOT) : null;
    }

    // =====================================================================================
    // 管控面 OpenAPI（需 AK/SK）
    // =====================================================================================

    /** 推理接入点列表（ListEndpoints）。 */
    public OpenApiResponse listEndpoints(Integer pageNumber, Integer pageSize, String filterName) {
        Map<String, String> query = new java.util.HashMap<>();
        if (pageNumber != null) query.put("PageNumber", String.valueOf(pageNumber));
        if (pageSize != null) query.put("PageSize", String.valueOf(pageSize));
        if (StringUtils.hasText(filterName)) query.put("FilterName", filterName);
        return call("ListEndpoints", query);
    }

    /** 推理接入点详情（GetEndpoint）。 */
    public OpenApiResponse getEndpoint(String endpointId) {
        Assert.hasText(endpointId, "endpointId must not be blank");
        return callPost("GetEndpoint", Map.of("Id", endpointId));
    }

    /** API Key 列表（ListApiKey）。 */
    public OpenApiResponse listApiKeys(Integer pageNumber, Integer pageSize) {
        Map<String, String> query = new java.util.HashMap<>();
        if (pageNumber != null) query.put("PageNumber", String.valueOf(pageNumber));
        if (pageSize != null) query.put("PageSize", String.valueOf(pageSize));
        return call("ListApiKey", query);
    }

    /** 批量推理任务列表（ListBatchInferenceTasks）。 */
    public OpenApiResponse listBatchInferenceTasks(Integer pageNumber, Integer pageSize, String filterStatus) {
        Map<String, String> query = new java.util.HashMap<>();
        if (pageNumber != null) query.put("PageNumber", String.valueOf(pageNumber));
        if (pageSize != null) query.put("PageSize", String.valueOf(pageSize));
        if (StringUtils.hasText(filterStatus)) query.put("FilterStatus", filterStatus);
        return call("ListBatchInferenceTasks", query);
    }

    /** 通用 GET 调用：透传任意 Action 与查询参数。 */
    public OpenApiResponse call(String action, Map<String, String> query) {
        return openApiClient.get(action, null, query);
    }

    /** 通用 POST 调用：透传任意 Action 与业务参数。 */
    public OpenApiResponse callPost(String action, Map<String, Object> body) {
        return openApiClient.post(action, body);
    }
}
