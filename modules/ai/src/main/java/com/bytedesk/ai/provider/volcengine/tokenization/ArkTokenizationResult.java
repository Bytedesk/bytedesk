/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.tokenization;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 火山引擎方舟分词 API 结果
 *
 * <p>对应 {@code POST /api/v3/tokenization}，仅支持文本输入。{@code data[i]} 与输入 {@code text[i]} 一一对应，
 * 给出每个 token 的 id 及在原文中的字符偏移区间。</p>
 *
 * <p>文档：https://console.volcengine.com/ark/region:cn-beijing/docs/tokenization-api</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark tokenization result")
public class ArkTokenizationResult {

    /** 请求 id */
    private String id;

    /** 对象类型，固定 {@code tokenization} */
    private String object;

    /** 创建时间（Unix 秒） */
    private Long created;

    /** 实际使用的模型 */
    private String model;

    /** 每条输入文本的分词结果 */
    private List<Item> data;

    /** 单条文本的分词结果 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Item {

        /** 对应输入 {@code text} 的下标 */
        private Integer index;

        /** 对象类型，固定 {@code tokenization} */
        private String object;

        /** token 总数 */
        @JsonProperty("total_tokens")
        private Long totalTokens;

        /** token id 列表 */
        @JsonProperty("token_ids")
        private List<Long> tokenIds;

        /** 偏移映射：每个 token 对应 {@code [start, end)} 字符区间 */
        @JsonProperty("offset_mapping")
        private List<List<Long>> offsetMapping;
    }
}
