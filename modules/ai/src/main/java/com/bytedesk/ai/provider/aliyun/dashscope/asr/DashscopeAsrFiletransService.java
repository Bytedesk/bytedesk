/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:35:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.asr;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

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
 * ASR-Filetrans（规划 N2）：提交异步转写任务 + 查询。
 *
 * <p>提交：{@code POST /services/audio/asr/transcription}，{@code X-DashScope-Async: enable}；
 * 查询：{@code GET /tasks/{task_id}}，同时检查任务状态和每个子任务，部分失败不算成功。
 * 任务归属见 {@link DashscopeAudioTaskOwnership}。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-audio-asr-filetrans-http-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeAsrFiletransService {

    public static final String PATH = "/services/audio/asr/transcription";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    private final DashscopeAudioTaskOwnership ownership;

    public DashscopeAudioTaskResponse submit(DashscopeAsrFiletransRequest request) {
        validate(request);
        AliyunConnection connection = require(request.getProviderUid());
        DashscopeAudioTaskResponse response = post(connection, request.toBody(), true);
        ownership.record(response.getTaskId(), connection.providerUid());
        return response;
    }

    public DashscopeAudioTaskResponse get(String taskId, String providerUid) {
        if (!StringUtils.hasText(taskId)) {
            throw AliyunProviderException.invalid("taskId must not be blank");
        }
        ownership.requireAccess(taskId, providerUid);
        AliyunConnection connection = require(providerUid);
        return fetchTask(connection, taskId);
    }

    static void validate(DashscopeAsrFiletransRequest request) {
        if (request == null) {
            throw AliyunProviderException.invalid("request must not be null");
        }
        if (!StringUtils.hasText(request.getModel())) {
            throw AliyunProviderException.invalid("model must not be blank");
        }
        if (request.getFileUrls() == null || request.getFileUrls().isEmpty()) {
            throw AliyunProviderException.invalid("fileUrls must not be empty");
        }
        if (request.getFileUrls().size() > 1) {
            throw AliyunProviderException.invalid("fileUrls accepts exactly one URL per submission");
        }
        if (!StringUtils.hasText(request.getFileUrls().get(0))) {
            throw AliyunProviderException.invalid("fileUrls[0] must not be blank");
        }
        if (request.getLanguageHints() != null && request.getLanguageHints().size() > 4) {
            throw AliyunProviderException.invalid("languageHints must contain at most 4 values");
        }
        if (request.getSpeakerCount() != null && (request.getSpeakerCount() < 2 || request.getSpeakerCount() > 100)) {
            throw AliyunProviderException.invalid("speakerCount must be within [2, 100]");
        }
        DashscopeAsrService.validateContext(request.getContext());
    }

    DashscopeAudioTaskResponse post(AliyunConnection connection, Map<String, Object> body, boolean async) {
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-DashScope-Async", async ? "enable" : "disable")
                    .body(body)
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toSubmitResponse(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    static DashscopeAudioTaskResponse fetchTask(AliyunConnection connection, String taskId) {
        try {
            String raw = connection.restClient().get()
                    .uri(uriBuilder -> uriBuilder.path("/tasks/{taskId}").build(taskId))
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toTaskResponse(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    /** Parse a submission response: {@code {"output":{"task_id","task_status"},"request_id"}}. */
    static DashscopeAudioTaskResponse toSubmitResponse(JsonNode root) {
        DashscopeAudioTaskResponse task = new DashscopeAudioTaskResponse();
        task.setRequestId(root.path("request_id").asText(null));
        JsonNode output = root.path("output");
        task.setTaskId(output.path("task_id").asText(null));
        task.setTaskStatus(output.path("task_status").asText(null));
        return task;
    }

    /**
     * Parse a task query response. Covers both Filetrans ({@code output.results[]}) and
     * Captioner (flat {@code output.file_url / subtask_status / transcription_url}).
     */
    static DashscopeAudioTaskResponse toTaskResponse(JsonNode root) {
        DashscopeAudioTaskResponse task = toSubmitResponse(root);
        JsonNode output = root.path("output");
        task.setSubmitTime(output.path("submit_time").asText(null));
        task.setScheduledTime(output.path("scheduled_time").asText(null));
        task.setEndTime(output.path("end_time").asText(null));
        JsonNode results = output.get("results");
        if (results != null && results.isArray()) {
            task.setResults(MAPPER.convertValue(results, new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, Object>>>() {
            }));
        }
        task.setFileUrl(output.path("file_url").asText(null));
        task.setSubtaskStatus(output.path("subtask_status").asText(null));
        task.setTranscriptionUrl(output.path("transcription_url").asText(null));
        task.setCode(output.path("code").asText(null));
        task.setMessage(output.path("message").asText(null));
        JsonNode usage = root.get("usage");
        if (usage != null && usage.isObject()) {
            task.setUsage(MAPPER.convertValue(usage, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
            }));
        }
        return task;
    }

    private AliyunConnection require(String providerUid) {
        return support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, providerUid,
                DashScopeBaseUrlSupport::normalize);
    }
}
