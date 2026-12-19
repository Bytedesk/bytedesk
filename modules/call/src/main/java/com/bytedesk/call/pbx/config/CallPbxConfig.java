/*
 * @Author: GitHub Copilot
 * @Date: 2026-12-18
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.call.pbx.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.bytedesk.call.pbx.CallPbxProperties;
import com.bytedesk.call.pbx.PbxProviderEnum;

import lombok.extern.slf4j.Slf4j;

/**
 * Validates {@code bytedesk.call.provider} once at startup. An unsupported value fails the
 * application with an explicit message instead of silently falling back to FreeSWITCH.
 * The default ({@code freeswitch}) keeps every existing deployment unchanged.
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(CallPbxProperties.class)
public class CallPbxConfig {

    @Bean
    public PbxProviderEnum callPbxProvider(CallPbxProperties properties) {
        PbxProviderEnum provider = properties.providerEnum();
        log.info("Call PBX provider = {}", provider.name().toLowerCase());
        return provider;
    }
}
