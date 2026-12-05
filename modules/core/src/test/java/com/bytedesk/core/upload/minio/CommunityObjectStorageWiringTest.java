package com.bytedesk.core.upload.minio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.modelmapper.ModelMapper;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.core.env.Environment;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.uid.UidUtils;
import com.bytedesk.core.upload.UploadRepository;
import com.bytedesk.core.upload.storage.UploadObjectStorage;
import com.bytedesk.core.upload.storage.UploadObjectStorageService;

/**
 * 社区版（不加载 enterprise）下，S3/MinIO 对象存储实现由 modules/core 自身提供：
 * UploadObjectStorage SPI 必须能解析到 UploadObjectStorageService，且类均位于 core 包。
 */
class CommunityObjectStorageWiringTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withUserConfiguration(CommunityUploadConfig.class)
        .withPropertyValues("bytedesk.storage.provider=s3")
        .withPropertyValues("bytedesk.upload.dir=target/test-uploads");

    @Test
    void objectStorageSpiIsProvidedByCoreWithoutEnterprise() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            UploadObjectStorage storage = context.getBean(UploadObjectStorage.class);
            assertThat(storage).isInstanceOf(UploadObjectStorageService.class);
            assertThat(storage.isEnabled()).isTrue();
            // 实现类必须位于 core，而非 enterprise
            assertThat(storage.getClass().getPackageName()).isEqualTo("com.bytedesk.core.upload.storage");
            assertThat(context.getBean(UploadMinioService.class).getClass().getPackageName())
                .isEqualTo("com.bytedesk.core.upload.minio");
        });
    }

    @Test
    void providerLocalDisablesObjectStorage() {
        new ApplicationContextRunner()
            .withUserConfiguration(CommunityUploadConfig.class)
            .withPropertyValues("bytedesk.storage.provider=local")
            .withPropertyValues("bytedesk.upload.dir=target/test-uploads")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(UploadObjectStorage.class).isEnabled()).isFalse();
            });
    }

    /**
     * 仅扫描 core 的 upload 包（不包含任何 enterprise 类），模拟社区版构建。
     * UploadConfig / UploadRestService / UploadMinioService / UploadObjectStorageService / ValidationService
     * 等均由 core 自身装配；仅对 AuthService 与 UidUtils 等外部依赖提供 mock。
     */
    @Configuration
    @ComponentScan(basePackages = "com.bytedesk.core.upload")
    static class CommunityUploadConfig {

        @Bean
        BytedeskProperties bytedeskProperties(Environment env) {
            // 直接构造不经 @ConfigurationProperties 绑定，按 upload.properties 的键显式回填关键值
            BytedeskProperties props = new BytedeskProperties();
            props.getUpload().setDir("target/test-uploads");
            props.getUpload().setUrl("http://127.0.0.1:9003");
            props.getStorage().setProvider(env.getProperty("bytedesk.storage.provider", "local"));
            props.getStorage().setEndpoint(env.getProperty("bytedesk.storage.endpoint", "http://127.0.0.1:19000"));
            props.getStorage().setAccessKey(env.getProperty("bytedesk.storage.access-key", "test"));
            props.getStorage().setSecretKey(env.getProperty("bytedesk.storage.secret-key", "test"));
            return props;
        }

        @Bean
        com.bytedesk.core.system_config.SystemConfigUploadApplier systemConfigUploadApplier() {
            // UploadConfig 依赖；此处仅需让真实 UploadConfig 可装配，不需要 JPA/数据源
            return org.mockito.Mockito.mock(com.bytedesk.core.system_config.SystemConfigUploadApplier.class);
        }

        @Bean
        com.fasterxml.jackson.databind.ObjectMapper objectMapper() {
            return new com.fasterxml.jackson.databind.ObjectMapper();
        }

        @Bean
        AuthService authService() {
            return org.mockito.Mockito.mock(AuthService.class);
        }

        @Bean
        UidUtils uidUtils() {
            return org.mockito.Mockito.mock(UidUtils.class);
        }

        @Bean
        ModelMapper modelMapper() {
            return new ModelMapper();
        }

        @Bean
        UploadRepository uploadRepository() {
            return org.mockito.Mockito.mock(UploadRepository.class);
        }
    }
}
