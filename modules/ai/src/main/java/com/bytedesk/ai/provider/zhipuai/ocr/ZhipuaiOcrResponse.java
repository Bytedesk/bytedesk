/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 16:51:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.ocr;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * 智谱 OCR 响应
 * https://docs.bigmodel.cn/api-reference/工具-api/ocr-服务
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ZhipuaiOcrResponse {

    /** 任务处理成功 */
    public static final String STATUS_SUCCEEDED = "succeeded";

    /** 任务处理失败 */
    public static final String STATUS_FAILED = "failed";

    /** OCR 识别任务 ID */
    @JsonProperty("task_id")
    private String taskId;

    /** 结果状态描述，如 "成功" */
    private String message;

    /** 任务处理状态：succeeded / failed */
    private String status;

    /** 识别到的文本块/行数 */
    @JsonProperty("words_result_num")
    private Integer wordsResultNum;

    /** 每个识别文本块/行的详细结果 */
    @JsonProperty("words_result")
    private List<WordsResult> wordsResult;

    public boolean isSucceeded() {
        return STATUS_SUCCEEDED.equals(status);
    }

    /**
     * 将所有识别行按顺序拼接为纯文本（以换行分隔），便于直接使用。
     */
    public String getPlainText() {
        if (wordsResult == null || wordsResult.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (WordsResult item : wordsResult) {
            if (item == null || item.getWords() == null) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append(item.getWords());
        }
        return sb.toString();
    }

    /**
     * 单个识别文本块/行
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class WordsResult {

        /** 每行的坐标 */
        private Location location;

        /** 每一行的识别结果 */
        private String words;

        /** 行置信度，仅 probability=true 时返回 */
        private Probability probability;
    }

    /**
     * 文本行坐标（矩形左上顶点 + 宽高）
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Location {

        /** 左上顶点水平坐标 */
        private Integer left;

        /** 左上顶点垂直坐标 */
        private Integer top;

        /** 宽度 */
        private Integer width;

        /** 高度 */
        private Integer height;
    }

    /**
     * 行置信度
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Probability {

        /** 行置信度平均值 */
        private Double average;

        /** 行置信度方差 */
        private Double variance;

        /** 行置信度最小值 */
        private Double min;
    }
}
