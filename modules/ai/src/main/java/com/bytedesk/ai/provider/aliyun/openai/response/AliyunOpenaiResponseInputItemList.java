/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.response;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 阿里云百炼 获取输入项列表 响应。
 *
 * <pre>
 * GET https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/responses/{response_id}/input_items
 * </pre>
 *
 * <p>多轮对话（previous_response_id 串联）中会一并返回历史轮次的用户输入与模型回复。</p>
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/list-input-items
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AliyunOpenaiResponseInputItemList {

    /**
     * 当前页的输入项，元素为 message / function_call / function_call_output / reasoning 等。
     * <p>
     * 输入项形态差异较大（content 可为字符串、单对象或数组），保留原始 Map 以无损透传。
     */
    private List<Map<String, Object>> data;

    /** 列表中第一个元素的 id；空页为 null */
    @JsonProperty("first_id")
    private String firstId;

    /** 列表中最后一个元素的 id；作为下一页 after */
    @JsonProperty("last_id")
    private String lastId;

    /** 是否还有未返回的数据 */
    @JsonProperty("has_more")
    private Boolean hasMore;

    /** 对应的 Response ID */
    private String id;

    /** 生成该 Response 时使用的模型 */
    private String model;

    /** Response 创建时间的 Unix 时间戳（毫秒，注意与创建/检索接口的秒不同） */
    @JsonProperty("created_at")
    private Long createdAt;

    /** 多轮对话时返回，值为上一轮的 Response ID */
    @JsonProperty("previous_response_id")
    private String previousResponseId;

    public boolean hasMoreItems() {
        return Boolean.TRUE.equals(hasMore);
    }
}
