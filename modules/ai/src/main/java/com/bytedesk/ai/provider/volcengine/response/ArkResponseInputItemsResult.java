/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 12:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.response;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 火山引擎方舟「查询 Response 输入项列表」结果
 *
 * <p>对应 {@code GET /api/v3/responses/{responseId}/input_items}，分页返回创建 Response 时传入的 input 内容，
 * 以及通过 previous_response_id 关联的历史输入项。{@code data[]} 与创建时的 input 元素结构完全一致，
 * 故以原始 JSON（snake_case）透传，调用方按 {@code type} 自行解析。</p>
 *
 * <p>文档：https://console.volcengine.com/ark/region:cn-beijing/docs/get-response-context-api</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark Responses API input items page")
public class ArkResponseInputItemsResult {

    /** 所属 Response id */
    @JsonProperty("response_id")
    private String responseId;

    /** 对象类型，固定 {@code list} */
    private String object;

    /** 输入项列表（原始 JSON：message / function_call_output / mcp_approval_response / reasoning 等） */
    private List<Object> data;

    /** 当前页首项 id（作为下一页 before 游标） */
    @JsonProperty("first_id")
    private String firstId;

    /** 当前页末项 id（作为下一页 after 游标） */
    @JsonProperty("last_id")
    private String lastId;

    /** 是否还有更多页 */
    @JsonProperty("has_more")
    private Boolean hasMore;
}
