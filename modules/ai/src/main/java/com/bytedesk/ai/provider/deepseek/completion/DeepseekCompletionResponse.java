/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:55:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.completion;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek FIM 补全响应
 * https://api-docs.deepseek.com/zh-cn/api/create-completion/
 *
 * <pre>
 * {
 *   "id": "60f16544-...",
 *   "choices": [{"text": "return a + b", "index": 0, "logprobs": null, "finish_reason": "stop"}],
 *   "created": 1793084841,
 *   "model": "deepseek-flash",
 *   "system_fingerprint": "e72d3c7f...",
 *   "object": "text_completion",
 *   "usage": {"prompt_tokens": 12, "completion_tokens": 4, "total_tokens": 16,
 *             "prompt_cache_hit_tokens": 0, "prompt_cache_miss_tokens": 12}
 * }
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekCompletionResponse {

    private String id;

    private List<Choice> choices = new ArrayList<>();

    private Long created;

    private String model;

    @JsonProperty("system_fingerprint")
    private String systemFingerprint;

    /** 固定为 text_completion */
    private String object;

    private Usage usage;

    /** 取第一个 choice 的文本（最常见用法） */
    public String getText() {
        return choices.isEmpty() || choices.get(0).getText() == null ? "" : choices.get(0).getText();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Choice {

        private String text;

        private Integer index;

        /** 仅 logprobs 请求时返回 */
        private Logprobs logprobs;

        /** stop / length / content_filter / insufficient_system_resource / aborted */
        @JsonProperty("finish_reason")
        private String finishReason;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Logprobs {

        @JsonProperty("text_offset")
        private List<Integer> textOffset;

        @JsonProperty("token_logprobs")
        private List<Double> tokenLogprobs;

        private List<String> tokens;

        @JsonProperty("top_logprobs")
        private List<Map<String, Double>> topLogprobs;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Usage {

        @JsonProperty("prompt_tokens")
        private Long promptTokens;

        @JsonProperty("completion_tokens")
        private Long completionTokens;

        @JsonProperty("total_tokens")
        private Long totalTokens;

        @JsonProperty("prompt_cache_hit_tokens")
        private Long promptCacheHitTokens;

        @JsonProperty("prompt_cache_miss_tokens")
        private Long promptCacheMissTokens;
    }
}
