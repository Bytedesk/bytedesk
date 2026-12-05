package com.bytedesk.ai.provider.zhipuai.file;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiFileObject(String id, String object, Long bytes,
        @JsonProperty("created_at") Long createdAt, String filename, String purpose) {
}
