package com.bytedesk.ai.provider.zhipuai.reader;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ZhipuaiWebReaderResponse(
        String id, Long created, @JsonProperty("request_id") String requestId, String model,
        @JsonProperty("reader_result") ReaderResult readerResult) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReaderResult(String content, String description, String title, String url,
            Map<String, Object> external, Map<String, Object> metadata) {
    }
}
