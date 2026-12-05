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

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 火山引擎方舟决策评估（System One API，beta）请求
 *
 * <p>通过 {@code state}（被评估内容）与 {@code questions}（问题集合）描述一次决策评估，
 * 所有问题基于同一 {@code state} 独立评估。三类问题：</p>
 * <ul>
 * <li>{@code noul}：是非判断，返回 {@code [0,1]} 概率；</li>
 * <li>{@code choice}：分类选择，{@code criteria} 为「选项名 → 说明」映射（[1,255] 个）；</li>
 * <li>{@code score}：评分判断，{@code criteria} 为从低到高的档位说明数组（[1,10] 档）。</li>
 * </ul>
 *
 * <p>{@code state} / {@code criteria} / {@code instructions} 允许 string / object / array，
 * 故以 {@link Object} 透传，服务端做结构校验。</p>
 *
 * <p>文档：https://console.volcengine.com/ark/region:cn-beijing/docs/system-one-api 、
 * https://console.volcengine.com/ark/region:cn-beijing/docs/decision-model</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark System One decision request")
public class ArkDecisionRequest {

    /** 问题类型 */
    public static final String TYPE_NOUL = "noul";
    public static final String TYPE_CHOICE = "choice";
    public static final String TYPE_SCORE = "score";

    /** 当前支持模型 */
    public static final String DEFAULT_MODEL = "doubao-seed-2-1-lite-260915";

    /** 模型 ID 或推理接入点 ID */
    private String model;

    /**
     * 被评估内容：string / string[] / object / 多模态 object[]（text / image / video / audio 元素）。
     * 数组不可混用字符串与对象。
     */
    private Object state;

    /** 问题集合：自定义问题 ID → 问题配置 */
    private Map<String, Question> questions;

    /**
     * 单个评估问题。
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Question {

        /** noul / choice / score */
        private String type;

        /** 判断指令（可选） */
        private Object instructions;

        /**
         * 判定标准：
         * <ul>
         * <li>noul：{@code {"true": "...", "false": "..."}}（可选，不可为 null）；</li>
         * <li>choice：{@code {"选项名": "说明", ...}}（必填，[1,255]）；</li>
         * <li>score：{@code ["档位0说明", "档位1说明", ...]}（必填，[1,10]）。</li>
         * </ul>
         */
        private Object criteria;

        /** 构造是非判断问题 */
        public static Question noul(String trueDesc, String falseDesc) {
            return Question.builder().type(TYPE_NOUL).criteria(Map.of("true", trueDesc, "false", falseDesc)).build();
        }

        /** 构造是非判断问题（带指令） */
        public static Question noul(String instructions, String trueDesc, String falseDesc) {
            return Question.builder().type(TYPE_NOUL).instructions(instructions)
                    .criteria(Map.of("true", trueDesc, "false", falseDesc)).build();
        }

        /** 构造分类选择问题：选项名 → 说明 */
        public static Question choice(Map<String, Object> options) {
            return Question.builder().type(TYPE_CHOICE).criteria(options).build();
        }

        /** 构造分类选择问题（带指令） */
        public static Question choice(String instructions, Map<String, Object> options) {
            return Question.builder().type(TYPE_CHOICE).instructions(instructions).criteria(options).build();
        }

        /** 构造评分判断问题：档位说明从低到高 */
        public static Question score(List<String> levels) {
            return Question.builder().type(TYPE_SCORE).criteria(levels).build();
        }

        /** 构造评分判断问题（带指令） */
        public static Question score(String instructions, List<String> levels) {
            return Question.builder().type(TYPE_SCORE).instructions(instructions).criteria(levels).build();
        }
    }

    /**
     * 多模态 state 元素（当 state 为 object[] 时）。
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class StatePart {

        /** text / image / video / audio */
        private String type;

        /** text：文本内容 */
        private String text;

        /** image：公网 URL 或 data URL */
        @JsonProperty("image_url")
        private String imageUrl;

        /** video：公网 URL 或 data URL */
        @JsonProperty("video_url")
        private String videoUrl;

        /** audio：公网 URL 或 data URL */
        @JsonProperty("audio_url")
        private String audioUrl;

        /** image / video / audio：Files API 文件 ID（与对应 *_url 二选一） */
        @JsonProperty("file_id")
        private String fileId;

        /** image：精度 low / high / xhigh */
        private String detail;

        /** video：抽帧频率（帧/秒），[0.2, 5] */
        private Double fps;

        public static StatePart ofText(String text) {
            return StatePart.builder().type("text").text(text).build();
        }

        public static StatePart ofImageUrl(String url) {
            return StatePart.builder().type("image").imageUrl(url).build();
        }

        public static StatePart ofImageFile(String fileId) {
            return StatePart.builder().type("image").fileId(fileId).build();
        }

        public static StatePart ofVideoUrl(String url) {
            return StatePart.builder().type("video").videoUrl(url).build();
        }

        public static StatePart ofVideoFile(String fileId) {
            return StatePart.builder().type("video").fileId(fileId).build();
        }

        public static StatePart ofAudioUrl(String url) {
            return StatePart.builder().type("audio").audioUrl(url).build();
        }

        public static StatePart ofAudioFile(String fileId) {
            return StatePart.builder().type("audio").fileId(fileId).build();
        }
    }
}
