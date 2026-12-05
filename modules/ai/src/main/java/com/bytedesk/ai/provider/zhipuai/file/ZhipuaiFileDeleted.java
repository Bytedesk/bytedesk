package com.bytedesk.ai.provider.zhipuai.file;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiFileDeleted(String id, String object, Boolean deleted) {
}
