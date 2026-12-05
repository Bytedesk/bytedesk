/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-03 11:10:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.volcengine.tool;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 方舟工具定义（Responses API {@code tools[]} 的一项）
 *
 * <p>工具概述：https://console.volcengine.com/ark/region:cn-beijing/docs/tools-overview</p>
 *
 * <p>按 {@link #type} 区分，字段按需填写：</p>
 * <table border="1">
 *   <tr><th>type</th><th>必填字段</th><th>可选字段</th><th>Beta 请求头</th></tr>
 *   <tr><td>{@code function}</td><td>name</td><td>description, parameters</td><td>—</td></tr>
 *   <tr><td>{@code web_search}</td><td>—</td><td>sources, limit, maxKeyword, userLocation, filters</td><td>—</td></tr>
 *   <tr><td>{@code image_process}</td><td>—</td><td>point / grounding / zoom / rotate（enabled|disabled）</td><td>{@code ark-beta-image-process: true}</td></tr>
 *   <tr><td>{@code knowledge_search}</td><td>knowledgeResourceId</td><td>limit, denseWeight, docFilter, rankingOptions, maxKeyword</td><td>{@code ark-beta-knowledge-search: true}</td></tr>
 *   <tr><td>{@code mcp}</td><td>serverLabel, serverUrl</td><td>requireApproval, allowedTools, headers, serverDescription</td><td>{@code ark-beta-mcp: true}</td></tr>
 *   <tr><td>{@code doubao_app}</td><td>—</td><td>feature.{chat|deepChat|aiSearch|reasoningSearch}, userLocation</td><td>{@code ark-beta-doubao-app: true}</td></tr>
 * </table>
 *
 * <ul>
 * <li>联网搜索：<https://console.volcengine.com/ark/region:cn-beijing/docs/web-search></li>
 * <li>图像处理：<https://console.volcengine.com/ark/region:cn-beijing/docs/image-process></li>
 * <li>私域知识库搜索：<https://console.volcengine.com/ark/region:cn-beijing/docs/knowledge-search></li>
 * <li>云部署 MCP / Remote MCP：<https://console.volcengine.com/ark/region:cn-beijing/docs/mcp-remote-mcp></li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Volcengine Ark tool definition (function / web_search / image_process / knowledge_search / mcp / doubao_app)")
public class ArkToolDefinition {

    /** 自定义函数 */
    public static final String TYPE_FUNCTION = "function";
    /** 联网搜索（豆包搜索 Custom 版 / 联网内容插件） */
    public static final String TYPE_WEB_SEARCH = "web_search";
    /** 图像处理 */
    public static final String TYPE_IMAGE_PROCESS = "image_process";
    /** 私域知识库搜索 */
    public static final String TYPE_KNOWLEDGE_SEARCH = "knowledge_search";
    /** 云部署 MCP / Remote MCP */
    public static final String TYPE_MCP = "mcp";
    /** 豆包助手 */
    public static final String TYPE_DOUBAO_APP = "doubao_app";

    /** 工具类型：function / web_search / image_process / knowledge_search / mcp / doubao_app */
    private String type;

    // ===================== function =====================

    /** function：函数名 */
    private String name;

    /** function：函数描述 */
    private String description;

    /** function：参数 JSON Schema（type=object） */
    private Map<String, Object> parameters;

    // ===================== web_search =====================

    /**
     * web_search：搜索来源。
     * <ul>
     * <li>豆包搜索 Custom 版：固定 {@code ["doubao"]}，且不能与其他来源同时配置；此时 limit / maxKeyword / userLocation 不生效。</li>
     * <li>联网内容插件：默认 {@code search_engine}，可追加 douyin / moji / toutiao。</li>
     * </ul>
     */
    private List<String> sources;

    /** web_search：单轮搜索返回的最大结果条数，取值 1~50，默认 10（仅联网内容插件） */
    private Long limit;

    /** web_search：限制改写后的搜索关键词个数（仅联网内容插件） */
    @JsonProperty("max_keyword")
    private Integer maxKeyword;

    /** web_search：用户地理位置（仅联网内容插件） */
    @JsonProperty("user_location")
    private UserLocation userLocation;

    /** web_search：域名白名单 / 黑名单与认证等级 */
    private WebSearchFilters filters;

    // ===================== image_process =====================

    /** image_process：画点 */
    private Option point;

    /** image_process：区域框选 / 裁剪 */
    private Option grounding;

    /** image_process：缩放 */
    private Option zoom;

    /** image_process：旋转 */
    private Option rotate;

    // ===================== knowledge_search =====================

    /** knowledge_search：已授权的知识库资源 ID（必填，仅支持旗舰版知识库） */
    @JsonProperty("knowledge_resource_id")
    private String knowledgeResourceId;

    /** knowledge_search：工具描述（与 function.description 区分命名） */
    @JsonProperty("knowledge_description")
    private String knowledgeDescription;

    /** knowledge_search：最多返回的搜索结果数（与 web_search.limit 区分命名） */
    @JsonProperty("knowledge_limit")
    private Long knowledgeLimit;

    /** knowledge_search：稠密检索权重 */
    @JsonProperty("dense_weight")
    private Double denseWeight;

    /** knowledge_search：文档过滤条件 */
    @JsonProperty("doc_filter")
    private Map<String, Object> docFilter;

    /** knowledge_search：重排选项，如 {@code {"get_attachment_link": true}} */
    @JsonProperty("ranking_options")
    private Map<String, Object> rankingOptions;

    /** knowledge_search：限制改写后的搜索关键词数（与 web_search.max_keyword 区分命名） */
    @JsonProperty("knowledge_max_keyword")
    private Long knowledgeMaxKeyword;

    // ===================== mcp =====================

    /** mcp：服务标签（必填） */
    @JsonProperty("server_label")
    private String serverLabel;

    /** mcp：Streamable HTTP 地址（必填） */
    @JsonProperty("server_url")
    private String serverUrl;

    /** mcp：审批策略，always / never */
    @JsonProperty("require_approval")
    private String requireApproval;

    /** mcp：只允许调用的工具名列表 */
    @JsonProperty("allowed_tools")
    private AllowedTools allowedTools;

    /** mcp：透传给 MCP Server 的请求头，如 {@code {"Authorization": "Bearer <token>"}} */
    private Map<String, String> headers;

    /** mcp：服务描述 */
    @JsonProperty("server_description")
    private String serverDescription;

    // ===================== doubao_app =====================

    /** doubao_app：功能开关（chat / deepChat / aiSearch / reasoningSearch） */
    private DoubaoAppFeature feature;

    /** doubao_app：用户地理位置 */
    @JsonProperty("doubao_app_user_location")
    private UserLocation doubaoAppUserLocation;

    // =====================================================================================
    // 嵌套类型
    // =====================================================================================

    /**
     * 用户地理位置：{@code {"type":"approximate","country":"中国","region":"浙江","city":"杭州"}}
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class UserLocation {

        /** 固定 approximate */
        private String type;

        /** 国家 */
        private String country;

        /** 地区 / 省 */
        private String region;

        /** 城市 */
        private String city;

        public static UserLocation approximate(String country, String region, String city) {
            return UserLocation.builder().type("approximate").country(country).region(region).city(city).build();
        }
    }

    /**
     * 联网搜索域名过滤
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WebSearchFilters {

        /** 仅允许的域名 */
        @JsonProperty("allowed_domains")
        private List<String> allowedDomains;

        /** 排除的域名 */
        @JsonProperty("blocked_domains")
        private List<String> blockedDomains;

        /** 认证信息等级 */
        @JsonProperty("auth_info_level")
        private Integer authInfoLevel;
    }

    /**
     * 图像处理子开关：type=enabled / disabled
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Option {

        /** enabled / disabled */
        private String type;

        public static Option enabled() {
            return new Option("enabled");
        }

        public static Option disabled() {
            return new Option("disabled");
        }
    }

    /**
     * MCP 允许的工具过滤
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class AllowedTools {

        /** 允许调用的 MCP 工具名列表 */
        @JsonProperty("tool_names")
        private List<String> toolNames;
    }

    /**
     * 豆包助手功能开关
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class DoubaoAppFeature {

        /** 日常沟通 */
        private DoubaoAppFeatureItem chat;

        /** 深度沟通 */
        @JsonProperty("deep_chat")
        private DoubaoAppFeatureItem deepChat;

        /** 联网搜索 */
        @JsonProperty("ai_search")
        private DoubaoAppFeatureItem aiSearch;

        /** 深度搜索 */
        @JsonProperty("reasoning_search")
        private DoubaoAppFeatureItem reasoningSearch;
    }

    /**
     * 豆包助手单项功能：type=enabled / disabled + 角色描述
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class DoubaoAppFeatureItem {

        /** enabled / disabled */
        private String type;

        /** 角色描述（如"你是科技领域助手，专业解答行业问题"） */
        @JsonProperty("role_description")
        private String roleDescription;

        public static DoubaoAppFeatureItem enabled(String roleDescription) {
            return DoubaoAppFeatureItem.builder().type("enabled").roleDescription(roleDescription).build();
        }
    }

    // =====================================================================================
    // 静态工厂
    // =====================================================================================

    /** 自定义函数 */
    public static ArkToolDefinition function(String name, String description, Map<String, Object> parameters) {
        return ArkToolDefinition.builder().type(TYPE_FUNCTION).name(name).description(description).parameters(parameters).build();
    }

    /** 联网内容插件（默认 search_engine） */
    public static ArkToolDefinition webSearch() {
        return ArkToolDefinition.builder().type(TYPE_WEB_SEARCH).build();
    }

    /** 豆包搜索 Custom 版（sources 固定 ["doubao"]） */
    public static ArkToolDefinition doubaoWebSearch() {
        return ArkToolDefinition.builder().type(TYPE_WEB_SEARCH).sources(List.of("doubao")).build();
    }

    /** 图像处理：仅开启缩放 */
    public static ArkToolDefinition imageProcessZoom() {
        return ArkToolDefinition.builder().type(TYPE_IMAGE_PROCESS).zoom(Option.enabled()).build();
    }

    /** 私域知识库搜索 */
    public static ArkToolDefinition knowledgeSearch(String knowledgeResourceId) {
        return ArkToolDefinition.builder().type(TYPE_KNOWLEDGE_SEARCH).knowledgeResourceId(knowledgeResourceId).build();
    }

    /** Remote MCP（never 审批） */
    public static ArkToolDefinition mcp(String serverLabel, String serverUrl) {
        return ArkToolDefinition.builder().type(TYPE_MCP).serverLabel(serverLabel).serverUrl(serverUrl)
                .requireApproval("never").build();
    }

    /** 豆包助手：开启联网搜索 */
    public static ArkToolDefinition doubaoAppAiSearch(String roleDescription) {
        return ArkToolDefinition.builder().type(TYPE_DOUBAO_APP)
                .feature(DoubaoAppFeature.builder().aiSearch(DoubaoAppFeatureItem.enabled(roleDescription)).build()).build();
    }
}
