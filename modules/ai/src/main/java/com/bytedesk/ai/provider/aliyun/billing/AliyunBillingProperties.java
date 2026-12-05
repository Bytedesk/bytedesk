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

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * 账单接口配置（E19 / E20）。
 *
 * <p><b>当前为占位</b>：官方 {@code modelstudio-20260210} SDK 尚未发布到 Maven Central，endpoint、认证
 * （AccessKey 签名）与嵌套参数编码尚未核实，因此 {@code enabled} 默认 false 且没有实现调用逻辑。
 * SDK 发布后按规划 §3.4.5 接入：凭据由部署环境 / 官方凭据链提供，使用最小权限 RAM 身份，金额保留字符串。</p>
 */
@Data
@ConfigurationProperties(prefix = "spring.ai.aliyun.billing")
public class AliyunBillingProperties {

    /** 默认关闭；SDK 接入完成前即使置为 true 也只会返回「未实现」。 */
    private boolean enabled = false;

    /** 地域 ID，预留（SDK 接入时使用）。 */
    private String regionId = "cn-beijing";
}
