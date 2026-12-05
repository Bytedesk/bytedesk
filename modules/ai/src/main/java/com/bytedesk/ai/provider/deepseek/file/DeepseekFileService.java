/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.file;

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
 * DeepSeek Files REST 服务
 * https://api-docs.deepseek.com/zh-cn/guides/files_api
 *
 * <pre>
 * POST   {base-url}/files        multipart/form-data
 * GET    {base-url}/files        ?after=&limit=&order=&purpose=
 * GET    {base-url}/files/{id}
 * DELETE {base-url}/files/{id}
 * Authorization: Bearer {api-key}
 * </pre>
 * <p>
 * 上传文档（PDF / Word / PPT）时官方要求 {@code purpose} 字段<b>排在</b> {@code file} 字段之前，
 * 否则返回 400。{@link MultipartBodyBuilder} 按 {@code LinkedMultiValueMap} 保持插入顺序，
 * 因此这里严格按 purpose → expires_after → file 的顺序添加。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeepseekFileService {

    static final String FILES_PATH = "/files";

    /** 用途：在对话请求中引用图片 / 纯文本 / 表格 / 电子书 */
    public static final String PURPOSE_USER_DATA = "user_data";

    /** 用途：只解析文档文字 */
    public static final String PURPOSE_TEXT_RECOGNITION = "text_recognition";

    /** 用途：图文混排解析 */
    public static final String PURPOSE_RICH_LAYOUT_RECOGNITION = "rich_layout_recognition";

    /** 官方支持的用途 */
    public static final Set<String> PURPOSES = Set.of(
            PURPOSE_USER_DATA, PURPOSE_TEXT_RECOGNITION, PURPOSE_RICH_LAYOUT_RECOGNITION);

    /** 列表排序：升序（官方默认） */
    public static final String ORDER_ASC = "asc";

    /** 列表排序：降序 */
    public static final String ORDER_DESC = "desc";

    /** 官方：有效期最短 1 小时 */
    public static final long MIN_EXPIRES_SECONDS = 3600L;

    /** 官方：有效期最长 30 天 */
    public static final long MAX_EXPIRES_SECONDS = 2_592_000L;

    /** 官方：单次列表最多 1000 条 */
    public static final int MAX_LIMIT = 1000;

    /** 官方默认每页 1000 条 */
    public static final int DEFAULT_LIMIT = 1000;

    /** 官方：文件名最长 512 字节 */
    public static final int MAX_FILENAME_BYTES = 512;

    /** 过期锚点，官方当前仅支持 created_at */
    private static final String EXPIRES_ANCHOR = "created_at";

    private final DeepseekRestClientFactory restClientFactory;

    private final DeepseekCredentialsResolver credentialsResolver;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 全局 api-key 是否已配置（未配置且未传 providerUid 时接口不可用）
     */
    public boolean isAvailable() {
        return StringUtils.hasText(credentialsResolver.defaults().apiKey());
    }

    /**
     * 上传文件。
     *
     * @param file              文件资源（图片 ≤64 MiB；PDF/Word/PPT ≤100 MiB；纯文本/表格/电子书 ≤32 MiB）
     * @param filename          文件名（≤512 字节）
     * @param purpose           用途，见 {@link #PURPOSES}
     * @param expiresAfterSeconds 有效期（秒），范围 3600~2592000；为 null 表示永久有效
     * @param providerUid       可选，后台 provider 记录 uid
     * @return 文件对象
     * @throws IllegalArgumentException 参数不满足官方约束
     * @throws com.bytedesk.ai.provider.deepseek.DeepseekApiException 上游返回非 2xx
     */
    public DeepseekFileObject upload(Resource file, String filename, String purpose,
            Long expiresAfterSeconds, String providerUid) {
        validateUpload(file, filename, purpose, expiresAfterSeconds);
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);

        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        // 顺序不可调整：purpose 必须在 file 之前
        builder.part("purpose", purpose);
        if (expiresAfterSeconds != null) {
            builder.part("expires_after[anchor]", EXPIRES_ANCHOR);
            builder.part("expires_after[seconds]", expiresAfterSeconds.toString());
        }
        builder.part("file", file, MediaType.APPLICATION_OCTET_STREAM).filename(filename);

        String raw = restClient.post()
                .uri(FILES_PATH)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(builder.build())
                .retrieve()
                .body(String.class);
        return parse(raw, DeepseekFileObject.class, "upload file");
    }

    /**
     * 列出文件（游标分页）。
     *
     * @param after      分页游标，返回排在该 file_id 之后的文件
     * @param limit      单页条数 1~1000，默认 1000
     * @param order      asc / desc，默认 asc
     * @param purpose    只返回指定用途的文件
     * @param providerUid 可选
     */
    public DeepseekFileListResponse list(String after, Integer limit, String order, String purpose,
            String providerUid) {
        int effectiveLimit = limit == null ? DEFAULT_LIMIT : limit;
        String effectiveOrder = StringUtils.hasText(order) ? order : ORDER_ASC;
        Assert.isTrue(effectiveLimit >= 1 && effectiveLimit <= MAX_LIMIT, "limit must be between 1 and 1000");
        Assert.isTrue(ORDER_ASC.equals(effectiveOrder) || ORDER_DESC.equals(effectiveOrder),
                "order must be asc or desc");
        if (StringUtils.hasText(purpose)) {
            Assert.isTrue(PURPOSES.contains(purpose), "purpose must be one of " + PURPOSES);
        }
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        RestClient restClient = restClientFactory.create(credentials);

        String raw = restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.path(FILES_PATH).queryParam("limit", effectiveLimit)
                            .queryParam("order", effectiveOrder);
                    if (StringUtils.hasText(after)) {
                        builder.queryParam("after", after);
                    }
                    if (StringUtils.hasText(purpose)) {
                        builder.queryParam("purpose", purpose);
                    }
                    return builder.build();
                })
                .retrieve()
                .body(String.class);
        return parse(raw, DeepseekFileListResponse.class, "list files");
    }

    /**
     * 查询文件。
     */
    public DeepseekFileObject retrieve(String fileId, String providerUid) {
        Assert.hasText(fileId, "file_id must not be blank");
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        String raw = restClientFactory.create(credentials)
                .get()
                .uri(FILES_PATH + "/{fileId}", fileId)
                .retrieve()
                .body(String.class);
        return parse(raw, DeepseekFileObject.class, "retrieve file");
    }

    /**
     * 删除文件。
     */
    public DeepseekFileDeletedResponse delete(String fileId, String providerUid) {
        Assert.hasText(fileId, "file_id must not be blank");
        DeepseekCredentials credentials = credentialsResolver.resolve(providerUid);
        String raw = restClientFactory.create(credentials)
                .delete()
                .uri(FILES_PATH + "/{fileId}", fileId)
                .retrieve()
                .body(String.class);
        return parse(raw, DeepseekFileDeletedResponse.class, "delete file");
    }

    /**
     * 按官方文档约束校验上传参数。
     * https://api-docs.deepseek.com/zh-cn/guides/files_api
     */
    static void validateUpload(Resource file, String filename, String purpose, Long expiresAfterSeconds) {
        Assert.notNull(file, "file must not be null");
        try {
            long size = file.contentLength();
            Assert.isTrue(size > 0, "file must not be empty");
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        Assert.hasText(filename, "filename must not be blank");
        Assert.isTrue(filename.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= MAX_FILENAME_BYTES,
                "filename must not exceed 512 bytes");
        Assert.hasText(purpose, "purpose must not be blank");
        Assert.isTrue(PURPOSES.contains(purpose), "purpose must be one of " + PURPOSES + ", got: " + purpose);
        if (expiresAfterSeconds != null) {
            Assert.isTrue(expiresAfterSeconds >= MIN_EXPIRES_SECONDS && expiresAfterSeconds <= MAX_EXPIRES_SECONDS,
                    "expiresAfterSeconds must be between 3600 and 2592000");
        }
    }

    private <T> T parse(String raw, Class<T> type, String action) {
        try {
            return objectMapper.readValue(raw, type);
        } catch (Exception e) {
            log.error("Failed to parse DeepSeek {} response: {}", action, raw, e);
            throw new IllegalStateException("Failed to parse DeepSeek " + action + " response", e);
        }
    }
}
