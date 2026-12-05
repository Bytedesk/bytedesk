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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 网络搜索 请求参数
 * https://docs.bigmodel.cn/api-reference/工具-api/网络搜索
 *
 * <pre>
 * POST https://open.bigmodel.cn/api/paas/v4/web_search
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ZhipuaiWebSearchRequest {

    /** 智谱基础版搜索引擎 */
    public static final String ENGINE_STD = "search_std";

    /** 智谱高阶版搜索引擎 */
    public static final String ENGINE_PRO = "search_pro";

    /** 搜狗搜索 */
    public static final String ENGINE_PRO_SOGOU = "search_pro_sogou";

    /** 夸克搜索 */
    public static final String ENGINE_PRO_QUARK = "search_pro_quark";

    /** 搜索引擎编码白名单 */
    public static final java.util.Set<String> ENGINES = java.util.Set.of(
            ENGINE_STD, ENGINE_PRO, ENGINE_PRO_SOGOU, ENGINE_PRO_QUARK);

    /** 不限时间范围（默认） */
    public static final String RECENCY_NO_LIMIT = "noLimit";

    /** 一天内 */
    public static final String RECENCY_ONE_DAY = "oneDay";

    /** 一周内 */
    public static final String RECENCY_ONE_WEEK = "oneWeek";

    /** 一个月内 */
    public static final String RECENCY_ONE_MONTH = "oneMonth";

    /** 一年内 */
    public static final String RECENCY_ONE_YEAR = "oneYear";

    /** 时间范围枚举 */
    public static final java.util.Set<String> RECENCIES = java.util.Set.of(
            RECENCY_NO_LIMIT, RECENCY_ONE_DAY, RECENCY_ONE_WEEK, RECENCY_ONE_MONTH, RECENCY_ONE_YEAR);

    /** 返回摘要信息（默认） */
    public static final String CONTENT_SIZE_MEDIUM = "medium";

    /** 最大化上下文，内容详细 */
    public static final String CONTENT_SIZE_HIGH = "high";

    /** 内容长度枚举 */
    public static final java.util.Set<String> CONTENT_SIZES = java.util.Set.of(CONTENT_SIZE_MEDIUM, CONTENT_SIZE_HIGH);

    /** search_query 建议最大长度（字符） */
    public static final int MAX_QUERY_LENGTH = 70;

    /** count 范围 */
    public static final int MIN_COUNT = 1;
    public static final int MAX_COUNT = 50;
    public static final int DEFAULT_COUNT = 10;

    /** request_id 长度范围（字符） */
    public static final int REQUEST_ID_MIN_LENGTH = 6;
    public static final int REQUEST_ID_MAX_LENGTH = 64;

    /** user_id 长度范围（字符） */
    public static final int USER_ID_MIN_LENGTH = 6;
    public static final int USER_ID_MAX_LENGTH = 128;

    /** 需要进行搜索的内容，建议不超过 70 个字符（必填） */
    @JsonProperty("search_query")
    private String searchQuery;

    /** 要调用的搜索引擎编码（必填）：search_std / search_pro / search_pro_sogou / search_pro_quark */
    @JsonProperty("search_engine")
    private String searchEngine = ENGINE_STD;

    /** 是否进行搜索意图识别（必填）：true 识别后有意图才搜索；false 跳过识别直接搜索 */
    @JsonProperty("search_intent")
    private Boolean searchIntent = Boolean.FALSE;

    /** 返回结果的条数，范围 1-50，默认 10 */
    private Integer count;

    /** 仅返回指定白名单域名的内容，如 www.example.com */
    @JsonProperty("search_domain_filter")
    private String searchDomainFilter;

    /** 搜索指定时间范围内的网页，默认 noLimit */
    @JsonProperty("search_recency_filter")
    private String searchRecencyFilter;

    /** 控制返回网页内容的长短：medium 摘要 / high 详细，默认 medium */
    @JsonProperty("content_size")
    private String contentSize;

    /** 请求唯一标识符，长度 6~64 个字符，建议使用 UUID；未提供时平台自动生成 */
    @JsonProperty("request_id")
    private String requestId;

    /** 终端用户的唯一 ID，长度 6~128 个字符 */
    @JsonProperty("user_id")
    private String userId;
}
