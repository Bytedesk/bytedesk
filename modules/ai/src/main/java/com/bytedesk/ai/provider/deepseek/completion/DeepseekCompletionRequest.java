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

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek FIM（Fill In the Middle）补全请求
 * https://api-docs.deepseek.com/zh-cn/api/create-completion/
 *
 * <pre>
 * {"model": "deepseek-flash", "prompt": "def add(a, b):\n    ", "suffix": "\n    return a + b"}
 * </pre>
 * <p>
 * 服务地址为 {@code https://api.deepseek.com/beta}，路径 {@code /completions}；
 * {@code echo} 不能与 {@code suffix} 或 {@code logprobs} 同时使用。
 * </p>
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DeepseekCompletionRequest {

    /** 官方：logprobs 最大 20 */
    public static final int MAX_LOGPROBS = 20;

    /** 模型 ID：deepseek-flash / deepseek-v4-pro */
    private String model;

    /** 用于生成补全内容的提示，必填 */
    private String prompt;

    /** 在输出中把 prompt 也一并返回；不能与 suffix 或 logprobs 同用 */
    private Boolean echo;

    /** 输出最可能 token 的对数概率个数，0~20 */
    private Integer logprobs;

    /** 最大生成 token 数 */
    @JsonProperty("max_tokens")
    private Integer maxTokens;

    /** 停止序列：string 或最多 16 个 string 的列表 */
    private Object stop;

    /** 是否流式（SSE，以 data: [DONE] 结尾） */
    private Boolean stream;

    /** 流式选项，如 {"include_usage": true}；须与 stream=true 同用 */
    @JsonProperty("stream_options")
    private java.util.Map<String, Object> streamOptions;

    /** 补全之后续接的文本（FIM） */
    private String suffix;

    private Double temperature;

    @JsonProperty("top_p")
    private Double topP;

    /** 官方标注已不再支持，传入无效果；保留字段以兼容 */
    @JsonProperty("frequency_penalty")
    private Double frequencyPenalty;

    /** 官方标注已不再支持，传入无效果；保留字段以兼容 */
    @JsonProperty("presence_penalty")
    private Double presencePenalty;

    /** 是否流式；未设置视为 false。仅作辅助方法，不参与序列化 */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isStreamEnabled() {
        return Boolean.TRUE.equals(stream);
    }

    /** 便捷：纯 prompt 补全 */
    public static DeepseekCompletionRequest of(String model, String prompt) {
        DeepseekCompletionRequest request = new DeepseekCompletionRequest();
        request.setModel(model);
        request.setPrompt(prompt);
        return request;
    }

    /** 便捷：FIM 补全（prompt + suffix） */
    public static DeepseekCompletionRequest fim(String model, String prompt, String suffix) {
        DeepseekCompletionRequest request = of(model, prompt);
        request.setSuffix(suffix);
        return request;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    @SuppressWarnings("unchecked")
    public List<String> stopList() {
        if (stop instanceof List<?> list) {
            return (List<String>) list;
        }
        return stop == null ? List.of() : List.of(stop.toString());
    }
}
