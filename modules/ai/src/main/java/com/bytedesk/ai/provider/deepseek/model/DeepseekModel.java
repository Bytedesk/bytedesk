/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek 模型对象
 * https://api-docs.deepseek.com/zh-cn/api/list-models/
 *
 * <pre>
 * {
 *   "id": "deepseek-flash",
 *   "object": "model",
 *   "owned_by": "deepseek",
 *   "name": "DeepSeek-V4.1-Flash",
 *   "context_window": 1048576,
 *   "max_output_tokens": 393216,
 *   "input_modalities": ["text", "image"],
 *   "output_modalities": ["text"],
 *   "effort": {"supported_levels": ["low", "high", "max"], "default_level": "high"},
 *   "api_capabilities": {"anthropic_messages": {"system_prompt_update": "in-history", "tool_update": "addition-only"}}
 * }
 * </pre>
 * 除 {@code id} / {@code object} / {@code owned_by} 外，元数据字段在模型不可用时可能缺省。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekModel {

    /** 模型标识符，用于在 API 中引用 */
    private String id;

    /** 对象类型，固定为 model */
    private String object;

    /** 拥有该模型的组织 */
    @JsonProperty("owned_by")
    private String ownedBy;

    /** 展示名称，供模型选择器使用 */
    private String name;

    /** 上下文窗口 token 总容量（输入 + 输出） */
    @JsonProperty("context_window")
    private Long contextWindow;

    /** 服务端允许单次响应输出的 token 上限，即 max_tokens 的最大值 */
    @JsonProperty("max_output_tokens")
    private Long maxOutputTokens;

    /** 模型接受的输入类型：text / image */
    @JsonProperty("input_modalities")
    private List<String> inputModalities = new ArrayList<>();

    /** 模型可生成的媒体类型，目前仅 text */
    @JsonProperty("output_modalities")
    private List<String> outputModalities = new ArrayList<>();

    /** 开启思考模式时可用的推理强度档位 */
    private Effort effort;

    /** 按 API 协议声明的模型行为，键为协议名（如 anthropic_messages） */
    @JsonProperty("api_capabilities")
    private Map<String, ApiCapability> apiCapabilities = new java.util.LinkedHashMap<>();

    /**
     * 推理强度档位。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Effort {

        /** 支持的档位，按建议展示顺序；即 reasoning_effort 可接受的取值（不含 none） */
        @JsonProperty("supported_levels")
        private List<String> supportedLevels = new ArrayList<>();

        /** 未指定时的默认档位，一定属于 supportedLevels；仅服务端定义了默认值时返回 */
        @JsonProperty("default_level")
        private String defaultLevel;
    }

    /**
     * 某一协议下的能力声明。字段因协议而异（anthropic_messages 下为
     * {@code system_prompt_update} / {@code tool_update}），因此以 Map 透传。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ApiCapability {
        private Map<String, Object> attributes = new java.util.LinkedHashMap<>();

        @com.fasterxml.jackson.annotation.JsonAnySetter
        public void setAttribute(String key, Object value) {
            attributes.put(key, value);
        }

        @com.fasterxml.jackson.annotation.JsonAnyGetter
        public Map<String, Object> getAttributes() {
            return attributes;
        }

        public Object get(String key) {
            return attributes.get(key);
        }
    }
}
