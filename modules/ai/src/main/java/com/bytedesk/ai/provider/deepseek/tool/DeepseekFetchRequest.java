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

import lombok.Data;

/**
 * DeepSeek 网页抓取请求
 * https://api-docs.deepseek.com/zh-cn/api/fetch/
 *
 * <pre>
 * {"url": "https://api-docs.deepseek.com/zh-cn/"}
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DeepseekFetchRequest {

    /** 官方：url 最长 8192 */
    public static final int MAX_URL_LENGTH = 8192;

    /** 要抓取的网页地址，必填；须为含 host 的 HTTP/HTTPS URL，且不能携带用户名或密码 */
    private String url;
}
