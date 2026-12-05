package com.bytedesk.core.config.properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * bytedesk.storage.provider=tencent（腾讯云 COS，企业版）与 bytedesk.tencent.* 配置绑定。
 *
 * <p>保证：provider=tencent 时仅腾讯云路由启用、S3 路由关闭；
 * bytedesk.tencent.* 通过 Docker 环境变量 BYTEDESK_TENCENT_* 同样可绑定；
 * 访问域名末尾 '/' 被规范化。
 */
class BytedeskPropertiesTencentStorageBindingTest {

    private BytedeskProperties bind(Map<String, Object> properties) {
        var source = new MapPropertySource("test", properties);
        return new Binder(ConfigurationPropertySources.from(source)).bind("bytedesk", BytedeskProperties.class).get();
    }

    @Test
    void providerTencentEnablesOnlyTencentRouting() {
        var properties = bind(Map.of(
                "bytedesk.storage.provider", "tencent",
                "bytedesk.tencent.secret-id", "test-secret-id",
                "bytedesk.tencent.secret-key", "test-secret-key",
                "bytedesk.tencent.bucket.location", "ap-guangzhou",
                "bytedesk.tencent.bucket.name", "bytedesk-1250000000",
                "bytedesk.tencent.bucket.domain", "https://bucket.example.com/"));

        assertTrue(properties.isTencentStorageEnabled());
        assertFalse(properties.isS3StorageEnabled());
        assertTrue(properties.isObjectStorageEnabled());
        assertEquals("tencent", properties.getStorageProviderName());

        assertEquals("test-secret-id", properties.resolveTencentSecretId());
        assertEquals("test-secret-key", properties.resolveTencentSecretKey());
        assertEquals("bytedesk-1250000000", properties.resolveTencentBucketName());
        assertEquals("ap-guangzhou", properties.resolveTencentBucketLocation());
        // 末尾 '/' 被去除，避免拼出 https://bucket.example.com//images/x.png
        assertEquals("https://bucket.example.com", properties.resolveTencentBucketDomain());
        assertTrue(properties.isTencentCosConfigured());
    }

    @Test
    void providerTencentIsCaseInsensitive() {
        var properties = bind(Map.of("bytedesk.storage.provider", "Tencent"));

        assertTrue(properties.isTencentStorageEnabled());
        assertEquals("tencent", properties.getStorageProviderName());
    }

    @Test
    void providerLocalKeepsAllObjectStorageDisabled() {
        var properties = bind(Map.of(
                "bytedesk.storage.provider", "local",
                "bytedesk.tencent.secret-id", "test-secret-id",
                "bytedesk.tencent.secret-key", "test-secret-key",
                "bytedesk.tencent.bucket.name", "bytedesk-1250000000"));

        assertFalse(properties.isTencentStorageEnabled());
        assertFalse(properties.isS3StorageEnabled());
        assertFalse(properties.isObjectStorageEnabled());
        assertEquals("local", properties.getStorageProviderName());
    }

    @Test
    void bindsDockerEnvironmentStyleTencentVariables() {
        // Docker 部署经 BYTEDESK_TENCENT_* 环境变量注入，须按 relaxed env 映射到 bytedesk.tencent.*
        Map<String, Object> env = new HashMap<>();
        env.put("BYTEDESK_STORAGE_PROVIDER", "tencent");
        env.put("BYTEDESK_TENCENT_SECRET_ID", "env-secret-id");
        env.put("BYTEDESK_TENCENT_SECRET_KEY", "env-secret-key");
        env.put("BYTEDESK_TENCENT_BUCKET_NAME", "bytedesk-env-1250000000");
        env.put("BYTEDESK_TENCENT_BUCKET_LOCATION", "ap-shanghai");

        var source = new SystemEnvironmentPropertySource("systemEnvironment", env);
        var properties = new Binder(ConfigurationPropertySources.from(source))
                .bind("bytedesk", BytedeskProperties.class).get();

        assertTrue(properties.isTencentStorageEnabled());
        assertEquals("env-secret-id", properties.resolveTencentSecretId());
        assertEquals("env-secret-key", properties.resolveTencentSecretKey());
        assertEquals("bytedesk-env-1250000000", properties.resolveTencentBucketName());
        assertEquals("ap-shanghai", properties.resolveTencentBucketLocation());
        assertNull(properties.resolveTencentBucketDomain());
    }

    @Test
    void incompleteCredentialsReportNotConfigured() {
        var properties = bind(Map.of(
                "bytedesk.storage.provider", "tencent",
                "bytedesk.tencent.secret-id", "only-id"));

        assertTrue(properties.isTencentStorageEnabled());
        assertFalse(properties.isTencentCosConfigured());
    }
}
