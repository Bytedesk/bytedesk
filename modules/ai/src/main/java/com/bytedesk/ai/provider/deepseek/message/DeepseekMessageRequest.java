/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:45:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.message;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.Getter;

/**
 * DeepSeek Messages API 请求（Anthropic 格式，透传）。
 *
 * <p>
 * https://api-docs.deepseek.com/zh-cn/api/create-message/
 * </p>
 * <p>
 * 以 Anthropic Messages API 格式创建模型响应：必填 {@code model} + {@code messages}，
 * 可选 {@code system} / {@code max_tokens} / {@code thinking} / {@code tools} / {@code tool_choice} /
 * {@code stop_sequences} / {@code temperature} / {@code top_p} / {@code metadata} / {@code safety_check} / {@code title}。
 * 字段持续迭代，因此不做强类型映射，仅校验 {@code model} 与 {@code messages} 必填、读写 {@code stream}。
 * 兼容字段 {@code container} / {@code mcp_servers} / {@code service_tier} / {@code top_k} 由上游忽略。
 * </p>
 */
@Getter
public class DeepseekMessageRequest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ObjectNode body;

    public DeepseekMessageRequest(ObjectNode body) {
        this.body = body;
    }

    /** 便捷构造：仅 model + 单条 user 文本消息 */
    public static DeepseekMessageRequest ofUserText(String model, String text) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("model", model);
        ArrayNode messages = node.putArray("messages");
        ObjectNode user = messages.addObject();
        user.put("role", "user");
        user.put("content", text);
        return new DeepseekMessageRequest(node);
    }

    public String getModel() {
        JsonNode model = body.get("model");
        return model == null || model.isNull() ? null : model.asText();
    }

    /** 是否流式；未设置视为 false */
    public boolean isStream() {
        JsonNode stream = body.get("stream");
        return stream != null && stream.asBoolean(false);
    }

    /** 强制设置 {@code stream}（流式转发时由 Service 调用） */
    public void setStream(boolean stream) {
        body.put("stream", stream);
    }
}
