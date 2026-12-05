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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi 联网搜索请求
 * https://platform.kimi.com/docs/api/tools-search
 * https://platform.kimi.com/docs/api/tools-search-pro
 *
 * <pre>
 * POST https://api.moonshot.cn/v1/tools/search       联网搜索 Basic
 * POST https://api.moonshot.cn/v1/tools/search_pro   联网搜索 Pro（支持站点与时间范围约束）
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MoonshotSearchRequest {

    /** 结果条数下限 */
    public static final int MIN_LIMIT = 1;

    /** 结果条数上限 */
    public static final int MAX_LIMIT = 20;

    /** 默认结果条数 */
    public static final int DEFAULT_LIMIT = 5;

    /** 超时下限（秒） */
    public static final int MIN_TIMEOUT_SECONDS = 1;

    /** 超时上限（秒） */
    public static final int MAX_TIMEOUT_SECONDS = 60;

    /** 站点约束最多条数 */
    public static final int MAX_SITES = 5;

    /** 搜索查询文本，必填，不能为空 */
    @JsonProperty("text_query")
    private String textQuery;

    /** 搜索超时时间（秒），取值 1-60；不传则不设置单独超时 */
    @JsonProperty("timeout_seconds")
    private Integer timeoutSeconds;

    /** 最多返回结果数，默认 5，取值 1-20 */
    private Integer limit;

    /** 是否在结果项 text 中返回网页正文，默认 false（仅 Basic 支持） */
    @JsonProperty("include_content")
    private Boolean includeContent;

    /** 站点约束，多个站点按 OR 处理，最多 5 个（仅 Pro 支持） */
    private List<String> sites;

    /** 历史时间窗约束（仅 Pro 支持） */
    @JsonProperty("time_window")
    private TimeWindow timeWindow;

    /**
     * 时间窗，start 与 end 均按周期第一天归一化后比较，start 不得晚于 end
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TimeWindow {

        /** 起始时间下限，格式 YYYY / YYYY-MM / YYYY-MM-DD */
        private String start;

        /** 结束时间上限，格式 YYYY / YYYY-MM / YYYY-MM-DD */
        private String end;

        public TimeWindow() {
        }

        public TimeWindow(String start, String end) {
            this.start = start;
            this.end = end;
        }
    }
}
