/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.billing;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;

import lombok.RequiredArgsConstructor;

/**
 * 账单服务（E19 / E20）——<b>占位</b>。
 *
 * <p>官方 SDK {@code com.alibabacloud:modelstudio-20260210} 已在 aliyun/alibabacloud-java-sdk 仓库中，
 * 但尚未发布到 Maven Central（2026-12-02 核实）。在可引入官方 SDK 并核验 endpoint / 签名 / 参数编码之前，
 * 本服务不发起任何上游调用，统一返回 NOT_CONFIGURED。</p>
 *
 * https://help.aliyun.com/zh/model-studio/api-modelstudio-2026-02-10-getbillingoverview
 * https://help.aliyun.com/zh/model-studio/api-modelstudio-2026-02-10-getbillingtrend
 */
@Service
@RequiredArgsConstructor
@EnableConfigurationProperties(AliyunBillingProperties.class)
public class AliyunBillingService {

    private final AliyunBillingProperties properties;

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    public Object overview(String billMonth, String groupByCode) {
        throw notImplemented();
    }

    public Object trend(String granularity, String start, String end, String groupByCode) {
        throw notImplemented();
    }

    private AliyunProviderException notImplemented() {
        if (!properties.isEnabled()) {
            return AliyunProviderException.notConfigured(
                    "Billing API is disabled (spring.ai.aliyun.billing.enabled=false); the official modelstudio-20260210 SDK is not yet available on Maven Central");
        }
        return AliyunProviderException.notConfigured(
                "Billing API is not implemented yet: waiting for the official modelstudio-20260210 SDK to be published to Maven Central");
    }
}
