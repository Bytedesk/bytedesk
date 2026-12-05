/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 09:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.file;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek Files API 列表响应（游标分页）。
 *
 * <p>
 * https://api-docs.deepseek.com/zh-cn/api/list-files/
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekFileListResponse {

    /** 对象类型，固定为 list */
    private String object;

    /** 文件对象列表 */
    private List<DeepseekFileObject> data = new ArrayList<>();

    /** 列表中第一个文件的 ID，可用作分页游标 */
    @JsonProperty("first_id")
    private String firstId;

    /** 列表中最后一个文件的 ID，可用作分页游标 */
    @JsonProperty("last_id")
    private String lastId;

    /** 是否还有更多文件 */
    @JsonProperty("has_more")
    private Boolean hasMore;
}
