/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 19:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.aliyun.dashscope.model;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 模型管理请求体（E16 / E18）。字段名保持上游 snake_case，透传。 */
public final class DashscopeModelRequests {

    private DashscopeModelRequests() {
    }

    /** E16 更新限流：{@code models[]} 1~200 项，{@code operation_type} 为 OVERLAY 或 DELETE。 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Aliyun DashScope Update Model Rate Limits")
    public static class LimitUpdate {

        @Schema(description = "1~200 items")
        private List<LimitItem> models;

        @Schema(description = "LlmProvider uid")
        private String providerUid;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class LimitItem {

        private String model;

        /** OVERLAY | DELETE */
        private String operationType;

        /** QPM */
        private Long requestLimit;

        private Integer requestLimitPeriod;

        /** TPM */
        private Long usageLimit;

        private Integer usageLimitPeriod;
    }

    /** E18 更新授权：{@code models[]} 1~20 项，或 {@code access_all_entities} 为 OPEN / CLOSE / KEEP。 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Aliyun DashScope Update Model Permissions")
    public static class PermissionUpdate {

        @Schema(description = "1~20 items; may be empty when accessAllEntities is OPEN/CLOSE/KEEP")
        private List<PermissionItem> models;

        /** OPEN | CLOSE | KEEP */
        private String accessAllEntities;

        @Schema(description = "LlmProvider uid")
        private String providerUid;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class PermissionItem {

        private String model;

        /** 微调授权：官方参数表写 finetune、curl 示例写 fine_tune，实施前须核验（规划 §2.2）。 */
        private Boolean inference;

        private Boolean finetune;

        private Boolean deploy;
    }

    /** 模型列表 / 限流 / 授权查询的通用响应：上游结构透传。 */
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Aliyun DashScope Model Management Response")
    public static class Raw {

        @Schema(description = "Upstream request id")
        private String requestId;

        @Schema(description = "Upstream output (passed through; shape varies by endpoint)")
        private Map<String, Object> output;

        @Schema(description = "Upstream data (model list uses data[] instead of output)")
        private List<Map<String, Object>> data;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ModelsQuery {

        public String name;

        public String model;

        public String language;

        public Integer pageNo;

        public Integer pageSize;

        public List<String> providers;

        public List<String> capabilities;

        public List<String> features;

        public List<String> inferenceProviders;

        public Integer contextWindow;

        public String serviceSite;

        public List<String> supports;

        public List<String> deploymentMethods;

        public String providerUid;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class LimitsQuery {

        public String name;

        public String model;

        public Integer pageNo;

        public Integer pageSize;

        public String providerUid;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class PermissionsQuery {

        public String name;

        public String model;

        public Integer pageNo;

        public Integer pageSize;

        public String authorizationScope;

        public String action;

        public String providerUid;
    }
}
