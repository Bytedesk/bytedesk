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

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Kimi 创建批处理任务请求
 * https://platform.kimi.com/docs/api/batch-create
 *
 * <pre>
 * POST https://api.moonshot.cn/v1/batches
 * </pre>
 *
 * <p>
 * 需先通过文件接口上传一个 {@code purpose="batch"} 的 .jsonl 文件，再使用返回的 file_id 创建任务。
 * 同一批次内所有请求必须使用相同模型；{@code custom_id} 在文件内必须唯一。
 * </p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MoonshotBatchCreateRequest {

    /** 当前唯一支持的请求端点 */
    public static final String ENDPOINT_CHAT_COMPLETIONS = "/v1/chat/completions";

    /** 输入文件的 ID，必须是通过 purpose="batch" 上传的 .jsonl 文件；必填 */
    @JsonProperty("input_file_id")
    private String inputFileId;

    /** 请求端点，目前仅支持 /v1/chat/completions；必填 */
    private String endpoint;

    /** 任务处理的时间窗口，支持语义化格式如 12h、1d、3d，最小 12h，最大 7d；必填 */
    @JsonProperty("completion_window")
    private String completionWindow;

    /** 自定义元数据，最多 16 个键值对，key 最长 64 字符，value 最长 512 字符 */
    private Map<String, String> metadata;
}
