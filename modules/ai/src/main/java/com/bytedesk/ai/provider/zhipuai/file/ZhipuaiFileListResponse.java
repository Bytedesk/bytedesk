package com.bytedesk.ai.provider.zhipuai.file;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiFileListResponse(String object, List<ZhipuaiFileObject> data,
        @JsonProperty("has_more") Boolean hasMore) {
}
