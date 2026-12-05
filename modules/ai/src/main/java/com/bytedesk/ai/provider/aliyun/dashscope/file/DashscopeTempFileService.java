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

import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.bytedesk.ai.provider.aliyun.AliyunHttpErrors;
import com.bytedesk.ai.provider.aliyun.AliyunProviderException;
import com.bytedesk.ai.provider.aliyun.AliyunRestClientSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * DashScope 临时文件（E11）：获取上传凭证 → 服务端中转到 OSS → 返回 {@code oss://} URL。
 *
 * <p><b>默认关闭</b>（{@code spring.ai.aliyun.rest.temp-file.enabled=false}）。官方明确该接口不用于生产 /
 * 高并发，且 policy 含临时凭据。安全约束（规划 §3.4.3）：</p>
 * <ul>
 * <li>policy 只从官方文档列出的共享域名（北京 / 新加坡）获取，不跟随 provider 自定义 baseUrl；</li>
 * <li>{@code upload_host} 强制 HTTPS、必须是阿里云 OSS 域名、解析到公网地址，禁用重定向；</li>
 * <li>上传 OSS 时<b>绝不携带</b> DashScope Bearer；policy / signature 不返回、不记录日志；</li>
 * <li>文件 ≤ 1GB，流式中转；文件名去路径分隔符。</li>
 * </ul>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/get-temporary-file-url
 */
@Slf4j
@Service
public class DashscopeTempFileService {

    public static final String ENABLED_PROPERTY = "spring.ai.aliyun.rest.temp-file.enabled";

    /** 官方文档列出的两个共享域名（policy 接口仅在此提供）。 */
    static final List<String> POLICY_HOSTS = List.of("dashscope.aliyuncs.com", "dashscope-intl.aliyuncs.com");

    public static final long MAX_FILE_BYTES = 1024L * 1024 * 1024;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AliyunRestClientSupport support;

    private final boolean enabled;

    private final String apiKey;

    public DashscopeTempFileService(
            AliyunRestClientSupport support,
            @Value("${" + ENABLED_PROPERTY + ":false}") boolean enabled,
            @Value("${spring.ai.dashscope.api-key:}") String apiKey) {
        this.support = support;
        this.enabled = enabled;
        this.apiKey = apiKey;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 服务端中转上传，返回 {@code oss://{upload_dir}/{filename}}（48h 过期，与 model 绑定）。
     * 调用模型时需按目标模型文档支持情况设置 {@code X-DashScope-OssResourceResolve: enable}。
     */
    public String upload(MultipartFile file, String model, String providerUid) {
        if (!enabled) {
            throw AliyunProviderException.notConfigured(
                    "Temporary file upload is disabled (set " + ENABLED_PROPERTY + "=true; not for production use)");
        }
        if (file == null || file.isEmpty()) {
            throw AliyunProviderException.invalid("file must not be empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw AliyunProviderException.invalid("file exceeds the 1GB limit");
        }
        if (!StringUtils.hasText(model)) {
            throw AliyunProviderException.invalid("model must not be blank (the oss url is bound to this model)");
        }
        String key = resolveApiKey(providerUid);
        JsonNode policy = fetchPolicy(key, model);
        String uploadHost = policy.path("upload_host").asText(null);
        requireSafeUploadHost(uploadHost);

        String filename = DashscopeFileService.sanitize(file.getOriginalFilename());
        String objectKey = policy.path("upload_dir").asText("") + "/" + filename;
        try {
            org.springframework.util.LinkedMultiValueMap<String, Object> form = new org.springframework.util.LinkedMultiValueMap<>();
            form.add("OSSAccessKeyId", policy.path("oss_access_key_id").asText());
            form.add("Signature", policy.path("signature").asText());
            form.add("policy", policy.path("policy").asText());
            form.add("x-oss-object-acl", policy.path("x_oss_object_acl").asText());
            form.add("x-oss-forbid-overwrite", policy.path("x_oss_forbid_overwrite").asText());
            form.add("key", objectKey);
            form.add("success_action_status", "200");
            form.add("file", new org.springframework.core.io.InputStreamResource(file.getInputStream()) {
                @Override
                public String getFilename() {
                    return filename;
                }

                @Override
                public long contentLength() {
                    return file.getSize();
                }
            });
            // 独立匿名客户端：只带表单字段，不带 DashScope Authorization
            support.buildAnonymousRestClient(uploadHost).post()
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form)
                    .exchange((httpRequest, httpResponse) -> {
                        if (httpResponse.getStatusCode().isError()) {
                            throw new org.springframework.web.client.HttpClientErrorException(
                                    httpResponse.getStatusCode(),
                                    "OSS upload failed with HTTP " + httpResponse.getStatusCode().value());
                        }
                        return null;
                    });
            return "oss://" + objectKey;
        } catch (AliyunProviderException e) {
            throw e;
        } catch (Exception e) {
            // 不把 OSS 表单（含签名）带进异常信息
            throw new AliyunProviderException(AliyunProviderException.Kind.UPSTREAM_SERVER,
                    "Temporary file upload to OSS failed: " + e.getClass().getSimpleName(), e);
        }
    }

    // ==================== 内部 ====================

    private String resolveApiKey(String providerUid) {
        if (!StringUtils.hasText(providerUid)) {
            if (!AliyunRestClientSupport.isConfiguredKey(apiKey)) {
                throw AliyunProviderException.notConfigured("spring.ai.dashscope.api-key is not configured");
            }
            return apiKey;
        }
        AliyunRestClientSupport.AliyunConnection connection = support.require(AliyunRestClientSupport.PROTOCOL_DASHSCOPE,
                providerUid, java.util.function.UnaryOperator.identity());
        return connection.apiKey();
    }

    /**
     * 从官方共享域名获取 policy（不使用 provider 自定义 baseUrl，避免把 Bearer 发往任意 host）。
     * 北京与新加坡共享同一套接口路径，优先北京。
     */
    private JsonNode fetchPolicy(String apiKey, String model) {
        AliyunProviderException last = null;
        for (String host : POLICY_HOSTS) {
            String url = "https://" + host + "/api/v1/uploads?action=getPolicy&model=" + encode(model);
            try {
                String raw = support.buildAnonymousRestClient("https://" + host).get()
                        .uri(url)
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Accept", "application/json")
                        .exchange((httpRequest, httpResponse) -> {
                            AliyunHttpErrors.throwIfError(httpResponse);
                            return new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        });
                JsonNode root = MAPPER.readTree(raw);
                JsonNode data = root.path("data");
                if (!data.isObject() || !data.hasNonNull("upload_host")) {
                    throw new AliyunProviderException(AliyunProviderException.Kind.UPSTREAM_SERVER,
                            "Temporary file policy response is missing upload_host", 200, null, null);
                }
                return data;
            } catch (AliyunProviderException e) {
                last = e;
                // 北京 Key 在新加坡域名必然 401；只有当并非鉴权类错误时才继续尝试下一个域名
                if (e.getKind() == AliyunProviderException.Kind.UPSTREAM_CLIENT && e.getStatus() != 401) {
                    throw e;
                }
            } catch (Exception e) {
                throw AliyunHttpErrors.fromRestClient(e);
            }
        }
        throw last != null ? last : AliyunProviderException.notConfigured("no policy host available");
    }

    /**
     * SSRF 防护：HTTPS、阿里云 OSS 域名、解析到公网地址。
     */
    public static void requireSafeUploadHost(String uploadHost) {
        if (!StringUtils.hasText(uploadHost)) {
            throw AliyunProviderException.invalid("upload_host is empty");
        }
        URI uri;
        try {
            uri = URI.create(uploadHost);
        } catch (IllegalArgumentException e) {
            throw AliyunProviderException.invalid("upload_host is not a valid URL");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw AliyunProviderException.invalid("upload_host must use https");
        }
        String host = uri.getHost();
        if (host == null || !(host.endsWith(".aliyuncs.com") && host.contains(".oss-"))) {
            throw AliyunProviderException.invalid("upload_host is not an Alibaba Cloud OSS endpoint");
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress() || address.isMulticastAddress()) {
                    throw AliyunProviderException.invalid("upload_host resolves to a non-public address");
                }
            }
        } catch (java.net.UnknownHostException e) {
            throw AliyunProviderException.invalid("upload_host cannot be resolved");
        }
    }

    private static String encode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** 供测试与诊断：policy 中可对外暴露的字段（不含任何凭据）。 */
    static Map<String, Object> describePolicy(JsonNode data) {
        return Map.of("uploadDir", data.path("upload_dir").asText(), "maxFileSizeMb", data.path("max_file_size_mb").asLong(),
                "expireInSeconds", data.path("expire_in_seconds").asLong());
    }
}
