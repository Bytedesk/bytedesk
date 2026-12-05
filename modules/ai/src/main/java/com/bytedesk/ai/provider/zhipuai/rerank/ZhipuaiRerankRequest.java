/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.rerank;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 文本重排序 请求参数
 * https://docs.bigmodel.cn/api-reference/模型-api/文本重排序
 *
 * <pre>
 * POST https://open.bigmodel.cn/api/paas/v4/rerank
 * </pre>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ZhipuaiRerankRequest {

    /** 要调用的模型编码，官方默认为 {@code rerank} */
    public static final String DEFAULT_MODEL = "rerank";

    /** 查询文本最大长度（字符） */
    public static final int MAX_QUERY_LENGTH = 4096;

    /** 候选文本最多容纳条数 */
    public static final int MAX_DOCUMENTS = 128;

    /** 单条候选文本最大长度（字符） */
    public static final int MAX_DOCUMENT_LENGTH = 4096;

    /** 请求唯一标识符长度范围（字符） */
    public static final int REQUEST_ID_MIN_LENGTH = 6;
    public static final int REQUEST_ID_MAX_LENGTH = 64;

    /** 要调用的模型编码，默认为 {@code rerank} */
    private String model = DEFAULT_MODEL;

    /** 查询文本，用于与候选文本进行匹配，最大长度为 4096 字符（必填） */
    private String query;

    /** 返回得分最高的前 n 条结果，默认 0 返回所有 */
    @JsonProperty("top_n")
    private Integer topN;

    /** 需要打分的候选文本数组，最多 128 条，单条最大 4096 字符（必填） */
    private List<String> documents;

    /** 是否返回原始文本，默认 false */
    @JsonProperty("return_documents")
    private Boolean returnDocuments;

    /** 是否返回原始分数，默认 false */
    @JsonProperty("return_raw_scores")
    private Boolean returnRawScores;

    /** 请求唯一标识符，长度 6~64 个字符，建议使用 UUID；未提供时平台自动生成 */
    @JsonProperty("request_id")
    private String requestId;

    /** 终端用户的唯一 ID */
    @JsonProperty("user_id")
    private String userId;
}
