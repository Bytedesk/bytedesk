/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.tools;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi 列出模型响应
 * https://platform.kimi.com/docs/api/list-models
 *
 * <pre>
 * GET https://api.moonshot.cn/v1/models
 * </pre>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotModelListResponse {

    /** 对象类型，固定为 list */
    private String object;

    /** 模型列表 */
    private List<Model> data;

    /**
     * 模型对象
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Model {

        /** 模型 ID，例如 kimi-k3.1-pro */
        private String id;

        /** 对象类型，固定为 model */
        private String object;

        /** 模型创建时的 Unix 时间戳 */
        private Long created;

        /** 模型所有者标识，例如 moonshot */
        @JsonProperty("owned_by")
        private String ownedBy;

        /** 模型支持的最大上下文长度（tokens） */
        @JsonProperty("context_length")
        private Integer contextLength;

        /** 是否支持图片输入 */
        @JsonProperty("supports_image_in")
        private Boolean supportsImageIn;

        /** 是否支持视频输入 */
        @JsonProperty("supports_video_in")
        private Boolean supportsVideoIn;

        /** 是否支持深度思考 */
        @JsonProperty("supports_reasoning")
        private Boolean supportsReasoning;
    }
}
