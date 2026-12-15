/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-08
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.core.utils;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bytedesk.core.constant.BytedeskConsts;
import com.bytedesk.core.constant.I18Consts;

import lombok.RequiredArgsConstructor;

/**
 * 导出 / 展示场景下的国际化文本处理组件。
 *
 * <p>各 Controller 原本各自持有一套私有 {@code localize*} 方法，逻辑完全一致，
 * 统一收拢到此处。所有方法均以「词条缺失时回退」为原则，不抛异常。</p>
 *
 * <p>与前端 {@code translateString} / {@code formatI18nValue} 行为对齐：</p>
 * <ul>
 *   <li>仅处理以 {@link I18Consts#I18N_PREFIX} 开头的字符串，其它原样返回；</li>
 *   <li>{@link #localizeValue(String, String, Locale)} 额外支持 {@code key|arg1|arg2} 形式传参；</li>
 *   <li>{@link #localizeJoinedValues(String, Locale)} 额外识别 {@code ROLE_*} 前缀的角色名。</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class I18nMessageHelper {

    private static final String JOIN_SEPARATOR = ", ";

    private final MessageSource messageSource;

    /**
     * 按key 查找词条，缺失时返回 defaultMessage。
     */
    public String localize(String key, String defaultMessage, Locale locale) {
        return messageSource.getMessage(key, null, defaultMessage, locale);
    }

    /**
     * 翻译 i18n.* 前缀的国际化 key，非 key 内容原样返回（与前端 translateString 行为对齐）。
     * 空白值返回空串。
     */
    public String localizeI18nKey(String value, Locale locale) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        if (!value.startsWith(I18Consts.I18N_PREFIX)) {
            return value;
        }
        return messageSource.getMessage(value, null, value, locale);
    }

    /**
     * 以 i18n. 开头的 key 翻译为当前语言，支持 {@code |} 分隔传参（{@code key|arg1|arg2}），
     * 其余内容原样返回。空白值返回 fallback。
     */
    public String localizeValue(String value, String fallback, Locale locale) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        if (!value.startsWith(I18Consts.I18N_PREFIX)) {
            return value;
        }
        String[] parts = value.split("\\|");
        String[] args = parts.length > 1 ? Arrays.copyOfRange(parts, 1, parts.length) : null;
        return messageSource.getMessage(parts[0], args, fallback, locale);
    }

    /**
     * 与前端 formatI18nValue 行为保持一致：
     * i18n. 前缀的键翻译为当前语言，支持通过 | 分隔传参，同时识别 ROLE_* 角色名，其余内容原样返回。
     * 空白值原样返回（不做 null -> "" 转换，由调用方按需处理）。
     */
    public String localizeActionValue(String value, Locale locale) {
        if (value == null || value.isBlank()) {
            return value;
        }
        if (!value.startsWith(I18Consts.I18N_PREFIX) && !value.startsWith(BytedeskConsts.ROLE_NAME_PREFIX)) {
            return value;
        }
        String[] parts = value.split("\\|");
        String[] args = parts.length > 1 ? Arrays.copyOfRange(parts, 1, parts.length) : null;
        return messageSource.getMessage(parts[0], args, value, locale);
    }

    /**
     * 逗号分隔的多个值逐个翻译（如 "ROLE_ADMIN, ROLE_USER" -> "组织管理员, 用户"），
     * 支持 ROLE_* 与 i18n.* 前缀，自定义角色名原样保留。
     */
    public String localizeJoinedValues(String joined, Locale locale) {
        if (!StringUtils.hasText(joined)) {
            return "";
        }
        return Arrays.stream(joined.split(JOIN_SEPARATOR))
                .map(value -> {
                    if (value.startsWith(I18Consts.I18N_PREFIX) || value.startsWith(BytedeskConsts.ROLE_NAME_PREFIX)) {
                        return messageSource.getMessage(value, null, value, locale);
                    }
                    return value;
                })
                .collect(Collectors.joining(JOIN_SEPARATOR));
    }

    /**
     * 布尔值翻译（是/否、启用/禁用），词条缺失时回退 true/false。
     * key 拼接规则：{@code keyPrefix + value}，如 {@code export.user.enabled.true}。
     */
    public String localizeBoolean(Boolean value, String keyPrefix, Locale locale) {
        if (value == null) {
            return "";
        }
        return messageSource.getMessage(keyPrefix + value, null, String.valueOf(value), locale);
    }

    /**
     * 枚举值翻译（如 MALE -> 男），枚举名转小写作为词条后缀，未知值原样返回。
     * key 拼接规则：{@code keyPrefix + value.toLowerCase()}，如 {@code export.user.sex.male}。
     */
    public String localizeEnumValue(String value, String keyPrefix, Locale locale) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String key = keyPrefix + value.toLowerCase(Locale.ROOT);
        return messageSource.getMessage(key, null, value, locale);
    }

    /**
     * null 转空串，用于导出时避免单元格出现 "null" 字样。
     */
    public String nullableToEmpty(String value) {
        return value == null ? "" : value;
    }
}
