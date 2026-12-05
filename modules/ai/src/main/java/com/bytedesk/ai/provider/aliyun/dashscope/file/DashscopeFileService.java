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
package com.bytedesk.ai.provider.aliyun.dashscope.file;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.ai.provider.aliyun.AliyunAdminAccess;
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
 * DashScope 持久文件（E12）：{@code /api/v1/files}。仅北京 Region。
 *
 * <p>配额 10,000 个 / 100 GB；{@code purpose} 为 fine-tune（≤300MB）、file-extract（≤150MB）、batch（≤500MB）。
 * 按 fileId 的详情 / 删除受管理员门禁（规划 D11）；列表返回该 provider 账号下的全部文件。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/upload-file-api
 * https://docs.bailian.console.aliyun.com/zh/model-studio/get-file-api
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeFileService {

    public static final String PATH = "/files";

    /** DashScope 版上传接口限制：单文件最大 500MB（batch）。 */
    public static final long MAX_FILE_BYTES = 500L * 1024 * 1024;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    private final AliyunAdminAccess adminAccess;

    public DashscopeFileUploadResult upload(java.util.List<MultipartFile> files, String purpose, List<String> descriptions,
            String providerUid) {
        if (files == null || files.isEmpty()) {
            throw AliyunProviderException.invalid("files must not be empty");
        }
        if (!StringUtils.hasText(purpose)) {
            throw AliyunProviderException.invalid("purpose must not be blank");
        }
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                throw AliyunProviderException.invalid("files must not be empty");
            }
            if (file.getSize() > MAX_FILE_BYTES) {
                throw AliyunProviderException.invalid("file exceeds the 500MB limit: " + file.getOriginalFilename());
            }
        }
        AliyunConnection connection = require(providerUid);
        try {
            String raw = connection.restClient().post()
                    .uri(PATH)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(multipartBody(files, purpose, descriptions))
                    .exchange((httpRequest, httpResponse) -> {
                        AliyunHttpErrors.throwIfError(httpResponse);
                        return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
            return toUploadResult(MAPPER.readTree(raw));
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    public DashscopeFileList list(Integer pageNo, Integer pageSize, String providerUid) {
        int page = pageNo == null || pageNo < 1 ? 1 : pageNo;
        int size = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
        AliyunConnection connection = require(providerUid);
        try {
            String raw = connection.restClient().get()
                    .uri(uriBuilder -> uriBuilder.path(PATH).queryParam("page_no", page).queryParam("page_size", size).build())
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
            return toFileObject(MAPPER.readTree(raw));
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
            deleted.setId(fileId);
            deleted.setDeleted(true);
            deleted.setRequestId(text(root, "request_id"));
            return deleted;
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            throw AliyunHttpErrors.fromRestClient(e);
        }
    }

    // ==================== 内部 ====================

    private AliyunConnection require(String providerUid) {
        return support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE, providerUid, DashScopeBaseUrlSupport::normalize);
    }

    /**
     * 构造 multipart：每个文件附带自身的 purpose / description（与官方 curl 示例一致）。
     * {@code file} 用 {@link ByteArrayResource} 以流式字节转发，不把文件落盘。
     */
    static org.springframework.util.MultiValueMap<String, Object> multipartBody(java.util.List<MultipartFile> files,
            String purpose, List<String> descriptions) throws java.io.IOException {
        org.springframework.util.LinkedMultiValueMap<String, Object> body = new org.springframework.util.LinkedMultiValueMap<>();
        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            String name = StringUtils.hasText(file.getOriginalFilename()) ? sanitize(file.getOriginalFilename()) : "file";
            // InputStreamResource streams the upload without buffering the whole file in memory;
            // FormHttpMessageConverter requires a non-null filename to emit a multipart file part.
            body.add("files", new org.springframework.core.io.InputStreamResource(file.getInputStream()) {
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
            if (descriptions != null && i < descriptions.size() && StringUtils.hasText(descriptions.get(i))) {
                body.add("descriptions", descriptions.get(i));
            }
        }
        return body;
    }

    public static String sanitize(String filename) {
        String name = filename.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        return name.isBlank() ? "file" : name;
    }

    /** DashScope 上传响应：{@code output.files[]}（snake_case）。 */
    static DashscopeFileUploadResult toUploadResult(JsonNode root) {
        DashscopeFileUploadResult result = new DashscopeFileUploadResult();
        result.setRequestId(text(root, "request_id"));
        List<DashscopeFileObject> list = new ArrayList<>();
        for (JsonNode node : root.path("output").path("files")) {
            list.add(fileFrom(node));
        }
        result.setFiles(list);
        return result;
    }

    static DashscopeFileList toList(JsonNode root) {
        DashscopeFileList list = new DashscopeFileList();
        list.setObject("list");
        list.setRequestId(text(root, "request_id"));
        List<DashscopeFileObject> data = new ArrayList<>();
        for (JsonNode node : root.path("output").path("files")) {
            data.add(fileFrom(node));
        }
        list.setData(data);
        list.setTotal(root.path("output").path("total").isNumber() ? root.path("output").path("total").asLong() : null);
        return list;
    }

    static DashscopeFileObject toFileObject(JsonNode root) {
        JsonNode node = root.has("output") ? root.path("output").path("file") : root;
        return fileFrom(node);
    }

    private static DashscopeFileObject fileFrom(JsonNode node) {
        DashscopeFileObject file = new DashscopeFileObject();
        file.setId(text(node, "file_id") != null ? text(node, "file_id") : text(node, "id"));
        file.setObject("file");
        file.setBytes(node.hasNonNull("bytes") ? node.get("bytes").asLong() : null);
        file.setCreatedAt(node.hasNonNull("created_at") ? node.get("created_at").asLong() : null);
        file.setFilename(text(node, "filename") != null ? text(node, "filename") : text(node, "name"));
        file.setPurpose(text(node, "purpose"));
        file.setStatus(text(node, "status"));
        return file;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
