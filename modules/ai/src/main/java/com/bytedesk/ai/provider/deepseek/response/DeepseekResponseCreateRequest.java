/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 10:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.response;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.Getter;

/**
 * DeepSeek Responses API 请求（透传）。
 *
 * <p>
 * https://api-docs.deepseek.com/zh-cn/api/create-response/
 * </p>
 * <p>
 * 官方参数众多且持续迭代（{@code input} / {@code instructions} / {@code reasoning} / {@code tools} /
 * {@code tool_choice} / {@code text} / {@code top_logprobs} / {@code safety_check} / {@code title} ...），
 * 因此本类<b>不做强类型映射</b>：持有原始 {@link ObjectNode}，仅校验 {@code model} 必填、
 * 读写 {@code stream} 开关，其余字段原样透传。上游是<b>无状态</b>接口，{@code store} /
 * {@code previous_response_id} / {@code background} 等字段会被忽略。
 * </p>
 */
@Getter
public class DeepseekResponseCreateRequest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ObjectNode body;

    public DeepseekResponseCreateRequest(ObjectNode body) {
        this.body = body;
    }

    /** 便捷构造：仅 model + 文本 input */
    public static DeepseekResponseCreateRequest ofText(String model, String input) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("model", model);
        node.put("input", input);
        return new DeepseekResponseCreateRequest(node);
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
