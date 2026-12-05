/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.embedding;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunAdminAccess;
import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.DashscopeTasks;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DashScope 文本向量批处理（E3）：创建任务 + 查询任务。
 *
 * <p>创建时添加 {@code X-DashScope-Async: enable}（缺失会被当作同步调用）。查询走
 * {@code GET /api/v1/tasks/{task_id}}；按 ID 查询受 {@link AliyunAdminAccess} 管理员门禁保护（规划 D11）。
 * 成功后 {@code output.url} 为 .gz 压缩 jsonl，本期只返回 URL，不下载解压。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/text-embedding-batch-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeTextEmbeddingBatchService {

    public static final String PATH = DashscopeTextEmbeddingService.PATH;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    private final AliyunAdminAccess adminAccess;

    public DashscopeTaskResponse create(DashscopeTextEmbeddingBatchRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (!StringUtils.hasText(request.getUrl())) {
            throw AliyunProviderException.invalid("url must not be blank");
        }
        AliyunRestClientSupport.AliyunConnection connection = support.require(
                AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(), DashScopeBaseUrlSupport::normalize);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("input", Map.of("url", request.getUrl()));
        if (StringUtils.hasText(request.getTextType())) {
            body.put("parameters", Map.of("text_type", request.getTextType()));
        }
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header("X-DashScope-Async", "enable")
                    .body(body)
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return DashscopeTasks.toTask(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    public DashscopeTaskResponse get(String taskId, String providerUid) {
        adminAccess.requireAdmin();
        AliyunRestClientSupport.AliyunConnection connection = support.require(
                AliyunRestClientSupport.PROTOCOL_DASHSCOPE, providerUid, DashScopeBaseUrlSupport::normalize);
        return DashscopeTasks.fetchTask(connection, taskId, MAPPER);
    }
}
