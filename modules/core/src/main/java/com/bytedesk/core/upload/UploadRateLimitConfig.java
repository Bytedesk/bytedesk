/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-04
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.upload;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * 匿名上传限流配置。社区版/企业版均生效（Servlet Filter），不依赖企业版 AOP 切面。
 */
@Data
@Component
@ConfigurationProperties(prefix = "bytedesk.upload.rate-limit")
public class UploadRateLimitConfig {

    /** 是否启用 */
    private boolean enabled = true;

    /** 每分钟每 IP 允许的上传请求数 */
    private int perIpPerMinute = 30;

    /** 全局每分钟允许的上传请求数（0 表示不限） */
    private int globalPerMinute = 0;

    /** 计数状态最大条目数，防止伪造高基数 IP 导致内存膨胀；超出后按 LRU 淘汰 */
    private int maxTrackedIps = 100_000;
}
