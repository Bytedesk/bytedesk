/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 17:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun;

import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.llm_provider.LlmProviderRestService;
import com.bytedesk.ai.springai.config.AcceptEncodingIdentityRestClientCustomizer;
import com.bytedesk.core.enums.LevelEnum;
import com.bytedesk.core.llm.LlmProviderConstants;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserEntity;

import lombok.extern.slf4j.Slf4j;

/**
 * 百炼扩展接口共用的凭据 / RestClient 解析（规划 §3.2）。
 *
 * <p>与既有 {@code AliyunOpenaiResponseService} 不同，本类采用 <b>失败关闭</b>：</p>
 * <ul>
 * <li>指定 {@code providerUid} 时必须存在、未删除、已启用、类型与协议匹配，且属于当前租户
 *     （平台级 provider 对所有租户可见）；任何一项不满足直接抛
 *     {@link AliyunProviderException}，<b>不回退</b>到其他 provider 或全局配置；</li>
 * <li>凭据：provider 自身 Key 优先；仅平台级 provider 允许回退全局 Key；组织级缺 Key 即阻断；</li>
 * <li>未指定 {@code providerUid} 时只使用全局配置，且要求 {@code spring.ai.aliyun.rest.allow-global=true}
 *     （默认 false），避免共享账号被所有租户无条件使用；</li>
 * <li>整个扩展接口集默认关闭（{@code spring.ai.aliyun.rest.enabled=false}），需显式开启。</li>
 * </ul>
 *
 * <p>鉴权由 Controller 层 {@code @PreAuthorize} 与 {@link com.bytedesk.ai.provider.aliyun.AliyunAdminAccess}
 * 负责；本类只负责「provider 可用且属于当前租户」。</p>
 */
@Slf4j
@Component
public class AliyunRestClientSupport {

    public static final String ENABLED_PROPERTY = "spring.ai.aliyun.rest.enabled";

    public static final String ALLOW_GLOBAL_PROPERTY = "spring.ai.aliyun.rest.allow-global";

    /** DashScope 原生协议：provider.type = dashscope，baseUrl 以 /api/v1 结尾 */
    public static final String PROTOCOL_DASHSCOPE = LlmProviderConstants.DASHSCOPE;

    /** OpenAI 兼容协议：provider.type = aliyun_openai，baseUrl 以 /compatible-mode/v1 结尾 */
    public static final String PROTOCOL_OPENAI = LlmProviderConstants.ALIYUN_OPENAI;

    private static final String PLACEHOLDER_KEY = "sk-xxx";

    private final RestClient.Builder restClientBuilder;

    private final AcceptEncodingIdentityRestClientCustomizer customizer;

    private final ObjectProvider<LlmProviderRestService> llmProviderRestServiceProvider;

    private final ObjectProvider<AuthService> authServiceProvider;

    private final String globalDashscopeApiKey;

    private final String globalDashscopeBaseUrl;

    private final String globalOpenaiApiKey;

    private final String globalOpenaiBaseUrl;

    private final boolean enabled;

    private final boolean allowGlobal;

    public AliyunRestClientSupport(
            RestClient.Builder restClientBuilder,
            AcceptEncodingIdentityRestClientCustomizer customizer,
            ObjectProvider<LlmProviderRestService> llmProviderRestServiceProvider,
            ObjectProvider<AuthService> authServiceProvider,
            @Value("${spring.ai.dashscope.api-key:}") String globalDashscopeApiKey,
            @Value("${spring.ai.dashscope.base-url:}") String globalDashscopeBaseUrl,
            @Value("${spring.ai.aliyun_openai.api-key:}") String globalOpenaiApiKey,
            @Value("${spring.ai.aliyun_openai.base-url:}") String globalOpenaiBaseUrl,
            @Value("${" + ENABLED_PROPERTY + ":false}") boolean enabled,
            @Value("${" + ALLOW_GLOBAL_PROPERTY + ":false}") boolean allowGlobal) {
        this.restClientBuilder = restClientBuilder;
        this.customizer = customizer;
        this.llmProviderRestServiceProvider = llmProviderRestServiceProvider;
        this.authServiceProvider = authServiceProvider;
        this.globalDashscopeApiKey = globalDashscopeApiKey;
        this.globalDashscopeBaseUrl = globalDashscopeBaseUrl;
        this.globalOpenaiApiKey = globalOpenaiApiKey;
        this.globalOpenaiBaseUrl = globalOpenaiBaseUrl;
        this.enabled = enabled;
        this.allowGlobal = allowGlobal;
    }

    /** 解析后的连接：已规范化的 baseUrl（不含资源路径）、apiKey 与配置好鉴权的 RestClient。 */
    public record AliyunConnection(String baseUrl, String apiKey, String providerUid, RestClient restClient) {
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isAllowGlobal() {
        return allowGlobal;
    }

