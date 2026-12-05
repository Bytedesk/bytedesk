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

/**
 * 用户提交的身份标识类型（{@code LoginLogEntity.identifierType}）。
 */
public enum LoginLogIdentifierTypeEnum {
    /** 用户名 */
    USERNAME,
    /** 手机号（含国家码） */
    MOBILE,
    /** 邮箱 */
    EMAIL,
    /** 第三方 provider 返回的 openid / unionId / sub 等 */
    OPEN_ID,
    /** LDAP 账号 / DN */
    LDAP_UID;

    public static LoginLogIdentifierTypeEnum fromValue(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        for (LoginLogIdentifierTypeEnum type : values()) {
            if (type.name().equalsIgnoreCase(trimmed)) {
                return type;
            }
        }
        return null;
    }
}
