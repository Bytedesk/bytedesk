/*
 * @Author: jackning 270580156@qq.com
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.login_log;

import com.bytedesk.core.base.BaseResponse;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

/**
 * 登录/改密审计日志响应。
 *
 * <p>手机号/邮箱在 {@code LoginLogRestService#convertToResponse} 中按请求的 mask 参数脱敏。</p>
 */
@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
public class LoginLogResponse extends BaseResponse {

    private static final long serialVersionUID = 1L;

    private String category;

    private String method;

    private String result;

    private String failReason;

    private String identifier;

    private String identifierType;

    private String username;

    private String nickname;

    private String mobile;

    private String email;

    private String operatorUid;

    private String ip;

    private String ipLocation;

    private String channel;

    private String userAgent;

    private String extra;
}
