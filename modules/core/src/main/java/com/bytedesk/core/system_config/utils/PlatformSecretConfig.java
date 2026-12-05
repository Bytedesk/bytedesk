/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-09-15 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.system_config.utils;

import org.jasypt.encryption.StringEncryptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 将容器中的 Jasypt StringEncryptor（starter 提供）接入 PlatformSecretUtils 静态持有器。
 *
 * <p>只注入 {@link ObjectProvider} 延迟解析器，真正取 bean 推迟到首次加解密时：
 * 本类位于 modules/core，而 jasyptStringEncryptor 由 starter 的 JasyptConfig 注册，
 * 两者 bean 创建顺序无保证；若在此处 {@code @PostConstruct} 立即 getIfAvailable()，
 * 早于对方定义可见时会拿到 null 且永不恢复，导致 DB 中 ENC(...) 密文无法解密。</p>
 *
 * <p>无实现时（如单模块测试环境）跳过，PlatformSecretUtils 以明文透传兼容运行。</p>
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class PlatformSecretConfig {

    private final ObjectProvider<StringEncryptor> stringEncryptorProvider;

    @PostConstruct
    public void init() {
        PlatformSecretUtils.init(stringEncryptorProvider::getIfAvailable);
        if (stringEncryptorProvider.getIfAvailable() != null) {
            log.info("PlatformSecretUtils initialized with lazy StringEncryptor resolver");
        } else {
            // 仅提示，不视为失败：首次解密时会再尝试解析
            log.warn("StringEncryptor not resolvable yet at init, will resolve lazily on first use");
        }
    }
}
