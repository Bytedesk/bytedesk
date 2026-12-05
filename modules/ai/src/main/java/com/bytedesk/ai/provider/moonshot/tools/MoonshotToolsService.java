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

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.moonshot.MoonshotUrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Kimi 工具接口 REST 服务（联网搜索 Basic / Pro、网页抓取、模型列表、Token 估算、余额）
 * https://platform.kimi.com/docs/api/tools-search
 * https://platform.kimi.com/docs/api/tools-search-pro
 * https://platform.kimi.com/docs/api/tools-fetch
 * https://platform.kimi.com/docs/api/list-models
 * https://platform.kimi.com/docs/api/estimate
 * https://platform.kimi.com/docs/api/balance
 *
 * <p>
 * 封装 Kimi 开放平台除对话补全 / Responses / Files / Batch 外的辅助接口：
 * </p>
 * <pre>
 * POST {base-url}/tools/search                        联网搜索 Basic
 * POST {base-url}/tools/search_pro                    联网搜索 Pro
 * POST {base-url}/tools/fetch                         网页抓取
 * GET  {base-url}/models                              列出模型
 * POST {base-url}/tokenizers/estimate-token-count     计算 Token
 * GET  {base-url}/users/me/balance                    查询余额
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * base-url 取 {@code spring.ai.moonshot.base-url}，经 {@link MoonshotUrlUtils#normalizeBaseUrl}
 * 规范化；api-key 复用 {@code spring.ai.moonshot.api-key}。
 * </p>
 */
@Slf4j
@Service
public class MoonshotToolsService {

    /** 联网搜索 Basic 路径 */
    static final String SEARCH_PATH = "tools/search";

    /** 联网搜索 Pro 路径 */
    static final String SEARCH_PRO_PATH = "tools/search_pro";

    /** 网页抓取路径 */
    static final String FETCH_PATH = "tools/fetch";

    /** 列出模型路径 */
    static final String MODELS_PATH = "models";

    /** 计算 Token 路径 */
    static final String ESTIMATE_TOKEN_PATH = "tokenizers/estimate-token-count";

    /** 查询余额路径 */
    static final String BALANCE_PATH = "users/me/balance";

    /** time_window 日期格式：YYYY / YYYY-MM / YYYY-MM-DD */
    private static final Pattern TIME_WINDOW_PATTERN = Pattern.compile("^\\d{4}(-\\d{2}(-\\d{2})?)?$");

    /** sites 单条不能包含空白字符或括号 */
    private static final Pattern SITE_INVALID_PATTERN = Pattern.compile("[\\s()]");

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public MoonshotToolsService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.moonshot.base-url:}") String baseUrl,
            @Value("${spring.ai.moonshot.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.objectMapper = new ObjectMapper();
        this.restClient = restClientBuilder
                .baseUrl(MoonshotUrlUtils.normalizeBaseUrl(baseUrl))
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * 是否已配置 API Key（未配置时接口不可用，不会抛出异常）
     */
    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    // ────────────────────────────── 联网搜索 ──────────────────────────────

    /**
     * 联网搜索 Basic，返回标题 / 摘要 / 站点 / 链接等结构化搜索结果。
     * 请求成功且返回结果数大于 0 时计费一次。
     *
     * @param request 搜索请求（text_query 必填；不支持 sites / time_window）
     */
    public MoonshotSearchResponse search(MoonshotSearchRequest request) {
        validateSearch(request, false);
        requireAvailable();
        return parse(postJson(SEARCH_PATH, stripProOnlyFields(request)), MoonshotSearchResponse.class, "search");
    }

    /**
     * 便捷重载：Basic 搜索，使用默认条数与超时，不返回正文。
     */
    public MoonshotSearchResponse search(String textQuery) {
        MoonshotSearchRequest request = new MoonshotSearchRequest();
        request.setTextQuery(textQuery);
        return search(request);
    }

    /**
     * 联网搜索 Pro，支持站点与时间范围约束，并为每个结果返回结构化正文片段（chunks）。
     * 请求成功且返回结果数大于 0 时计费一次。
     *
     * @param request 搜索请求（text_query 必填；sites 最多 5 个；不支持 include_content）
     */
    public MoonshotSearchResponse searchPro(MoonshotSearchRequest request) {
        validateSearch(request, true);
        requireAvailable();
        return parse(postJson(SEARCH_PRO_PATH, stripBasicOnlyFields(request)), MoonshotSearchResponse.class, "search_pro");
    }

    /**
     * 便捷重载：Pro 搜索，指定站点与时间范围。
     */
    public MoonshotSearchResponse searchPro(String textQuery, List<String> sites,
            MoonshotSearchRequest.TimeWindow timeWindow) {
        MoonshotSearchRequest request = new MoonshotSearchRequest();
        request.setTextQuery(textQuery);
        request.setSites(sites);
        request.setTimeWindow(timeWindow);
        return searchPro(request);
    }

    /**
     * 网页抓取，返回页面标题与 Markdown 格式正文。仅支持 http / https 协议。
     * 请求成功且抓取到正文内容时计费一次。
     */
    public MoonshotFetchRequest.FetchResponse fetch(String url) {
        Assert.hasText(url, "url must not be blank");
        URI uri = URI.create(url.trim());
        String scheme = uri.getScheme();
        Assert.isTrue("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme),
                "only http and https URLs are supported");
        Assert.hasText(uri.getHost(), "url is missing host");
        requireAvailable();
        return parse(postJson(FETCH_PATH, new MoonshotFetchRequest(url.trim())),
                MoonshotFetchRequest.FetchResponse.class, "fetch");
    }

    // ────────────────────────────── 模型 / Token / 余额 ──────────────────────────────

    /**
     * 列出当前可用的模型及其 ID、上下文长度与能力标识。
     */
    public MoonshotModelListResponse listModels() {
        requireAvailable();
        return parse(authedGet(MODELS_PATH), MoonshotModelListResponse.class, "list models");
    }

    /**
     * 估算给定消息和模型所需的 Token 数量。输入结构与 chat completion 基本一致。
     *
     * @param request 估算请求（model / messages 必填）
     */
    public MoonshotEstimateTokenRequest.EstimateTokenResponse estimateTokenCount(MoonshotEstimateTokenRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getModel(), "model must not be blank");
        Assert.notEmpty(request.getMessages(), "messages must not be empty");
        for (Map<String, Object> message : request.getMessages()) {
            Assert.notNull(message, "messages must not contain null");
            Assert.hasText((String) message.get("role"), "message role must not be blank");
            Object content = message.get("content");
            Assert.notNull(content, "message content must not be null");
            if (content instanceof String text) {
                Assert.hasText(text, "message content must not be blank");
            }
        }
        requireAvailable();
        return parse(postJson(ESTIMATE_TOKEN_PATH, request),
                MoonshotEstimateTokenRequest.EstimateTokenResponse.class, "estimate token count");
    }

    /**
     * 便捷重载：估算纯文本对话的 Token 数量。
     */
    public int estimateTokenCount(String model, List<Map<String, Object>> messages) {
        MoonshotEstimateTokenRequest request = new MoonshotEstimateTokenRequest(model, messages);
        MoonshotEstimateTokenRequest.EstimateTokenResponse response = estimateTokenCount(request);
        Assert.notNull(response.getData(), "estimate token response data is null");
        Assert.notNull(response.getData().getTotalTokens(), "estimate token total_tokens is null");
        return response.getData().getTotalTokens();
    }

    /**
     * 查询当前账户的可用余额、代金券余额和现金余额（单位：人民币元）。
     */
    public MoonshotBalanceResponse balance() {
        requireAvailable();
        return parse(authedGet(BALANCE_PATH), MoonshotBalanceResponse.class, "balance");
    }

    // ────────────────────────────── 校验与请求 ──────────────────────────────

    /**
     * 按官方文档约束校验搜索参数。
     */
    static void validateSearch(MoonshotSearchRequest request, boolean pro) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getTextQuery(), "text_query must not be blank");
        if (request.getTimeoutSeconds() != null) {
            Assert.isTrue(request.getTimeoutSeconds() >= MoonshotSearchRequest.MIN_TIMEOUT_SECONDS
                    && request.getTimeoutSeconds() <= MoonshotSearchRequest.MAX_TIMEOUT_SECONDS,
                    "timeout_seconds must be between " + MoonshotSearchRequest.MIN_TIMEOUT_SECONDS + " and "
                            + MoonshotSearchRequest.MAX_TIMEOUT_SECONDS);
        }
        if (request.getLimit() != null) {
            Assert.isTrue(request.getLimit() >= MoonshotSearchRequest.MIN_LIMIT
                    && request.getLimit() <= MoonshotSearchRequest.MAX_LIMIT,
                    "limit must be between " + MoonshotSearchRequest.MIN_LIMIT + " and "
                            + MoonshotSearchRequest.MAX_LIMIT);
        }
        if (pro) {
            if (request.getSites() != null) {
                Assert.isTrue(request.getSites().size() <= MoonshotSearchRequest.MAX_SITES,
                        "sites must contain at most " + MoonshotSearchRequest.MAX_SITES + " entries");
                for (String site : request.getSites()) {
                    Assert.hasText(site, "site must not be blank");
                    Assert.isTrue(!SITE_INVALID_PATTERN.matcher(site).find(),
                            "site must not contain whitespace or parentheses");
                }
            }
            if (request.getTimeWindow() != null) {
                checkTimeWindow("time_window.start", request.getTimeWindow().getStart());
                checkTimeWindow("time_window.end", request.getTimeWindow().getEnd());
            }
        }
    }

    private static void checkTimeWindow(String field, String value) {
        if (value == null) {
            return;
        }
        Assert.isTrue(TIME_WINDOW_PATTERN.matcher(value).matches(),
                field + " is invalid, expect YYYY / YYYY-MM / YYYY-MM-DD");
    }

    /** Basic 不支持 sites / time_window，避免透传未声明字段导致 400 */
    private static MoonshotSearchRequest stripProOnlyFields(MoonshotSearchRequest request) {
        MoonshotSearchRequest copy = new MoonshotSearchRequest();
        copy.setTextQuery(request.getTextQuery());
        copy.setTimeoutSeconds(request.getTimeoutSeconds());
        copy.setLimit(request.getLimit());
        copy.setIncludeContent(request.getIncludeContent());
        return copy;
    }

    /** Pro 不支持 include_content，避免透传未声明字段导致 400 */
    private static MoonshotSearchRequest stripBasicOnlyFields(MoonshotSearchRequest request) {
        MoonshotSearchRequest copy = new MoonshotSearchRequest();
        copy.setTextQuery(request.getTextQuery());
        copy.setTimeoutSeconds(request.getTimeoutSeconds());
        copy.setLimit(request.getLimit());
        copy.setSites(request.getSites());
        copy.setTimeWindow(request.getTimeWindow());
        return copy;
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Kimi api key is not configured");
        }
    }

    private String authedGet(String path) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder.path(path).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(String.class);
    }

    private String postJson(String path, Object body) {
        return restClient.post()
                .uri(uriBuilder -> uriBuilder.path(path).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
    }

    private <T> T parse(String raw, Class<T> type, String what) {
        try {
            return objectMapper.readValue(raw, type);
        } catch (Exception e) {
            log.error("Failed to parse Kimi {}: {}", what, raw, e);
            throw new IllegalStateException("Failed to parse Kimi " + what, e);
        }
    }
}
