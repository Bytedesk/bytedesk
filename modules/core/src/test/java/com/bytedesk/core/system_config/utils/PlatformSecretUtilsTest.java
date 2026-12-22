/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-04 13:30:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-04 13:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.system_config.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReference;

import org.jasypt.encryption.StringEncryptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;

/**
 * PlatformSecretUtils 延迟解析测试：
 * - 解密发生在 encryptor 可用之前时先返回原值；之后 encryptor 可用时无需重新 init 即可正常解密
 *   （复现线上：PlatformSecretConfig @PostConstruct 早于 jasyptStringEncryptor 注册，导致永久未初始化）
 * - 延迟 supplier 始终无实现时明文透传，不抛异常
 */
class PlatformSecretUtilsTest {

    @AfterEach
    void tearDown() {
        PlatformSecretUtils.init(null);
    }

    @Test
    void resolvesEncryptorLazilyOnEachCall() {
        AtomicReference<StringEncryptor> holder = new AtomicReference<>();
        PlatformSecretUtils.init(holder::get);

        // encryptor 尚未就绪：返回原密文而非抛异常
        assertEquals("ENC(cipher)", PlatformSecretUtils.decrypt("ENC(cipher)"));

        // 之后 encryptor 就绪：无需再次 init，下一次解密即可生效
        holder.set(new PrefixEncryptor("A"));
        assertEquals("A:cipher", PlatformSecretUtils.decrypt("ENC(cipher)"));
        assertEquals("ENC(A_enc_plain)", PlatformSecretUtils.encrypt("plain"));
    }

    @Test
    void reinitReplacesResolver() {
        PlatformSecretUtils.init(() -> new PrefixEncryptor("A"));
        assertEquals("A:x", PlatformSecretUtils.decrypt("ENC(x)"));

        PlatformSecretUtils.init(() -> new PrefixEncryptor("B"));
        assertEquals("B:x", PlatformSecretUtils.decrypt("ENC(x)"));
    }

    @Test
    void passesThroughWhenEncryptorNeverAvailable() {
        PlatformSecretUtils.init(null);

        assertEquals("plain", PlatformSecretUtils.decrypt("plain"));
        assertEquals("ENC(cipher)", PlatformSecretUtils.decrypt("ENC(cipher)"));
        assertEquals("plain", PlatformSecretUtils.encrypt("plain"));
        assertTrue(PlatformSecretUtils.isEncrypted("ENC(x)"));
        assertNull(PlatformSecretUtils.decrypt(null));
    }

    /**
     * 线上复现（启动报 "StringEncryptor 未初始化，无法解密 ENC(...)"）：
     * 若某个 bean 在 @PostConstruct 阶段解密，且它先于 PlatformSecretConfig 初始化，
     * 此时静态解析器尚未安装，解密必然失败并返回原密文——与 jasyptStringEncryptor 是否已创建无关。
     *
     * 因此启动期的 DB 密文解密必须放到 SmartInitializingSingleton#afterSingletonsInstantiated，
     * 该阶段在所有 @PostConstruct（含 PlatformSecretConfig.init）之后执行。
     */
    @Test
    void postConstructDecryptFailsWhenConsumerInitializesBeforePlatformSecretConfig() {
        PlatformSecretUtils.init(null);

        new ApplicationContextRunner()
                .withUserConfiguration(EarlyConsumer.class, EncryptorConfig.class, PlatformSecretConfig.class)
                .run(context -> {
                    // @PostConstruct 阶段：PlatformSecretConfig 尚未安装解析器，解密失败返回原值
                    assertEquals("ENC(secret)", context.getBean(EarlyConsumer.class).getDecryptedAtPostConstruct());
                    // afterSingletonsInstantiated 阶段：解析器已就绪，解密成功
                    assertEquals("A:secret", context.getBean(EarlyConsumer.class).getDecryptedAfterSingletons());
                });
    }

    @Test
    void fallsBackToPlaintextWhenNoEncryptorDefinitionExists() {
        PlatformSecretUtils.init(null);

        new ApplicationContextRunner()
                .withUserConfiguration(PlatformSecretConfig.class, EarlyConsumer.class)
                .run(context -> {
                    assertEquals("ENC(secret)", context.getBean(EarlyConsumer.class).getDecryptedAtPostConstruct());
                    assertEquals("ENC(secret)", context.getBean(EarlyConsumer.class).getDecryptedAfterSingletons());
                });
    }

    @Configuration
    static class EncryptorConfig {
        @Bean(name = "jasyptStringEncryptor")
        StringEncryptor jasyptStringEncryptor() {
            return new PrefixEncryptor("A");
        }
    }

    /**
     * 模拟 SystemConfigUploadApplier 这类需要在启动期解密 DB 覆盖值的 bean。
     * 注册顺序放在 PlatformSecretConfig 之前，强制其先初始化。
     */
    @Configuration
    static class EarlyConsumer implements SmartInitializingSingleton {
        String decryptedAtPostConstruct;
        String decryptedAfterSingletons;

        @PostConstruct
        void init() {
            decryptedAtPostConstruct = PlatformSecretUtils.decrypt("ENC(secret)");
        }

        @Override
        public void afterSingletonsInstantiated() {
            decryptedAfterSingletons = PlatformSecretUtils.decrypt("ENC(secret)");
        }

        String getDecryptedAtPostConstruct() {
            return decryptedAtPostConstruct;
        }

        String getDecryptedAfterSingletons() {
            return decryptedAfterSingletons;
        }
    }

    private static final class PrefixEncryptor implements StringEncryptor {
        private final String prefix;

        private PrefixEncryptor(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public String encrypt(String message) {
            return prefix + "_enc_" + message;
        }

        @Override
        public String decrypt(String encryptedMessage) {
            return prefix + ":" + encryptedMessage;
        }
    }
}
