/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 21:20:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *   selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 *   联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.openai.intent;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 意图理解响应：解析后的结构化结果 + 原始模型输出。
 *
 * <p>解析失败时不伪装成功：{@code parseError=true} 且保留 {@code raw}，
 * {@code intent} / {@code toolCalls} / {@code content} 保持为空。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun OpenAI-compatible Intent Detection Response")
public class AliyunOpenaiIntentResponse {

    @Schema(description = "Mode echoed from the request")
    private String mode;

    @Schema(description = "Chosen intent tag (null when the model returned no tag)")
    private String intent;

    @Schema(description = "Parsed tool calls (name + arguments); empty when none")
    private List<ToolCall> toolCalls = new ArrayList<>();

    @Schema(description = "Free text from the model (e.g. a clarifying question)")
    private String content;

    @Schema(description = "Whether the upstream response was parsed successfully")
    private boolean parseError;

    @Schema(description = "Raw model output (always returned so callers can audit parsing)")
    private String raw;

    @Schema(description = "Upstream request id")
    private String requestId;

    /** A single tool call extracted from {@code <tool_call>}. */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Intent tool call")
    public static class ToolCall {

        @Schema(description = "Tool name")
        private String name;

        @Schema(description = "Tool arguments")
        private java.util.Map<String, Object> arguments;

        public ToolCall() {
        }

        public ToolCall(String name, java.util.Map<String, Object> arguments) {
            this.name = name;
            this.arguments = arguments;
        }
    }
}
