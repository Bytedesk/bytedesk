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

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 意图理解请求：{@code tongyi-intent-detect-v3} 通过 OpenAI 兼容 {@code /chat/completions}，
 * 三种模式由 System Message 决定（规划 §2.1 / §4.2）。
 *
 * https://docs.bailian.console.aliyun.com/zh/model-studio/intent-detect-capability
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Aliyun OpenAI-compatible Intent Detection Request")
public class AliyunOpenaiIntentRequest {

    @Schema(description = "Mode: intent | tool_call | intent_and_tool_call", example = "intent")
    private String mode;

    @Schema(description = "User utterance for the current turn")
    private String text;

    @Schema(description = "Intent tag → description (required for intent modes)")
    private Map<String, String> intents;

    @Schema(description = "Tools available to the model (required for tool modes); each tool: name / description / parameters")
    private List<Map<String, Object>> tools;

    @Schema(description = "Prior turns: role=user|assistant, content")
    private List<Message> history;

    @Schema(description = "Model name; defaults to tongyi-intent-detect-v3")
    private String model;

    @Schema(description = "Override the official system prompt (advanced; the caller is responsible for mode keywords)")
    private String systemPromptOverride;

    @Schema(description = "LlmProvider uid")
    private String providerUid;

    @Schema(description = "Maximum tokens for the model response")
    private Integer maxTokens;

    /** Prior conversation turn. */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Intent conversation history message")
    public static class Message {

        @Schema(description = "user | assistant", allowableValues = {"user", "assistant"})
        private String role;

        @Schema(description = "Message content")
        private String content;

        public Message() {
        }

        public Message(String role, String content) {
            this.role = role;
            this.content = content;
        }
    }
}