    /**
     * 要求扩展接口已开启，否则抛 NOT_CONFIGURED。
     */
    public void requireEnabled() {
        if (!enabled) {
            throw AliyunProviderException.notConfigured(
                    "Aliyun REST extension is disabled (set " + ENABLED_PROPERTY + "=true to enable)");
        }
    }

    /**
     * 解析指定协议的连接（失败关闭）。
     *
     * @param protocol     {@link #PROTOCOL_DASHSCOPE} 或 {@link #PROTOCOL_OPENAI}
     * @param providerUid  可空；为空时使用全局配置（需 allow-global）
     * @param normalizeUrl baseUrl 规范化函数（由各协议提供）
     */
    public AliyunConnection require(String protocol, String providerUid, java.util.function.UnaryOperator<String> normalizeUrl) {
        requireEnabled();
        if (!StringUtils.hasText(providerUid)) {
            return globalConnection(protocol, normalizeUrl);
        }
        LlmProviderEntity provider = requireProvider(protocol, providerUid);
        String apiKey = resolveApiKey(provider);
        if (!StringUtils.hasText(apiKey)) {
            throw AliyunProviderException.notConfigured(
                    "apiKey is not configured for provider " + providerUid + " (organization-level providers never fall back)");
        }
        String baseUrl = StringUtils.hasText(provider.getBaseUrl())
                ? provider.getBaseUrl()
                : defaultBaseUrl(protocol);
        String normalized = normalizeUrl.apply(baseUrl);
        return new AliyunConnection(normalized, apiKey, providerUid, buildRestClient(normalized, apiKey));
    }

    /**
     * 仅判断是否可用（不抛异常），供 Controller 预检与 /config 接口使用。
     */
    public boolean isAvailable(String protocol, String providerUid) {
        if (!enabled) {
            return false;
        }
        try {
            require(protocol, providerUid, java.util.function.UnaryOperator.identity());
            return true;
        } catch (AliyunProviderException ex) {
            return false;
        }
    }

    /**
     * 当前生效端点（不含资源路径），用于 /config 排障；不暴露 Key。
     */
    public String resolveEndpoint(String protocol, String providerUid, java.util.function.UnaryOperator<String> normalizeUrl) {
        return require(protocol, providerUid, normalizeUrl).baseUrl();
    }

    // ==================== provider 校验（失败关闭） ====================

    LlmProviderEntity requireProvider(String protocol, String providerUid) {
        LlmProviderRestService restService = llmProviderRestServiceProvider.getIfAvailable();
        if (restService == null) {
            throw AliyunProviderException.notConfigured("LlmProviderRestService is not available");
        }
        Optional<LlmProviderEntity> optional = restService.findByUid(providerUid);
        if (optional.isEmpty()) {
            throw AliyunProviderException.notConfigured("LlmProvider not found: " + providerUid);
        }
        LlmProviderEntity provider = optional.get();
        if (provider.isDeleted()) {
            throw AliyunProviderException.notConfigured("LlmProvider deleted: " + providerUid);
        }
        if (Boolean.FALSE.equals(provider.getEnabled())) {
            throw AliyunProviderException.notConfigured("LlmProvider disabled: " + providerUid);
        }
        if (!protocol.equals(provider.getType())) {
            throw AliyunProviderException.invalid("LlmProvider type mismatch: expected " + protocol + " but was "
                    + provider.getType());
        }
        requireTenantAccess(provider);
        return provider;
    }

    /**
     * 租户校验：平台级 provider 对所有租户可见；组织级 provider 仅同组织或超级管理员可用。
     */
    private void requireTenantAccess(LlmProviderEntity provider) {
        if (LevelEnum.PLATFORM.name().equals(provider.getLevel())) {
            return;
        }
        AuthService authService = authServiceProvider.getIfAvailable();
        if (authService == null) {
            throw AliyunProviderException.forbidden("Authentication is required to use organization-level providers");
        }
        UserEntity user = authService.getCurrentUser();
        if (user == null) {
            throw AliyunProviderException.forbidden("Authentication is required to use organization-level providers");
        }
        if (user.isSuperUser()) {
            return;
        }
        String userOrgUid = user.getOrgUid();
        if (!StringUtils.hasText(userOrgUid) || !userOrgUid.equals(provider.getOrgUid())) {
            throw AliyunProviderException.forbidden("LlmProvider does not belong to the current organization");
        }
    }

    // ==================== 凭据 / URL ====================

    String resolveApiKey(LlmProviderEntity provider) {
        String key = provider.getApiKey();
        if (isConfiguredKey(key)) {
            return key;
        }
        if (LevelEnum.PLATFORM.name().equals(provider.getLevel()) && isConfiguredKey(globalApiKeyFor(provider.getType()))) {
            log.info("Platform aliyun provider {} apiKey empty, fallback to global config", provider.getUid());
            return globalApiKeyFor(provider.getType());
        }
        return null;
    }

