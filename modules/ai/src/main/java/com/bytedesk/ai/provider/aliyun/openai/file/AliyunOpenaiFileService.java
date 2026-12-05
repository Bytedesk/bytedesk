/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.file;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.ai.provider.aliyun.AliyunAdminAccess;
import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport.AliyunConnection;
import com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeFileDeleted;
import com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeFileList;
import com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeFileObject;
import com.bytedesk.ai.provider.aliyun.dashscope.file.DashscopeFileService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.bytedesk.ai.provider.aliyun.openai.common.AliyunOpenaiResponseUrlUtils;

/**
 * OpenAI 兼容持久文件（E13）：{@code /compatible-mode/v1/files}。
 *
 * <p>上传 QPS 3；查询 + 列表 + 删除合计 QPS 10；{@code purpose} 为 file-extract 或 batch；
 * 列表 {@code limit 1~2000}（默认 2000）、{@code after} 游标、{@code create_before/create_after} 时间戳。
 * 按 fileId 的详情 / 删除受管理员门禁。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/openai-file-interface
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AliyunOpenaiFileService {

    public static final String PATH = "/files";

    public static final long MAX_FILE_BYTES = 500L * 1024 * 1024;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    private final AliyunAdminAccess adminAccess;

    public DashscopeFileObject upload(MultipartFile file, String purpose, String providerUid) {
        if (file == null || file.isEmpty()) {
            throw AliyunProviderException.invalid("file must not be empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw AliyunProviderException.invalid("file exceeds the 500MB limit");
        }
        if (!StringUtils.hasText(purpose)) {
            throw AliyunProviderException.invalid("purpose must not be blank (file-extract or batch)");
        }
        AliyunConnection connection = require(providerUid);
        try {
            String name = DashscopeFileService.sanitize(file.getOriginalFilename());
            org.springframework.util.LinkedMultiValueMap<String, Object> body = new org.springframework.util.LinkedMultiValueMap<>();
            body.add("file", new InputStreamResource(file.getInputStream()) {
                @Override
                public String getFilename() {
                    return name;
                }

                @Override
                public long contentLength() {
                    return file.getSize();
                }
            });
            body.add("purpose", purpose);
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toObject(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    public DashscopeFileList list(String after, Integer limit, String purpose, String createBefore, String createAfter,
            String providerUid) {
        int size = limit == null ? 2000 : Math.max(1, Math.min(limit, 2000));
        AliyunConnection connection = require(providerUid);
        try {
            String raw = connection.restClient().get()
                    .uri(uriBuilder -> {
                        var b = uriBuilder.path(PATH).queryParam("limit", size);
                        if (StringUtils.hasText(after)) {
                            b = b.queryParam("after", after);
                        }
                        if (StringUtils.hasText(purpose)) {
                            b = b.queryParam("purpose", purpose);
                        }
                        if (StringUtils.hasText(createBefore)) {
                            b = b.queryParam("create_before", createBefore);
                        }
                        if (StringUtils.hasText(createAfter)) {
                            b = b.queryParam("create_after", createAfter);
                        }
                        return b.build();
                    })
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toList(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    /** 详情（管理员）。 */
    public DashscopeFileObject get(String fileId, String providerUid) {
        adminAccess.requireAdmin();
        AliyunConnection connection = require(providerUid);
        try {
            String raw = connection.restClient().get()
                    .uri(uriBuilder -> uriBuilder.path(PATH).pathSegment(fileId).build())
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toObject(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    /** 删除（管理员）。 */
    public DashscopeFileDeleted delete(String fileId, String providerUid) {
        adminAccess.requireAdmin();
        AliyunConnection connection = require(providerUid);
        try {
            String raw = connection.restClient().delete()
                    .uri(uriBuilder -> uriBuilder.path(PATH).pathSegment(fileId).build())
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            JsonNode root = MAPPER.readTree(raw);
            DashscopeFileDeleted deleted = new DashscopeFileDeleted();
            deleted.setId(root.hasNonNull("id") ? root.get("id").asText() : fileId);
            deleted.setObject("file");
            deleted.setDeleted(root.hasNonNull("deleted") ? root.get("deleted").asBoolean() : true);
            return deleted;
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    private AliyunConnection require(String providerUid) {
        return support.require(AliyunRestClientSupport.PROTOCOL_OPENAI, providerUid,
                AliyunOpenaiResponseUrlUtils::normalizeBaseUrl);
    }

    static DashscopeFileObject toObject(JsonNode root) {
        DashscopeFileObject file = new DashscopeFileObject();
        file.setId(text(root, "id"));
        file.setObject(text(root, "object"));
        file.setBytes(root.hasNonNull("bytes") ? root.get("bytes").asLong() : null);
        file.setCreatedAt(root.hasNonNull("created_at") ? root.get("created_at").asLong() : null);
        file.setFilename(text(root, "filename"));
        file.setPurpose(text(root, "purpose"));
        file.setStatus(text(root, "status"));
        return file;
    }

    static DashscopeFileList toList(JsonNode root) {
        DashscopeFileList list = new DashscopeFileList();
        list.setObject(text(root, "object"));
        List<DashscopeFileObject> data = new ArrayList<>();
        for (JsonNode node : root.path("data")) {
            data.add(toObject(node));
        }
        list.setData(data);
        list.setHasMore(root.hasNonNull("has_more") ? root.get("has_more").asBoolean() : null);
        return list;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
