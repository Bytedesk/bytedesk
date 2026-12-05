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

import com.bytedesk.core.base.BaseRequest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

/**
 * 登录/改密审计日志查询条件。
 *
 * <p>时间范围复用 BaseRequest.startAt / endAt（按 createdAt 过滤）。</p>
 */
@Data
@SuperBuilder
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = false)
@AllArgsConstructor
@NoArgsConstructor
public class LoginLogRequest extends BaseRequest {

    private static final long serialVersionUID = 1L;

    /** 默认按创建时间倒序（审计日志只追加，updatedAt 无意义） */
    @Builder.Default
    private String sortBy = "createdAt";

    /** {@link LoginLogCategoryEnum#name()}，为空表示全部 */
    private String category;

    /** {@link LoginLogResultEnum#name()} */
    private String result;

    /** {@link LoginMethodEnum#name()} */
    private String method;

    /** {@link LoginLogIdentifierTypeEnum#name()} */
    private String identifierType;

    /** 关键字：同时模糊匹配 identifier / username / nickname / mobile / email */
    private String keyword;

    /** 精确匹配命中用户 uid */
    private String targetUserUid;

    /** 模糊匹配失败原因 key */
    private String failReason;

    private String ip;

    private String ipLocation;

    /** 是否脱敏手机号/邮箱，默认 true（D4） */
    @Builder.Default
    private Boolean mask = Boolean.TRUE;

    @Override
    public String toString() {
        // 避免日志误打印查询条件中的手机号/邮箱明文
        return "LoginLogRequest(category=" + category + ", result=" + result + ", method=" + method
                + ", identifierType=" + identifierType + ", targetUserUid=" + targetUserUid
                + ", startAt=" + getStartAt() + ", endAt=" + getEndAt()
                + ", pageNumber=" + getPageNumber() + ", pageSize=" + getPageSize() + ")";
    }

    /**
     * 校验并规范化入参：非法枚举值直接归 null（不抛错，避免脏参数打断查询）；
     * 并将默认排序强制为 createdAt。
     */
    public void normalize() {
        category = parseEnum(LoginLogCategoryEnum.class, category);
        result = parseEnum(LoginLogResultEnum.class, result);
        // 统一规范成枚举名，否则 SQL equal(method, 'username') 与存储的 'USERNAME' 不匹配
        LoginMethodEnum parsedMethod = LoginMethodEnum.fromValue(method);
        method = parsedMethod == null ? null : parsedMethod.name();
        LoginLogIdentifierTypeEnum parsedIdentifierType = LoginLogIdentifierTypeEnum.fromValue(identifierType);
        identifierType = parsedIdentifierType == null ? null : parsedIdentifierType.name();
        if (sortBy == null || sortBy.isBlank()) {
            sortBy = "createdAt";
        }
        if (mask == null) {
            mask = Boolean.TRUE;
        }
    }

    private static <E extends Enum<E>> String parseEnum(Class<E> type, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(trimmed)) {
                return constant.name();
            }
        }
        return null;
    }
}
