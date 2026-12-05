/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 10:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.understanding;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 火山引擎方舟 多模态理解 响应（由 Responses API {@code Response} 提炼）
 *
 * <p>从 {@code output[].content[]} 中抽取 {@code output_text} 合并为 {@link #text}，
 * {@code reasoning_text} 合并为 {@link #reasoningContent}（思考模型可见）。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark multimodal understanding result")
public class ArkUnderstandingResponse {

    /** Response 唯一 id，可用于 {@code previous_response_id} 多轮追问 */
    private String id;

    /** 实际使用的模型 */
    private String model;

    /** 响应状态：completed / incomplete / failed 等 */
    private String status;

    /** 模型输出文本（output_text 合并） */
    private String text;

    /** 思考过程文本（reasoning_text 合并，仅思考模型返回） */
    @JsonProperty("reasoning_content")
    private String reasoningContent;

    /** token 用量 */
    private Usage usage;

    /**
     * token 用量（对应 Responses API {@code usage}）
     */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Usage {

        /** 输入 token 数 */
        @JsonProperty("input_tokens")
        private Long inputTokens;

        /** 输出 token 数 */
        @JsonProperty("output_tokens")
        private Long outputTokens;

        /** 总 token 数 */
        @JsonProperty("total_tokens")
        private Long totalTokens;
    }
}
