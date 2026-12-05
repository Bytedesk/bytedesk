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
package com.bytedesk.ai.provider.moonshot.batch;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.moonshot.MoonshotUrlUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * Kimi 批处理任务 REST 服务
 * https://platform.kimi.com/docs/api/batch-create
 * https://platform.kimi.com/docs/api/batch-list
 * https://platform.kimi.com/docs/api/batch-retrieve
 * https://platform.kimi.com/docs/api/batch-cancel
 *
 * <p>
 * 封装 Kimi 开放平台的 Batch API（OpenAI {@code /v1/batches} 兼容），以更低价格异步批量处理请求：
 * </p>
 * <pre>
 * POST {base-url}/batches                        创建批处理任务
 * GET  {base-url}/batches                        列出批处理任务（after / limit 分页）
 * GET  {base-url}/batches/{batch_id}             获取批处理任务详情
 * POST {base-url}/batches/{batch_id}/cancel      取消批处理任务
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * 与 OpenAI 的差异：{@code completion_window} 为必填（语义化格式如 24h，最小 12h，最大 7d）；
 * 列表不返回 first_id / last_id，仅通过 after 游标分页。
 * base-url 取 {@code spring.ai.moonshot.base-url}，经 {@link MoonshotUrlUtils#normalizeBaseUrl}
 * 规范化；api-key 复用 {@code spring.ai.moonshot.api-key}。
 * </p>
 */
@Slf4j
@Service
public class MoonshotBatchService {

    /** 当前唯一支持的请求端点 */
    static final String SUPPORTED_ENDPOINT = MoonshotBatchCreateRequest.ENDPOINT_CHAT_COMPLETIONS;

    /** completion_window 语义化格式，如 12h / 1d / 3d */
    private static final Pattern COMPLETION_WINDOW_PATTERN = Pattern.compile("^(\\d+)([hd])$");

    private static final int COMPLETION_WINDOW_MIN_HOURS = 12;

    private static final int COMPLETION_WINDOW_MAX_HOURS = 7 * 24;

    /** 列表默认每页数量 */
    public static final int DEFAULT_LIST_LIMIT = 20;

    /** batches 路径段 */
    static final String BATCHES_PATH = "batches";

    private final RestClient restClient;

    private final String apiKey;

    public MoonshotBatchService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.moonshot.base-url:}") String baseUrl,
            @Value("${spring.ai.moonshot.api-key:}") String apiKey) {
        this.apiKey = apiKey;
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

    /**
     * 创建批处理任务。需先通过文件接口上传 purpose="batch" 的 .jsonl 文件。
     *
     * @param request 创建请求（input_file_id / endpoint / completion_window 必填）
     */
    public MoonshotBatch create(MoonshotBatchCreateRequest request) {
        validate(request);
        requireAvailable();
        // endpoint 省略时补齐默认端点，避免序列化为 null 被上游拒绝
        if (!StringUtils.hasText(request.getEndpoint())) {
            request.setEndpoint(SUPPORTED_ENDPOINT);
        }
        return requireResponse(restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(BATCHES_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(MoonshotBatch.class));
    }

    /**
     * 便捷重载：使用默认 24h 窗口创建任务。
     */
    public MoonshotBatch create(String inputFileId) {
        return create(new MoonshotBatchCreateRequest(inputFileId, SUPPORTED_ENDPOINT, "24h", null));
    }

    /**
     * 列出当前组织的批处理任务。
     *
     * @param after 分页游标，传入上一页最后一个 batch 的 ID；首页留空
     * @param limit 每页数量，默认 20
     */
    public MoonshotBatchListResponse list(String after, Integer limit) {
        if (limit != null) {
            Assert.isTrue(limit > 0, "limit must be positive");
        }
        requireAvailable();
        return requireResponse(restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.pathSegment(BATCHES_PATH);
                    if (StringUtils.hasText(after)) {
                        builder.queryParam("after", after);
                    }
                    if (limit != null) {
                        builder.queryParam("limit", limit);
                    }
                    return builder.build();
                })
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(MoonshotBatchListResponse.class));
    }

    /**
     * 获取指定批处理任务的详情与进度。
     */
    public MoonshotBatch retrieve(String batchId) {
        checkBatchId(batchId);
        requireAvailable();
        return requireResponse(restClient.get()
                .uri(uriBuilder -> uriBuilder.pathSegment(BATCHES_PATH, batchId).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(MoonshotBatch.class));
    }

    /**
     * 取消一个进行中的批处理任务。
     */
    public MoonshotBatch cancel(String batchId) {
        checkBatchId(batchId);
        requireAvailable();
        return requireResponse(restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(BATCHES_PATH, batchId, "cancel").build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(MoonshotBatch.class));
    }

    /**
     * 按官方文档约束校验请求参数。
     * https://platform.kimi.com/docs/api/batch-create
     */
    static void validate(MoonshotBatchCreateRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getInputFileId(), "input_file_id must not be blank");
        String endpoint = request.getEndpoint() == null ? SUPPORTED_ENDPOINT : request.getEndpoint();
        Assert.isTrue(SUPPORTED_ENDPOINT.equals(endpoint), "unsupported batch endpoint: " + endpoint);
        Assert.hasText(request.getCompletionWindow(), "completion_window must not be blank");

        Matcher matcher = COMPLETION_WINDOW_PATTERN.matcher(request.getCompletionWindow());
        Assert.isTrue(matcher.matches(),
                "completion_window must be a semantic duration like 12h, 1d or 3d");
        long value = Long.parseLong(matcher.group(1));
        int hours = "d".equals(matcher.group(2)) ? (int) (value * 24) : (int) value;
        Assert.isTrue(hours >= COMPLETION_WINDOW_MIN_HOURS && hours <= COMPLETION_WINDOW_MAX_HOURS,
                "completion_window must be between 12h and 7d");

        if (request.getMetadata() != null) {
            Assert.isTrue(request.getMetadata().size() <= 16, "metadata must have at most 16 entries");
            for (Map.Entry<String, String> entry : request.getMetadata().entrySet()) {
                Assert.hasText(entry.getKey(), "metadata keys must not be blank");
                Assert.isTrue(entry.getKey().length() <= 64 && entry.getValue() != null
                        && entry.getValue().length() <= 512, "invalid metadata key or value length");
            }
        }
    }

    private static void checkBatchId(String batchId) {
        Assert.hasText(batchId, "batch_id must not be blank");
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Kimi api key is not configured");
        }
    }

    private static <T> T requireResponse(T response) {
        if (response == null) {
            throw new IllegalStateException("Kimi batch returned an empty response");
        }
        return response;
    }
}
