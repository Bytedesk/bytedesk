/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 13:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.zhipuai.embedding;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 智谱 文本嵌入 请求 / 响应（直连 HTTP，替代 z-ai-sdk {@code EmbeddingCreateParams} / {@code EmbeddingResult}）。
 *
 * <p>
 * https://docs.bigmodel.cn/api-reference/模型-api/文本嵌入
 * </p>
 * <pre>
 * POST {base-url}/embeddings   {"model":"embedding-3","input":["..."],"dimensions":1024}
 * → {"data":[{"index":0,"embedding":[...]}],"model":"embedding-3","object":"list","usage":{...}}
 * </pre>
 */
public final class ZhipuaiEmbeddingModels {

    private ZhipuaiEmbeddingModels() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ZhipuaiEmbeddingRequest(
            @JsonProperty("model") String model,
            @JsonProperty("input") List<String> input,
            @JsonProperty("dimensions") Integer dimensions) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ZhipuaiEmbeddingResponse(
            @JsonProperty("data") List<Item> data,
            @JsonProperty("model") String model,
            @JsonProperty("object") String object,
            @JsonProperty("usage") Usage usage) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Item(
                @JsonProperty("index") Integer index,
                @JsonProperty("embedding") List<Double> embedding) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Usage(
                @JsonProperty("prompt_tokens") Integer promptTokens,
                @JsonProperty("completion_tokens") Integer completionTokens,
                @JsonProperty("total_tokens") Integer totalTokens) {
        }
    }
}
