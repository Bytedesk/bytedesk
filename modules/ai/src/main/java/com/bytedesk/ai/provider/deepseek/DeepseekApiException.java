/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:15:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek;

import lombok.Getter;

/**
 * DeepSeek 上游接口返回非 2xx 时抛出的异常。
 *
 * <p>
 * 封装 HTTP 状态码与 OpenAI 兼容错误体 {@code {error:{message,type,param,code}}} 的关键字段；
 * Controller 捕获后统一映射为 {@code JsonResult.error(message, status, null)}。
 * </p>
 */
@Getter
public class DeepseekApiException extends RuntimeException {

    private final int status;

    private final String type;

    private final String code;

    public DeepseekApiException(int status, String message) {
        this(status, message, null, null);
    }

    public DeepseekApiException(int status, String message, String type, String code) {
        super(message);
        this.status = status;
        this.type = type;
        this.code = code;
    }
}
