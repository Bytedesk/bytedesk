/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.decision;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 火山引擎方舟决策评估（System One API）结果
 *
 * <p>{@code answers} 以问题 ID 为键，属性值类型与对应问题一致：
 * {@code noul} → {@link #noul}；{@code choice} → {@link #choice} + {@link #confidence} + {@link #probabilities}；
 * {@code score} → {@link #score} + {@link #confidence} + {@link #probabilities} + {@link #legend}。
 * 响应顺序不保证与请求一致，请按问题 ID 读取。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark System One decision result")
public class ArkDecisionResult {

    /** 实际使用的模型 */
    private String model;

    /** 答案集合：问题 ID → 答案 */
    private Map<String, Answer> answers;

    /** token 用量 */
    private Usage usage;

    /** 按 ID 读取答案 */
    public Answer answer(String questionId) {
        return answers != null ? answers.get(questionId) : null;
    }

    /** noul：直接读取「是」的概率 */
    public Double noulOf(String questionId) {
        Answer a = answer(questionId);
        return a != null ? a.getNoul() : null;
    }

    /** choice：直接读取命中选项 */
    public String choiceOf(String questionId) {
        Answer a = answer(questionId);
        return a != null ? a.getChoice() : null;
    }

    /** score：直接读取评分值 */
    public Double scoreOf(String questionId) {
        Answer a = answer(questionId);
        return a != null ? a.getScore() : null;
    }

    /** 单个答案（字段按问题类型出现） */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Answer {

        /** noul / choice / score */
        private String type;

        /** noul：结果符合 criteria.true 的概率 [0,1]；接近 0.5 表示不确定 */
        private Double noul;

        /** choice：概率最高的选项名 */
        private String choice;

        /** score：档位编号的概率加权值 */
        private Double score;

        /** choice / score：置信度 */
        private Double confidence;

        /** choice：选项 → 概率；score：档位编号 → 概率 */
        private Map<String, Double> probabilities;

        /** score：档位编号 → 档位说明 */
        private Map<String, Object> legend;
    }

    /** token 用量 */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Usage {

        @JsonProperty("input_tokens")
        private Long inputTokens;

        @JsonProperty("output_tokens")
        private Long outputTokens;
    }
}
