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
package com.bytedesk.ai.provider.aliyun.dashscope;

import java.nio.charset.StandardCharsets;

import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.dashscope.embedding.DashscopeTaskResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * DashScope 异步任务查询（E3 / E9 共用）：{@code GET /api/v1/tasks/{task_id}}。
 */
public final class DashscopeTasks {

    public static final String PATH = "/tasks/{taskId}";

    private DashscopeTasks() {
    }

    public static DashscopeTaskResponse fetchTask(AliyunRestClientSupport.AliyunConnection connection, String taskId,
            ObjectMapper mapper) {
        if (!StringUtils.hasText(taskId)) {
            throw AliyunProviderException.invalid("taskId must not be blank");
        }
        try {
            String raw = connection.restClient().get()
                    .uri(uriBuilder -> uriBuilder.path(PATH).build(taskId))
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toTask(mapper.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    /** 解析 {@code {"output":{"task_id","task_status","url"?,"image_url"?,"code"?,"message"?},"request_id"}}。 */
    public static DashscopeTaskResponse toTask(JsonNode root) {
        DashscopeTaskResponse task = new DashscopeTaskResponse();
        task.setRequestId(text(root, "request_id"));
        JsonNode output = root.get("output");
        if (output != null) {
            task.setTaskId(text(output, "task_id"));
            task.setTaskStatus(text(output, "task_status"));
            task.setUrl(text(output, "url"));
            task.setImageUrl(text(output, "image_url"));
            task.setCode(text(output, "code"));
            task.setMessage(text(output, "message"));
        }
        return task;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
