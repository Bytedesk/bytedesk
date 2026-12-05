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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek 网页搜索请求
 * https://api-docs.deepseek.com/zh-cn/api/search/
 *
 * <pre>
 * {"query": "DeepSeek API documentation", "count": 10, "need_content": false}
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DeepseekSearchRequest {

    /** 官方：query 最长 128 个 Unicode 字符 */
    public static final int MAX_QUERY_LENGTH = 128;

    /** 官方：count 范围 1~50 */
    public static final int MIN_COUNT = 1;

    public static final int MAX_COUNT = 50;

    /** 官方默认返回 10 条 */
    public static final int DEFAULT_COUNT = 10;

    /** 搜索词，必填，支持 site: / -site: / 引号等语法 */
    private String query;

    /** 返回条数 1~50，默认 10 */
    private Integer count;

    /** 触发搜索的用户原始问题，1~128 字符，可选 */
    @JsonProperty("ori_question")
    private String oriQuestion;

    /** 用于本地化搜索结果的 IP，默认空字符串 */
    private String localization;

    /** 是否在 content 中返回网页正文，默认 false */
    @JsonProperty("need_content")
    private Boolean needContent;
}
