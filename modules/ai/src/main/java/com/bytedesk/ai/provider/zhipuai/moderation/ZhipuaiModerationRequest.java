package com.bytedesk.ai.provider.zhipuai.moderation;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiModerationRequest(String model, Object input) {
}
