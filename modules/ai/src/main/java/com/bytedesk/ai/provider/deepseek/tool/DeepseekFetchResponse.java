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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;

/**
 * DeepSeek 网页抓取响应
 * https://api-docs.deepseek.com/zh-cn/api/fetch/
 *
 * <pre>
 * {"title": "首次调用 API | DeepSeek API Docs", "content": "# 首次调用 API\n\n..."}
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekFetchResponse {

    /** 页面标题；缺失时为空字符串 */
    private String title;

    /** 抓取后的 Markdown 正文 */
    private String content;
}
