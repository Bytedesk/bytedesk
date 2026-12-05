/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:34:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.voice;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 音色复刻 REST 服务
 * https://docs.bigmodel.cn/api-reference/模型-api/音色复刻
 *
 * <p>
 * z-ai-sdk（0.3.5）尚未封装音色复刻相关接口，因此直接通过 HTTP 调用开放平台：
 * </p>
 * <pre>
 * POST {base-url}/voice/clone
 * GET  {base-url}/voice/list
 * POST {base-url}/voice/delete
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * base-url 复用 {@code spring.ai.zhipuai.base-url}，经 {@link ZhipuaiUrlUtils#normalizeBaseUrl}
 * 规范化为形如 {@code https://open.bigmodel.cn/api/paas/v4/}；api-key 复用
 * {@code spring.ai.zhipuai.api-key}。
 * </p>
 */
@Slf4j
@Service
public class ZhipuaiVoiceService {

    /** 智谱音色接口路径前缀（相对于规范化后的 base-url） */
    static final String VOICE_PATH = "voice";

    static final String CLONE_PATH = "clone";

    static final String LIST_PATH = "list";

    static final String DELETE_PATH = "delete";

    /** 官方音色类型 */
    public static final String VOICE_TYPE_OFFICIAL = "OFFICIAL";

    /** 自定义（复刻）音色类型 */
    public static final String VOICE_TYPE_PRIVATE = "PRIVATE";

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ZhipuaiVoiceService(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.objectMapper = new ObjectMapper();
        this.restClient = restClientBuilder
                .baseUrl(ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl))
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
     * 音色复刻：基于示例音频生成指定音色，并合成一段试听音频。
     *
     * @param request 复刻请求（voice_name / input / file_id 必填）
     * @return 复刻结果（含音色 ID 与试听音频 file_id）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiVoiceCloneResponse cloneVoice(ZhipuaiVoiceCloneRequest request) {
        validateClone(request);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(VOICE_PATH, CLONE_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(String.class);

        try {
            ZhipuaiVoiceCloneResponse response = objectMapper.readValue(raw, ZhipuaiVoiceCloneResponse.class);
            log.debug("Zhipuai voice clone response: voice={}, fileId={}", response.getVoice(), response.getFileId());
            return response;
        } catch (Exception e) {
            log.error("Failed to parse Zhipuai voice clone response: {}", raw, e);
            throw new IllegalStateException("Failed to parse Zhipuai voice clone response", e);
        }
    }

    /**
     * 便捷重载：使用默认模型 glm-tts-clone 进行音色复刻。
     */
    public ZhipuaiVoiceCloneResponse cloneVoice(String voiceName, String input, String fileId) {
        ZhipuaiVoiceCloneRequest request = new ZhipuaiVoiceCloneRequest();
        request.setVoiceName(voiceName);
        request.setInput(input);
        request.setFileId(fileId);
        return cloneVoice(request);
    }

    /**
     * 音色列表：支持按音色名称模糊搜索、按音色类型过滤。
     *
     * @param voiceName 音色名称（可为 null，传入中文时由 RestClient 自动 URL 编码）
     * @param voiceType 音色类型（{@link #VOICE_TYPE_OFFICIAL} / {@link #VOICE_TYPE_PRIVATE}，可为 null）
     * @return 音色列表
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiVoiceListResponse listVoices(String voiceName, String voiceType) {
        validateVoiceType(voiceType);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        String raw = restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.pathSegment(VOICE_PATH, LIST_PATH);
                    if (StringUtils.hasText(voiceName)) {
                        builder = builder.queryParam("voiceName", voiceName);
                    }
                    if (StringUtils.hasText(voiceType)) {
                        builder = builder.queryParam("voiceType", voiceType);
                    }
                    return builder.build();
                })
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(String.class);

        try {
            ZhipuaiVoiceListResponse response = objectMapper.readValue(raw, ZhipuaiVoiceListResponse.class);
            log.debug("Zhipuai voice list response: count={}",
                    response.getVoiceList() != null ? response.getVoiceList().size() : 0);
            return response;
        } catch (Exception e) {
            log.error("Failed to parse Zhipuai voice list response: {}", raw, e);
            throw new IllegalStateException("Failed to parse Zhipuai voice list response", e);
        }
    }

    /**
     * 便捷重载：查询全部音色。
     */
    public ZhipuaiVoiceListResponse listVoices() {
        return listVoices(null, null);
    }

    /**
     * 删除音色。
     *
     * @param request 删除请求（voice 必填）
     * @return 删除结果（含音色与删除时间）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiVoiceDeleteResponse deleteVoice(ZhipuaiVoiceDeleteRequest request) {
        validateDelete(request);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(VOICE_PATH, DELETE_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(String.class);

        try {
            ZhipuaiVoiceDeleteResponse response = objectMapper.readValue(raw, ZhipuaiVoiceDeleteResponse.class);
            log.debug("Zhipuai voice delete response: voice={}, updateTime={}",
                    response.getVoice(), response.getUpdateTime());
            return response;
        } catch (Exception e) {
            log.error("Failed to parse Zhipuai voice delete response: {}", raw, e);
            throw new IllegalStateException("Failed to parse Zhipuai voice delete response", e);
        }
    }

    /**
     * 便捷重载：按音色 ID 删除。
     */
    public ZhipuaiVoiceDeleteResponse deleteVoice(String voice) {
        ZhipuaiVoiceDeleteRequest request = new ZhipuaiVoiceDeleteRequest();
        request.setVoice(voice);
        return deleteVoice(request);
    }

    /**
     * 按官方文档约束校验音色复刻请求参数。
     * https://docs.bigmodel.cn/api-reference/模型-api/音色复刻
     */
    static void validateClone(ZhipuaiVoiceCloneRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getVoiceName(), "voice_name must not be blank");
        Assert.hasText(request.getInput(), "input must not be blank");
        Assert.hasText(request.getFileId(), "file_id must not be blank");
        validateRequestId(request.getRequestId());
    }

    /**
     * 按官方文档约束校验删除音色请求参数。
     * https://docs.bigmodel.cn/api-reference/模型-api/删除音色
     */
    static void validateDelete(ZhipuaiVoiceDeleteRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.hasText(request.getVoice(), "voice must not be blank");
        validateRequestId(request.getRequestId());
    }

    /**
     * 校验音色类型，仅允许 OFFICIAL / PRIVATE（可为空）。
     */
    static void validateVoiceType(String voiceType) {
        if (!StringUtils.hasText(voiceType)) {
            return;
        }
        Assert.isTrue(VOICE_TYPE_OFFICIAL.equals(voiceType) || VOICE_TYPE_PRIVATE.equals(voiceType),
                "voiceType must be one of [" + VOICE_TYPE_OFFICIAL + ", " + VOICE_TYPE_PRIVATE + "]");
    }

    /**
     * request_id 长度需在 6~64 个字符之间（可为空，为空时平台自动生成）。
     */
    static void validateRequestId(String requestId) {
        if (!StringUtils.hasText(requestId)) {
            return;
        }
        int length = requestId.length();
        Assert.isTrue(length >= ZhipuaiVoiceCloneRequest.REQUEST_ID_MIN_LENGTH
                && length <= ZhipuaiVoiceCloneRequest.REQUEST_ID_MAX_LENGTH,
                "request_id length must be between "
                        + ZhipuaiVoiceCloneRequest.REQUEST_ID_MIN_LENGTH + " and "
                        + ZhipuaiVoiceCloneRequest.REQUEST_ID_MAX_LENGTH + " characters");
    }
}
