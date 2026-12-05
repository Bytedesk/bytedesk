/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.tool;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek 网页搜索响应
 * https://api-docs.deepseek.com/zh-cn/api/search/
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekSearchResponse {

    /** 搜索结果；没有匹配结果时为空数组 */
    private List<SearchResult> results = new ArrayList<>();

    /**
     * 单条搜索结果。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchResult {

        /** 排序分数 0~3，≥1.5 为优质结果 */
        @JsonProperty("rerank_score")
        private Double rerankScore;

        private String title;

        private String url;

        /** 短摘要，通常 100~200 字符，适合前端展示 */
        private String snippet;

        /** 长摘要，通常 600~800 字符，适合给模型阅读 */
        private String summary;

        /** 网页正文；need_content=false 或缺失时为空字符串 */
        private String content;

        /** 站点名称，缺失时为 null */
        @JsonProperty("site_name")
        private String siteName;

        /** 站点图标 URL，缺失时为 null */
        @JsonProperty("site_icon")
        private String siteIcon;

        /** 发布时间（UTC RFC 3339），未知时为 null */
        private String date;

        /** 网页权威性 0~4（-1 表示未知），≥3 为极权威结果 */
        private Integer authority;
    }
}
