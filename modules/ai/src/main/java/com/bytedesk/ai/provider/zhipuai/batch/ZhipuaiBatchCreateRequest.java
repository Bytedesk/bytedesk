package com.bytedesk.ai.provider.zhipuai.batch;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiBatchCreateRequest(@JsonProperty("input_file_id") String inputFileId,
        String endpoint, @JsonProperty("auto_delete_input_file") Boolean autoDeleteInputFile,
        Map<String, String> metadata) {
}
