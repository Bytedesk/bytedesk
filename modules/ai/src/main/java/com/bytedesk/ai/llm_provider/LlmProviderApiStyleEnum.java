/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 21:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.llm_provider;

import java.util.Locale;

/**
 * LLM 供应商对话接口的 API 风格。
 *
 * <p>
 * API 风格描述的是供应商端点所实现的协议（由 baseUrl 决定），因此挂在供应商级别
 * {@link LlmProviderEntity#getApiStyle()}，而不是机器人级别。
 * </p>
 * <ul>
 * <li>{@link #CHAT_COMPLETIONS}：默认。{@code /v1/chat/completions}，所有 OpenAI 兼容端点均支持。</li>
 * <li>{@link #RESPONSES}：{@code /v1/responses}，要求当前 endpoint 明确实现 OpenAI Responses API。
 * 对所有 provider 类型开放（OpenAI / 智谱 / DeepSeek / 火山方舟 / 阿里云百炼等均已提供 OpenAI 兼容的
 * Responses 端点），是否真正支持由端点决定，不在持久层按类型拦截。</li>
 * </ul>
 *
 * <p>
 * wire/database 值固定为枚举名（{@code CHAT_COMPLETIONS} / {@code RESPONSES}）。
 * </p>
 *
 * @author bytedesk.com
 */
public enum LlmProviderApiStyleEnum {

    /** 默认：/v1/chat/completions，所有 OpenAI 兼容端点 */
    CHAT_COMPLETIONS,

    /** /v1/responses，要求当前 endpoint 明确支持 */
    RESPONSES;

    /**
     * 解析 wire/database 值；大小写不敏感。
     *
     * @param value 原始值
     * @return 对应枚举
     * @throws IllegalArgumentException 值为空或不在枚举范围内
     */
    public static LlmProviderApiStyleEnum of(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("apiStyle must not be blank");
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("apiStyle must be one of [CHAT_COMPLETIONS, RESPONSES], got: " + value);
        }
    }

    /**
     * 是否为 Responses 风格（null 安全）。
     */
    public static boolean isResponses(String value) {
        return RESPONSES.name().equals(value);
    }
}
