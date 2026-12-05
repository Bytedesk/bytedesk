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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.bytedesk.ai.provider.aliyun.AliyunProviderException;

/** 账单占位：无论开关如何都返回 NOT_CONFIGURED，且不发起上游调用。 */
class AliyunBillingServiceTest {

    @Test
    void disabledByDefaultAndReturnsNotConfigured() {
        AliyunBillingProperties properties = new AliyunBillingProperties();
        AliyunBillingService service = new AliyunBillingService(properties);
        assertFalse(service.isEnabled());
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> service.overview("2026-11", "MAAS_TYPE"));
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, ex.getKind());
        assertEquals(503, ex.httpStatus());
        assertTrue(ex.getMessage().contains("disabled"));
    }

    @Test
    void enabledStillReturnsNotConfiguredUntilSdkIsAvailable() {
        AliyunBillingProperties properties = new AliyunBillingProperties();
        properties.setEnabled(true);
        AliyunBillingService service = new AliyunBillingService(properties);
        assertTrue(service.isEnabled());
        AliyunProviderException ex = assertThrows(AliyunProviderException.class,
                () -> service.trend("DAY", "2026-11-01", "2026-11-30", "BASE_MODEL"));
        assertEquals(AliyunProviderException.Kind.NOT_CONFIGURED, ex.getKind());
        assertTrue(ex.getMessage().contains("not implemented"));
    }
}
