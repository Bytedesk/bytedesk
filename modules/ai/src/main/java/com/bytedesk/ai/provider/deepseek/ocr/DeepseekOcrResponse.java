/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:40:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.ocr;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek OCR 响应（按页）
 * https://api-docs.deepseek.com/zh-cn/api/ocr/
 *
 * <pre>
 * {
 *   "id": "ocr-9b2f4c1e-...",
 *   "object": "ocr.result",
 *   "created": 1762790000,
 *   "purpose": "text_recognition",
 *   "page_count": 1,
 *   "pages": [{"index": 0, "text": "DeepSeek API\n\n...", "finish_reason": "stop"}],
 *   "usage": {"input_tokens": 1536, "output_tokens": 412, "total_tokens": 1948}
 * }
 * </pre>
 * 逐页识别得到的文本中可能保留 {@code <｜ref｜>} / {@code <｜box｜>} 等特殊标记及坐标
 * （原点左上，按页面宽高归一化到 0~1000），用于定位文字或裁切图片；直接提取文字的文档不带这些标记。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekOcrResponse {

    /** 本次识别的 ID，形如 ocr-... */
    private String id;

    /** 对象类型，固定为 ocr.result */
    private String object;

    /** 创建时的 Unix 时间戳（秒） */
    private Long created;

    /** 请求中的 purpose */
    private String purpose;

    /** 页数，等于 pages 的长度 */
    @JsonProperty("page_count")
    private Integer pageCount;

    /** 每一页的识别结果，按页序排列 */
    private List<OcrPage> pages = new ArrayList<>();

    /** 所有页的 Token 用量，仅供参考，不用于计费 */
    private OcrUsage usage;

    /**
     * 单页识别结果。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OcrPage {

        /** 页码，从 0 开始 */
        private Integer index;

        /** 该页的模型原始输出，不做任何清理 */
        private String text;

        /** stop 表示该页完整识别；length 表示输出达到上限，该页文本不完整 */
        @JsonProperty("finish_reason")
        private String finishReason;

        public boolean isTruncated() {
            return "length".equals(finishReason);
        }
    }

    /**
     * Token 用量（所有页合计，仅供参考，不用于计费）。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OcrUsage {

        @JsonProperty("input_tokens")
        private Long inputTokens;

        @JsonProperty("output_tokens")
        private Long outputTokens;

        @JsonProperty("total_tokens")
        private Long totalTokens;
    }

    /** 拼接所有页文本（以换行分隔），便于直接使用 */
    public String getPlainText() {
        StringBuilder sb = new StringBuilder();
        for (OcrPage page : pages) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            if (page.getText() != null) {
                sb.append(page.getText());
            }
        }
        return sb.toString();
    }
}