    private AliyunConnection globalConnection(String protocol, java.util.function.UnaryOperator<String> normalizeUrl) {
        if (!allowGlobal) {
            throw AliyunProviderException.notConfigured("providerUid is required (set " + ALLOW_GLOBAL_PROPERTY
                    + "=true to allow the shared global configuration)");
        }
        String apiKey = globalApiKeyFor(protocol);
        if (!isConfiguredKey(apiKey)) {
            throw AliyunProviderException.notConfigured("global apiKey is not configured for " + protocol);
        }
        String baseUrl = StringUtils.hasText(globalBaseUrlFor(protocol)) ? globalBaseUrlFor(protocol) : defaultBaseUrl(protocol);
        String normalized = normalizeUrl.apply(baseUrl);
        return new AliyunConnection(normalized, apiKey, null, buildRestClient(normalized, apiKey));
    }

    private String globalApiKeyFor(String protocol) {
        return PROTOCOL_OPENAI.equals(protocol) ? globalOpenaiApiKey : globalDashscopeApiKey;
    }

    private String globalBaseUrlFor(String protocol) {
        return PROTOCOL_OPENAI.equals(protocol) ? globalOpenaiBaseUrl : globalDashscopeBaseUrl;
    }

    static String defaultBaseUrl(String protocol) {
        return PROTOCOL_OPENAI.equals(protocol)
                ? "https://dashscope.aliyuncs.com/compatible-mode/v1"
                : "https://dashscope.aliyuncs.com/api/v1";
    }

    public static boolean isConfiguredKey(String key) {
        return StringUtils.hasText(key) && !PLACEHOLDER_KEY.equalsIgnoreCase(key);
    }

    RestClient buildRestClient(String baseUrl, String apiKey) {
        RestClient.Builder builder = restClientBuilder.clone()
                .requestFactory(requestFactory(false))
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Accept", "application/json");
        customizer.customizeForBaseUrl(builder, baseUrl);
        return builder.build();
    }

    /** 无鉴权客户端，供 OSS 直传等第三方 host 使用。 */
    public RestClient buildAnonymousRestClient(String baseUrl) {
        RestClient.Builder builder = restClientBuilder.clone()
                .requestFactory(requestFactory(false));
        customizer.customizeForBaseUrl(builder, baseUrl);
        return builder.build();
    }

    /**
     * Apache HttpClient 5 默认会对 503 等响应自动重试（{@code HttpRequestRetryExec}），对非幂等的 POST
     * 既不安全，也会把上游故障放大为分钟级延迟。这里显式关闭自动重试：上游 5xx 直接按 UPSTREAM_SERVER 返回，
     * 由调用方决定是否重试。
     *
     * @param streaming true 时放宽读取超时（SSE 长连接），否则使用 60s
     */
    private volatile ClientHttpRequestFactory defaultRequestFactory;

    private volatile ClientHttpRequestFactory streamingRequestFactory;

    /** 共享的 HttpClient 工厂：按是否流式各一个，避免每次请求新建连接池。 */
    ClientHttpRequestFactory requestFactory(boolean streaming) {
        ClientHttpRequestFactory cached = streaming ? streamingRequestFactory : defaultRequestFactory;
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            cached = streaming ? streamingRequestFactory : defaultRequestFactory;
            if (cached != null) {
                return cached;
            }
            org.apache.hc.client5.http.config.ConnectionConfig connectionConfig = org.apache.hc.client5.http.config.ConnectionConfig
                    .custom().setConnectTimeout(org.apache.hc.core5.util.Timeout.ofSeconds(CONNECT_TIMEOUT_SECONDS)).build();
            org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager connectionManager =
                    org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder.create()
                            .setDefaultConnectionConfig(connectionConfig)
                            .build();
            org.apache.hc.client5.http.impl.classic.CloseableHttpClient httpClient = org.apache.hc.client5.http.impl.classic.HttpClientBuilder
                    .create()
                    .setConnectionManager(connectionManager)
                    .disableAutomaticRetries()
                    .disableContentCompression()
                    .build();
            HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(httpClient);
            // SSE 长连接：不设读取超时（0），由 SseEmitter 的 timeout 控制生命周期
            factory.setReadTimeout(streaming ? 0 : READ_TIMEOUT_SECONDS * 1000);
            if (streaming) {
                streamingRequestFactory = factory;
            } else {
                defaultRequestFactory = factory;
            }
            return factory;
        }
    }

    private static final int CONNECT_TIMEOUT_SECONDS = 10;

    private static final int READ_TIMEOUT_SECONDS = 60;

    /** 当前登录用户（可空），供需要区分管理员的 Service 使用。 */
    public UserEntity currentUser() {
        AuthService authService = authServiceProvider.getIfAvailable();
        return authService == null ? null : authService.getCurrentUser();
    }

    /** 当前登录用户是否组织管理员 / 超级管理员。 */
    public boolean isOrgAdminOrSuperUser() {
        AuthService authService = authServiceProvider.getIfAvailable();
        return authService != null && authService.isOrgAdminOrSuperUser();
    }
}
