/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.response;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 查询输入项列表 响应
 * https://docs.bigmodel.cn/api-reference/response/查询输入项列表
 *
 * <pre>
 * GET https://open.bigmodel.cn/api/v1/responses/{response_id}/input_items
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiResponseInputItemList {

    /**
     * 当前页的输入项，元素为 message / reasoning / function_call / function_call_output 等。
     * <p>
     * 输入项形态差异较大（content 可为字符串、单对象或数组），保留原始 Map 以无损透传，
     * 调用方按 {@code type} 字段自行解析。
     */
    private List<Map<String, Object>> data;

    /** 当前页首条输入项的 id；空页为 null */
    @JsonProperty("first_id")
    private String firstId;

    /** 当前页末条输入项的 id，作为下一页 after；空页为 null */
    @JsonProperty("last_id")
    private String lastId;

    /** 是否还有下一页 */
    @JsonProperty("has_more")
    private Boolean hasMore;

    public boolean hasMoreItems() {
        return Boolean.TRUE.equals(hasMore);
    }
}
