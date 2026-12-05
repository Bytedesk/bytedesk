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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 文本重排序 响应
 * https://docs.bigmodel.cn/api-reference/模型-api/文本重排序
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiRerankResponse {

    /** 智谱开放平台生成的任务序号 */
    private String id;

    /** 用户在客户端请求时提交的任务编号或者平台生成的任务编号 */
    @JsonProperty("request_id")
    private String requestId;

    /** 时间戳（秒） */
    private Long created;

    /** 重排序结果，按 relevance_score 降序 */
    private List<Result> results;

    /** token 用量 */
    private Usage usage;

    /**
     * 单条重排序结果
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Result {

        /** 原文本（仅 return_documents=true 时返回） */
        private String document;

        /** 候选文本在请求 documents 中的下标 */
        private Integer index;

        /** 相关性得分 */
        @JsonProperty("relevance_score")
        private Double relevanceScore;

        /** 原始分数（仅 return_raw_scores=true 时返回） */
        @JsonProperty("raw_score")
        private Double rawScore;
    }

    /**
     * token 用量
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Usage {

        /** 输入 token 数 */
        @JsonProperty("prompt_tokens")
        private Integer promptTokens;

        /** 总 token 数 */
        @JsonProperty("total_tokens")
        private Integer totalTokens;
    }
}
