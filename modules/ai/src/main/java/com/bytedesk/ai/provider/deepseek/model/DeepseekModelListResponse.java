/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.model;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.Data;

/**
 * DeepSeek 模型列表响应
 * https://api-docs.deepseek.com/zh-cn/api/list-models/
 *
 * <pre>
 * {"object": "list", "data": [ {...DeepseekModel...} ]}
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekModelListResponse {

    /** 对象类型，固定为 list */
    private String object;

    /** 模型对象列表 */
    private List<DeepseekModel> data = new ArrayList<>();
}
