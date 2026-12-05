/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.tools;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Kimi 计算 Token 请求
 * https://platform.kimi.com/docs/api/estimate
 *
 * <pre>
 * POST https://api.moonshot.cn/v1/tokenizers/estimate-token-count
 * </pre>
 *
 * <p>
 * 输入结构与 chat completion 基本一致：{@code messages} 元素为 {@code {role, content}}，
 * {@code content} 可为纯文本字符串或 text / image_url / video_url 内容块数组。
 * </p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MoonshotEstimateTokenRequest {

    /** 模型 ID，必填 */
    private String model;

    /** 对话消息列表，必填；role 支持 system / user / assistant / tool */
    private List<Map<String, Object>> messages;

    /**
     * Token 估算响应：取 {@code data.total_tokens}
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EstimateTokenResponse {

        private TokenCount data;

        /**
         * @param totalTokens 估算的总 Token 数量
         */
        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class TokenCount {

            @JsonProperty("total_tokens")
            private Integer totalTokens;
        }
    }
}
