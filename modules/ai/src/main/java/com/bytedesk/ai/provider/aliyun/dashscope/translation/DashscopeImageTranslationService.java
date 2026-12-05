/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 18:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.translation;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunAdminAccess;
import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.dashscope.DashScopeBaseUrlSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.DashscopeTasks;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTaskResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DashScope 图像翻译（E9）：{@code POST /api/v1/services/aigc/image2image/image-synthesis}。
 *
 * <p>同步返回 {@code output.image_url}（24h 有效）；异步需 {@code X-DashScope-Async: enable}，返回
 * {@code output.task_id/task_status}，查询走 {@code GET /api/v1/tasks/{task_id}}（管理员门禁）。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-mt-image-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeImageTranslationService {

    public static final String PATH = "/services/aigc/image2image/image-synthesis";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    private final AliyunAdminAccess adminAccess;

    /**
     * 同步翻译：返回译后图片 URL（24h 有效）。{@code async} 必须为 false 或 null。
     */
    public String translateSync(DashscopeImageTranslationRequest request) {
        validate(request);
        if (Boolean.TRUE.equals(request.getAsync())) {
            throw AliyunProviderException.invalid("async=true is not allowed for the sync endpoint; use the async task endpoint");
        }
        AliyunConnection connection = require(request);
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toBody(request))
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            JsonNode root = MAPPER.readTree(raw);
            String imageUrl = root.path("output").path("image_url").asText(null);
            if (!StringUtils.hasText(imageUrl)) {
                throw new AliyunProviderException(AliyunProviderException.Kind.UPSTREAM_SERVER,
                        "Upstream returned no image_url", 200, text(root, "code"), text(root, "request_id"));
            }
            return imageUrl;
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    /**
     * 异步翻译：创建任务并返回 task_id（结果 24h 有效）。
     */
    public DashscopeTaskResponse translateAsync(DashscopeImageTranslationRequest request) {
        validate(request);
        AliyunConnection connection = require(request);
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .header("X-DashScope-Async", "enable")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toBody(request))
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

    public DashscopeTaskResponse getTask(String taskId, String providerUid) {
        adminAccess.requireAdmin();
        AliyunConnection connection = support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, providerUid,
                DashScopeBaseUrlSupport::normalize);
        return DashscopeTasks.fetchTask(connection, taskId, MAPPER);
    }

    // ==================== 内部 ====================

    private AliyunConnection require(DashscopeImageTranslationRequest request) {
        return support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, request.getProviderUid(),
                DashScopeBaseUrlSupport::normalize);
    }

    static void validate(DashscopeImageTranslationRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (!StringUtils.hasText(request.getImageUrl())) {
            throw AliyunProviderException.invalid("imageUrl must not be blank");
        }
        if (!StringUtils.hasText(request.getSourceLang()) || !StringUtils.hasText(request.getTargetLang())) {
            throw AliyunProviderException.invalid("sourceLang and targetLang must not be blank");
        }
        if (DashscopeImageTranslationRequest.ASYNC_ONLY_MODEL.equals(request.getModel())
                && !Boolean.TRUE.equals(request.getAsync())) {
            throw AliyunProviderException.invalid(
                    "model " + DashscopeImageTranslationRequest.ASYNC_ONLY_MODEL + " only supports async=true");
        }
    }

    static Map<String, Object> toBody(DashscopeImageTranslationRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("image_url", request.getImageUrl());
        input.put("source_lang", request.getSourceLang());
        input.put("target_lang", request.getTargetLang());
        Map<String, Object> ext = new LinkedHashMap<>();
        if (StringUtils.hasText(request.getDomainHint())) {
            ext.put("domainHint", request.getDomainHint());
        }
        if (request.getSensitives() != null && !request.getSensitives().isEmpty()) {
            ext.put("sensitives", request.getSensitives());
        }
        if (request.getTerminologies() != null && !request.getTerminologies().isEmpty()) {
            ext.put("terminologies", request.getTerminologies());
        }
        if (request.getImageSegment() != null) {
            ext.put("config", Map.of("imageSegment", request.getImageSegment()));
        }
        if (!ext.isEmpty()) {
            input.put("ext", ext);
        }
        body.put("input", input);
        return body;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
