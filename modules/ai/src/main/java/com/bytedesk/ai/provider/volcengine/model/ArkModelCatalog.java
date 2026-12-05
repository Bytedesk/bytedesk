/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 13:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.model;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import org.jspecify.annotations.Nullable;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 方舟模型目录（来自 {@code https://ark.volcengine.com/models.json}，公开、无需鉴权）
 *
 * <p>与「模型列表」文档对应：https://console.volcengine.com/ark/region:cn-beijing/docs/model-list 。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark model catalog")
public class ArkModelCatalog {

    /** 目录来源站点 */
    private @Nullable String site;

    /** 目录生成时间（ISO-8601） */
    @JsonProperty("generatedAt")
    private @Nullable String generatedAt;

    /** 模型列表 */
    private @Nullable List<Model> models;

    /**
     * 单个模型条目
     *
     * <p>字段均来自远端 JSON，可能缺失，故全部按可空处理。</p>
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Model {

        /** 模型 ID，如 doubao-seed-2-1-pro */
        private @Nullable String name;

        /** 展示名 */
        @JsonProperty("displayName")
        private @Nullable String displayName;

        /** 厂商 */
        private @Nullable String vendor;

        /** 一句话摘要 */
        private @Nullable String summary;

        /** 详细描述 */
        private @Nullable String description;

        /** 主版本号 */
        @JsonProperty("primaryVersion")
        private @Nullable String primaryVersion;

        /** 领域：LLM / Embedding / Audio / ComputerVision */
        private @Nullable List<String> domains;

        /** 任务类型：Chat / TextEmbedding / TextToImage / TextToVideo / SpeechToText ... */
        @JsonProperty("taskTypes")
        private @Nullable List<String> taskTypes;

        /** 标签 */
        private @Nullable List<String> tags;

        /** 更新时间（ISO-8601） */
        @JsonProperty("updatedAt")
        private @Nullable String updatedAt;

        /** 控制台详情页 */
        private @Nullable String url;

        /** Markdown 文档 */
        @JsonProperty("markdownUrl")
        private @Nullable String markdownUrl;
    }

    /**
     * 火山引擎 OpenAPI（管控面）通用响应包裹：{@code {"ResponseMetadata": {...}, "Result": {...}}}
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class OpenApiResponse {

        /** 响应元数据：RequestId / Action / Version / Service / Region / Error */
        @JsonProperty("ResponseMetadata")
        private @Nullable Map<String, Object> responseMetadata;

        /** 业务结果（按 Action 不同而异，透传） */
        @JsonProperty("Result")
        private @Nullable Map<String, Object> result;

        /** 是否成功（ResponseMetadata.Error 为空即成功） */
        public boolean isSuccess() {
            return responseMetadata == null || responseMetadata.get("Error") == null;
        }

        /** RequestId（排查问题用） */
        public @Nullable String getRequestId() {
            return responseMetadata != null && responseMetadata.get("RequestId") instanceof String s ? s : null;
        }

        /** 错误信息（Code / Message），成功时为 null */
        @SuppressWarnings("unchecked")
        public @Nullable Map<String, Object> getError() {
            return responseMetadata != null && responseMetadata.get("Error") instanceof Map<?, ?> m
                    ? (Map<String, Object>) m : null;
        }
    }
}
