package com.bytedesk.ai.provider.zhipuai.knowledge;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiKnowledgeResponse(Integer code, String message, Long timestamp, Object data) {
}
