/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:51:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.ocr;

import java.io.IOException;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 OCR REST 服务
 * https://docs.bigmodel.cn/api-reference/工具-api/ocr-服务
 * https://docs.bigmodel.cn/cn/guide/tools/zhipu-ocr
 *
 * <p>
 * z-ai-sdk（0.3.5）的 {@code HandwritingOcrUploadReq} 只接受本地文件路径（内部按 {@code new File(path)}
 * 读取），无法直接接收内存中的上传字节流，因此直接通过 HTTP multipart 调用开放平台：
 * </p>
 * <pre>
 * POST {base-url}/files/ocr
 * Authorization: Bearer {api-key}
 * Content-Type: multipart/form-data
 * </pre>
 * <p>
 * base-url 复用 {@code spring.ai.zhipuai.base-url}，经 {@link ZhipuaiUrlUtils#normalizeBaseUrl}
 * 规范化为形如 {@code https://open.bigmodel.cn/api/paas/v4/}；api-key 复用
 * {@code spring.ai.zhipuai.api-key}。
 * </p>
 */
@Slf4j
@Service
public class ZhipuaiOcrService {

    /** 智谱 OCR 接口路径（相对于规范化后的 base-url） */
    static final String OCR_PATH = "files/ocr";

    /** 识别工具类型：手写体识别（官方当前唯一可选值） */
    public static final String TOOL_TYPE_HAND_WRITE = "hand_write";

    /** 默认语言：中英文混合 */
    public static final String LANGUAGE_CHN_ENG = "CHN_ENG";

    /** 自动检测语言 */
    public static final String LANGUAGE_AUTO = "AUTO";

    /** 官方支持的语言/识别模型类型 */
    public static final Set<String> LANGUAGES = Set.of(
            LANGUAGE_CHN_ENG, LANGUAGE_AUTO, "ENG", "JAP", "KOR", "FRE", "SPA", "POR", "GER", "ITA", "RUS",
            "DAN", "DUT", "MAL", "SWE", "IND", "POL", "ROM", "TUR", "GRE", "HUN", "THA", "VIE", "ARA", "HIN");

    /** 最大文件大小：8M */
    public static final long MAX_FILE_SIZE = 8L * 1024 * 1024;

    /** 支持的图片扩展名 */
    public static final Set<String> ALLOWED_EXTENSIONS = Set.of("png", "jpg", "jpeg", "bmp");

    private final RestClient restClient;

    private final String apiKey;

    private final ObjectMapper objectMapper;

    public ZhipuaiOcrService(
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
     * 调用智谱 OCR 接口，对图片进行文字识别。
     *
     * @param file          图片资源（PNG / JPG / JPEG / BMP，8M 内）
     * @param filename      文件名，用于推断类型与透传
     * @param toolType      识别工具类型，固定为 {@code hand_write}
     * @param languageType  语言类型，为空时默认 {@code CHN_ENG}
     * @param probability   是否返回每行置信度，为空时默认 {@code false}
     * @return OCR 识别结果（含每行文本、坐标、置信度）
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws IllegalStateException    未配置 API Key
     * @throws RestClientException      智谱接口调用失败
     */
    public ZhipuaiOcrResponse recognize(
            Resource file, String filename, String toolType, String languageType, Boolean probability) {
        validate(file, filename, toolType, languageType);
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }

        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", file, MediaType.APPLICATION_OCTET_STREAM)
                .filename(StringUtils.hasText(filename) ? filename : "image");
        builder.part("tool_type", toolType);
        if (StringUtils.hasText(languageType)) {
            builder.part("language_type", languageType);
        }
        if (probability != null) {
            builder.part("probability", probability.toString());
        }

        String raw = restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(OCR_PATH.split("/")).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(builder.build())
                .retrieve()
                .body(String.class);

        try {
            ZhipuaiOcrResponse response = objectMapper.readValue(raw, ZhipuaiOcrResponse.class);
            log.debug("Zhipuai OCR response: taskId={}, status={}, lines={}",
                    response.getTaskId(), response.getStatus(), response.getWordsResultNum());
            return response;
        } catch (Exception e) {
            log.error("Failed to parse Zhipuai OCR response: {}", raw, e);
            throw new IllegalStateException("Failed to parse Zhipuai OCR response", e);
        }
    }

    /**
     * 便捷重载：手写体识别，中英文混合，不返回置信度。
     */
    public ZhipuaiOcrResponse recognize(Resource file, String filename) {
        return recognize(file, filename, TOOL_TYPE_HAND_WRITE, LANGUAGE_CHN_ENG, null);
    }

    /**
     * 按官方文档约束校验参数。
     * https://docs.bigmodel.cn/cn/guide/tools/zhipu-ocr
     */
    static void validate(Resource file, String filename, String toolType, String languageType) {
        Assert.notNull(file, "file must not be null");
        try {
            long size = file.contentLength();
            Assert.isTrue(size > 0, "file must not be empty");
            Assert.isTrue(size <= MAX_FILE_SIZE, "file must not exceed 8M");
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        String extension = extension(filename);
        Assert.hasText(extension, "filename must have an extension");
        Assert.isTrue(ALLOWED_EXTENSIONS.contains(extension),
                "file must be one of " + ALLOWED_EXTENSIONS + ", got: " + extension);

        Assert.hasText(toolType, "tool_type must not be blank");
        Assert.isTrue(TOOL_TYPE_HAND_WRITE.equals(toolType), "tool_type must be hand_write");
        if (StringUtils.hasText(languageType)) {
            Assert.isTrue(LANGUAGES.contains(languageType), "language_type must be one of " + LANGUAGES);
        }
    }

    private static String extension(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot < 0 || dot == filename.length() - 1 ? "" : filename.substring(dot + 1).toLowerCase();
    }
}
