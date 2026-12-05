/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.ocr;

import java.io.IOException;
import java.util.Set;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver;
import com.bytedesk.ai.provider.deepseek.DeepseekCredentialsResolver.DeepseekCredentials;
import com.bytedesk.ai.provider.deepseek.DeepseekRestClientFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DeepSeek OCR REST 服务
 * https://api-docs.deepseek.com/zh-cn/api/ocr/
 * https://api-docs.deepseek.com/zh-cn/guides/ocr
 *
 * <pre>
 * POST {base-url}/v1/tools/ocr   multipart/form-data（purpose 必须排在 file 之前）
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * 识别 PDF、Word、PowerPoint 文档或图片中的文字，按页返回；文件<b>不会</b>存入 Files API，也不会交给对话模型。
 * 官方限制：≤100 MiB、≤1000 页、上传 ≤120 s（中途停顿 ≤30 s）、总时长 ≤180 s。
 * 读取超时由全局 {@code spring.ai.deepseek.read-timeout}（默认 180 s）覆盖。
 * 按识别成功的页数计费；客户端断开不会取消识别，完成的照常计费。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekOcrService {

    static final String OCR_PATH = "/v1/tools/ocr";

    /** 用途：不含图片的 Word / PowerPoint 直接提取文字，其它文件逐页识别 */
    public static final String PURPOSE_TEXT_RECOGNITION = "text_recognition";

    /** 用途：所有文件都逐页识别（图文混排） */
    public static final String PURPOSE_RICH_LAYOUT_RECOGNITION = "rich_layout_recognition";

    /** 官方支持的用途 */
    public static final Set<String> PURPOSES = Set.of(PURPOSE_TEXT_RECOGNITION, PURPOSE_RICH_LAYOUT_RECOGNITION);

    /** 官方：文件最大 100 MiB，超过返回 413 */
    public static final long MAX_FILE_SIZE = 100L * 1024 * 1024;

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * OCR 识别。
     *
     * @param file        文件资源（PDF / Word / PPT / 图片，需带文件名，≤100 MiB，≤1000 页）
     * @param filename    文件名，用于推断类型与透传
     * @param purpose     text_recognition / rich_layout_recognition
     * @param providerUid 可选
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws com.bytedesk.ai.provider.deepseek.DeepseekApiException 上游 400 无法解析 / 408 上传过慢 / 413 过大
     */
    public DeepseekOcrResponse recognize(Resource file, String filename, String purpose, String providerUid) {
        validate(file, filename, purpose);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);

        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        // 顺序不可调整：官方要求 purpose 排在 file 之前
        builder.part("purpose", purpose);
        builder.part("file", file, MediaType.APPLICATION_OCTET_STREAM).filename(filename);

        String raw = restClient.post()
                .uri(OCR_PATH)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(builder.build())
                .retrieve()
                .body(String.class);
        return parse(raw);
    }

    /**
     * 按官方文档约束校验。
     * https://api-docs.deepseek.com/zh-cn/guides/ocr
     */
    static void validate(Resource file, String filename, String purpose) {
        Assert.notNull(file, "file must not be null");
        try {
            long size = file.contentLength();
            Assert.isTrue(size > 0, "file must not be empty");
            Assert.isTrue(size <= MAX_FILE_SIZE, "file must not exceed 100 MiB");
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        // 官方要求 file 需带文件名（格式由文件内容判断，这里不限制扩展名）
        Assert.hasText(filename, "filename must not be blank (format is detected from content)");
        Assert.hasText(purpose, "purpose must not be blank");
        Assert.isTrue(PURPOSES.contains(purpose), "purpose must be one of " + PURPOSES + ", got: " + purpose);
    }

    private DeepseekOcrResponse parse(String raw) {
        try {
            DeepseekOcrResponse response = objectMapper.readValue(raw, DeepseekOcrResponse.class);
            log.debug("DeepSeek OCR response: id={}, pageCount={}, purpose={}",
                    response.getId(), response.getPageCount(), response.getPurpose());
            return response;
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek OCR response: {}", raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek OCR response", e);
        }
    }
}
