package com.bytedesk.ai.provider.zhipuai.batch;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiBatchListResponse(String object, List<ZhipuaiBatch> data,
        @JsonProperty("first_id") String firstId, @JsonProperty("last_id") String lastId,
        @JsonProperty("has_more") Boolean hasMore) {
}
