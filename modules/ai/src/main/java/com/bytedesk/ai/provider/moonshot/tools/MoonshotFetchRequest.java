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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Kimi 网页抓取请求
 * https://platform.kimi.com/docs/api/tools-fetch
 *
 * <pre>
 * POST https://api.moonshot.cn/v1/tools/fetch
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MoonshotFetchRequest {

    /** 要抓取的网页 URL，仅支持 http 和 https 协议 */
    private String url;

    /**
     * 网页抓取响应：页面标题与 Markdown 格式正文
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FetchResponse {

        /** 抓取 URL */
        private String url;

        /** 抓取结果的 Markdown 内容；文本与图片按序拼接，图片以 ![imageN](url) 占位 */
        private String markdown;

        /** 页面标题 */
        private String title;
    }
}
