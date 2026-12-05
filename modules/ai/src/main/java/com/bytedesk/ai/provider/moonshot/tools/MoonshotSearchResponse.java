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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi 联网搜索响应
 * https://platform.kimi.com/docs/api/tools-search
 * https://platform.kimi.com/docs/api/tools-search-pro
 *
 * <p>
 * Basic 与 Pro 共用同一结构；Pro 额外返回 {@code chunks} 结构化正文片段。
 * 字符串字段在无数据时返回空字符串。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotSearchResponse {

    /** 搜索结果列表；无结果时为空数组 */
    @JsonProperty("search_results")
    private List<SearchResult> searchResults;

    public boolean hasResults() {
        return searchResults != null && !searchResults.isEmpty();
    }

    /**
     * 单条搜索结果
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchResult {

        /** 来源权威性等级 */
        private String authority;

        /** 搜索结果日期 */
        private String date;

        /** 站点图标 URL */
        private String icon;

        /** 内容 MIME 类型 */
        private String mime;

        /** 站点名称 */
        @JsonProperty("site_name")
        private String siteName;

        /** 搜索结果摘要 */
        private String snippet;

        /** 网页正文内容；include_content=true 时返回，否则为空字符串（仅 Basic） */
        private String text;

        /** 搜索结果标题 */
        private String title;

        /** 搜索结果链接 */
        private String url;

        /** 结构化正文片段，按页面聚合；无正文时为空数组（仅 Pro） */
        private List<Chunk> chunks;
    }

    /**
     * 结构化正文片段
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Chunk {

        /** 正文片段内容 */
        private String text;

        /** 正文片段与查询词的相关性得分 */
        private Double score;
    }
}
