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
package com.bytedesk.ai.provider.moonshot.batch;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi 列出批处理任务响应
 * https://platform.kimi.com/docs/api/batch-list
 *
 * <pre>
 * GET https://api.moonshot.cn/v1/batches
 * </pre>
 *
 * <p>
 * {@code has_more} 为 true 时，将本页最后一个 {@code batch.id} 作为 {@code after} 参数获取下一页。
 * 注意：与 OpenAI 不同，Kimi 列表不返回 first_id / last_id。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotBatchListResponse {

    /** 对象类型，固定为 list */
    private String object;

    /** 批处理任务列表 */
    private List<MoonshotBatch> data;

    /** 是否还有更多数据 */
    @JsonProperty("has_more")
    private Boolean hasMore;

    public boolean hasMore() {
        return Boolean.TRUE.equals(hasMore);
    }
}
