/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.websearch;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 网络搜索 响应
 * https://docs.bigmodel.cn/api-reference/工具-api/网络搜索
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiWebSearchResponse {

    /** 搜索全网 */
    public static final String INTENT_SEARCH_ALL = "SEARCH_ALL";

    /** 无搜索意图 */
    public static final String INTENT_SEARCH_NONE = "SEARCH_NONE";

    /** 强制搜索模式：当 search_intent=false 时返回此值 */
    public static final String INTENT_SEARCH_ALWAYS = "SEARCH_ALWAYS";

    /** 任务 ID */
    private String id;

    /** 请求创建时间，秒级 Unix 时间戳 */
    private Long created;

    /** 请求标识符 */
    @JsonProperty("request_id")
    private String requestId;

    /** 搜索意图结果 */
    @JsonProperty("search_intent")
    private List<SearchIntent> searchIntent;

    /** 搜索结果 */
    @JsonProperty("search_result")
    private List<SearchResult> searchResult;

    /**
     * 搜索意图结果
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchIntent {

        /** 原始搜索 query */
        private String query;

        /** 识别的意图类型：SEARCH_ALL / SEARCH_NONE / SEARCH_ALWAYS */
        private String intent;

        /** 改写后的搜索关键词 */
        private String keywords;
    }

    /**
     * 单条搜索结果
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchResult {

        /** 标题 */
        private String title;

        /** 内容摘要 */
        private String content;

        /** 结果链接 */
        private String link;

        /** 网站名称 */
        private String media;

        /** 网站图标 */
        private String icon;

        /** 角标序号 */
        private String refer;

        /** 网站发布时间 */
        @JsonProperty("publish_date")
        private String publishDate;
    }
}
