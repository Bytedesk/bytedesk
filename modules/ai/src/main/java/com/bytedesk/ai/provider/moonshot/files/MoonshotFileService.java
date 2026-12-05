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
package com.bytedesk.ai.provider.moonshot.files;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.moonshot.MoonshotUrlUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * Kimi 文件接口 REST 服务
 * https://platform.kimi.com/docs/api/files-upload
 * https://platform.kimi.com/docs/api/files-list
 * https://platform.kimi.com/docs/api/files-retrieve
 * https://platform.kimi.com/docs/api/files-delete
 * https://platform.kimi.com/docs/api/files-content
 *
 * <p>
 * 封装 Kimi 开放平台的文件接口（OpenAI {@code /v1/files} 兼容）：
 * </p>
 * <pre>
 * POST   {base-url}/files                  上传文件（multipart，purpose=file-extract / image / video / batch）
 * GET    {base-url}/files                  列出文件
 * GET    {base-url}/files/{file_id}        获取文件信息
 * DELETE {base-url}/files/{file_id}        删除文件
 * GET    {base-url}/files/{file_id}/content  获取 file-extract 文件的提取内容（Markdown）
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * 单文件上限 100 MiB；文件个数按组织总存储量限制（默认 10 GiB）。
 * base-url 取 {@code spring.ai.moonshot.base-url}，经 {@link MoonshotUrlUtils#normalizeBaseUrl}
 * 规范化；api-key 复用 {@code spring.ai.moonshot.api-key}。
 * </p>
 */
@Slf4j
@Service
public class MoonshotFileService {

    /** 单文件大小上限（字节）：100 MiB */
    public static final long MAX_FILE_BYTES = 100L * 1024 * 1024;

    /** 允许的文件用途 */
    public static final Set<String> PURPOSES = Set.of(
            MoonshotFileObject.PURPOSE_FILE_EXTRACT, MoonshotFileObject.PURPOSE_IMAGE,
            MoonshotFileObject.PURPOSE_VIDEO, MoonshotFileObject.PURPOSE_BATCH);

    /** files 路径段 */
    static final String FILES_PATH = "files";

    private final RestClient restClient;

    private final String apiKey;

    public MoonshotFileService(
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
     * 上传文件。
     *
     * @param file     文件资源，不能为空且不能超过 100 MiB
     * @param filename 原始文件名，batch 用途必须为 .jsonl
     * @param purpose  用途：file-extract / image / video / batch
     */
    public MoonshotFileObject upload(Resource file, String filename, String purpose) {
        Assert.notNull(file, "file must not be null");
        Assert.hasText(filename, "filename must not be blank");
        Assert.hasText(purpose, "purpose must not be blank");
        Assert.isTrue(PURPOSES.contains(purpose), "purpose must be one of " + PURPOSES);
        if (MoonshotFileObject.PURPOSE_BATCH.equals(purpose)) {
            Assert.isTrue(filename.toLowerCase().endsWith(".jsonl"), "batch file must have a .jsonl extension");
        }
        try {
            long length = file.contentLength();
            Assert.isTrue(length > 0, "file must not be empty");
            Assert.isTrue(length <= MAX_FILE_BYTES, "file must not exceed 100 MiB");
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        requireAvailable();

        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("purpose", purpose);
        body.part("file", file, MediaType.APPLICATION_OCTET_STREAM).filename(filename);
        return requireResponse(restClient.post()
                .uri(uriBuilder -> uriBuilder.pathSegment(FILES_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body.build())
                .retrieve()
                .body(MoonshotFileObject.class));
    }

    /**
     * 列出当前账户已上传的文件。
     */
    public MoonshotFileListResponse list() {
        requireAvailable();
        return requireResponse(restClient.get()
                .uri(uriBuilder -> uriBuilder.pathSegment(FILES_PATH).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(MoonshotFileListResponse.class));
    }

    /**
     * 获取指定文件的元信息。
     */
    public MoonshotFileObject retrieve(String fileId) {
        checkFileId(fileId);
        requireAvailable();
        return requireResponse(restClient.get()
                .uri(uriBuilder -> uriBuilder.pathSegment(FILES_PATH, fileId).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(MoonshotFileObject.class));
    }

    /**
     * 获取以 file-extract 用途上传的文件的提取内容，返回 Markdown 格式文本。
     *
     * @return 原始响应（含 Content-Type 与正文字节），由 Controller 透传
     */
    public ResponseEntity<byte[]> content(String fileId) {
        checkFileId(fileId);
        requireAvailable();
        ResponseEntity<byte[]> response = restClient.get()
                .uri(uriBuilder -> uriBuilder.pathSegment(FILES_PATH, fileId, "content").build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .toEntity(byte[].class);
        if (response.getBody() == null) {
            throw new IllegalStateException("Kimi file content returned an empty response");
        }
        return response;
    }

    /**
     * 获取以 file-extract 用途上传的文件的提取内容，以 UTF-8 字符串返回。
     */
    public String contentAsString(String fileId) {
        return new String(content(fileId).getBody(), StandardCharsets.UTF_8);
    }

    /**
     * 删除指定的已上传文件。删除不可撤销。
     */
    public MoonshotFileDeleted delete(String fileId) {
        checkFileId(fileId);
        requireAvailable();
        return requireResponse(restClient.delete()
                .uri(uriBuilder -> uriBuilder.pathSegment(FILES_PATH, fileId).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve()
                .body(MoonshotFileDeleted.class));
    }

    private static void checkFileId(String fileId) {
        Assert.hasText(fileId, "file_id must not be blank");
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Kimi api key is not configured");
        }
    }

    private static <T> T requireResponse(T response) {
        if (response == null) {
            throw new IllegalStateException("Kimi files returned an empty response");
        }
        return response;
    }
}
