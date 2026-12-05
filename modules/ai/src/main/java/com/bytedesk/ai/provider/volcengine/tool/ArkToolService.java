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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.provider.volcengine.response.ArkResponseRequest;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseResult;
import com.bytedesk.ai.provider.volcengine.response.ArkResponseService;
import com.bytedesk.ai.provider.volcengine.tool.ArkToolDefinition.UserLocation;
import com.volcengine.ark.runtime.models.responses.DoubaoAppTool;
import com.volcengine.ark.runtime.models.responses.ImageProcessOptions;
import com.volcengine.ark.runtime.models.responses.ImageProcessTool;
import com.volcengine.ark.runtime.models.responses.KnowledgeSearchTool;
import com.volcengine.ark.runtime.models.responses.McpAllowedTools;
import com.volcengine.ark.runtime.models.responses.McpAllowedToolsFilter;
import com.volcengine.ark.runtime.models.responses.McpApprovalMode;
import com.volcengine.ark.runtime.models.responses.McpRequireApproval;
import com.volcengine.ark.runtime.models.responses.McpTool;
import com.volcengine.ark.runtime.models.responses.Tool;
import com.volcengine.ark.runtime.models.responses.ToolType;
import com.volcengine.ark.runtime.models.responses.UserLocation.TypeEnum;
import com.volcengine.ark.runtime.models.responses.WebSearchSource;
import com.volcengine.ark.runtime.models.responses.WebSearchTool;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 火山引擎方舟 工具调用服务（Responses API {@code tools[]}）
 *
 * <p>在 {@link ArkResponseService} 之上封装工具定义 → SDK {@code Tool} 的映射，并按内置工具
 * 自动追加 Beta 阶段所需的 {@code ark-beta-*} 请求头。支持六类工具：</p>
 * <ul>
 * <li>{@code function}：自定义函数（Function Calling），两轮交互见 {@link ArkResponseService#submitToolOutput}；</li>
 * <li>{@code web_search}：联网搜索（豆包搜索 Custom 版 {@code sources=["doubao"]} / 联网内容插件）；</li>
 * <li>{@code image_process}：图像处理（画点 / 框选 / 缩放 / 旋转），需 {@code ark-beta-image-process}；</li>
 * <li>{@code knowledge_search}：私域知识库搜索（仅旗舰版），需 {@code ark-beta-knowledge-search}；</li>
 * <li>{@code mcp}：云部署 MCP / Remote MCP（Streamable HTTP），需 {@code ark-beta-mcp}，支持审批两轮；</li>
 * <li>{@code doubao_app}：豆包助手，需 {@code ark-beta-doubao-app}。</li>
 * </ul>
 *
 * <p>工具概述：https://console.volcengine.com/ark/region:cn-beijing/docs/tools-overview</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArkToolService {

    /** 图像处理 Beta 头 */
    public static final String HEADER_BETA_IMAGE_PROCESS = "ark-beta-image-process";
    /** 私域知识库搜索 Beta 头 */
    public static final String HEADER_BETA_KNOWLEDGE_SEARCH = "ark-beta-knowledge-search";
    /** MCP Beta 头 */
    public static final String HEADER_BETA_MCP = "ark-beta-mcp";
    /** 豆包助手 Beta 头 */
    public static final String HEADER_BETA_DOUBAO_APP = "ark-beta-doubao-app";

    private static final Set<String> WEB_SEARCH_SOURCES = Set.of(
            "doubao", "search_engine", "douyin", "moji", "toutiao");

    private static final Set<String> MCP_APPROVALS = Set.of("always", "never");

    private final ArkResponseService responseService;

    /** 是否已配置 API Key */
    public boolean isAvailable() {
        return responseService.isAvailable();
    }

    // =====================================================================================
    // 调用
    // =====================================================================================

    /**
     * 工具调用（同步）。
     *
     * @param request 工具请求（tools 必填）
     * @return 结果：{@code text} 为最终回答；{@code functionCalls} 为待执行的自定义函数；
     *         {@code outputItems} 为内置工具调用记录（含 mcp_approval_request）
     * @throws IllegalArgumentException 参数不满足约束
     * @throws IllegalStateException    未配置 API Key
     */
    public ArkResponseResult execute(ArkToolRequest request) {
        Map<String, String> headers = new HashMap<>();
        ArkResponseRequest sdkRequest = build(request, headers);
        return responseService.create(sdkRequest, headers);
    }

    /**
     * 工具调用（流式）。事件语义见 {@link ArkResponseService#createStream(ArkResponseRequest, StreamListener, Map)}。
     */
    public ArkResponseResult executeStream(ArkToolRequest request, ArkResponseService.StreamListener listener) {
        Map<String, String> headers = new HashMap<>();
        ArkResponseRequest sdkRequest = build(request, headers);
        return responseService.createStream(sdkRequest, listener, headers);
    }

    /** 便捷重载：单工具 + 纯文本。 */
    public ArkResponseResult execute(String input, ArkToolDefinition tool) {
        return execute(ArkToolRequest.builder().input(input).tools(List.of(tool)).build());
    }

    /** 便捷重载：联网搜索（联网内容插件）。 */
    public ArkResponseResult webSearch(String input) {
        return execute(input, ArkToolDefinition.webSearch());
    }

    /** 便捷重载：豆包搜索 Custom 版。 */
    public ArkResponseResult doubaoWebSearch(String input) {
        return execute(input, ArkToolDefinition.doubaoWebSearch());
    }

    /** 便捷重载：私域知识库搜索。 */
    public ArkResponseResult knowledgeSearch(String input, String knowledgeResourceId) {
        return execute(input, ArkToolDefinition.knowledgeSearch(knowledgeResourceId));
    }

    /** 便捷重载：Remote MCP（never 审批）。 */
    public ArkResponseResult mcp(String input, String serverLabel, String serverUrl) {
        return execute(input, ArkToolDefinition.mcp(serverLabel, serverUrl));
    }

    /**
     * MCP 审批第二轮：同意 / 拒绝上一轮的 {@code mcp_approval_request} 并继续执行。
     *
     * @param previousResponseId 上一轮 Response id
     * @param approvalRequestId  上一轮 {@code mcp_approval_request} 项的 id
     * @param approve            是否同意
     * @param reason             拒绝原因（可选）
     * @param tools              与上一轮相同的工具定义（需包含该 MCP 工具）
     */
    public ArkResponseResult approveMcp(String previousResponseId, String approvalRequestId, boolean approve,
            String reason, List<ArkToolDefinition> tools) {
        Assert.hasText(previousResponseId, "previousResponseId must not be blank");
        Assert.hasText(approvalRequestId, "approvalRequestId must not be blank");
        ArkToolRequest request = ArkToolRequest.builder()
                .previousResponseId(previousResponseId)
                .inputItems(List.of(ArkResponseRequest.InputItem.ofMcpApprovalResponse(approvalRequestId, approve, reason)))
                .tools(tools)
                .build();
        return execute(request);
    }

    /**
     * 自定义函数第二轮：回传 {@code function_call_output} 并生成最终回答。
     *
     * @param previousResponseId 上一轮 Response id
     * @param callId             上一轮 function_call.call_id
     * @param output             工具执行结果（JSON 字符串）
     */
    public ArkResponseResult submitFunctionOutput(String previousResponseId, String callId, String output) {
        return responseService.submitToolOutput(previousResponseId, callId, output);
    }

    // =====================================================================================
    // 请求构建
    // =====================================================================================

    ArkResponseRequest build(ArkToolRequest request, Map<String, String> headers) {
        validate(request);
        List<Tool> sdkTools = new ArrayList<>();
        for (ArkToolDefinition def : request.getTools()) {
            sdkTools.add(toSdkTool(def, headers));
        }
        ArkResponseRequest built = ArkResponseRequest.builder()
                .model(StringUtils.hasText(request.getModel()) ? request.getModel() : ArkResponseRequest.DEFAULT_MODEL)
                .input(request.getInput())
                .inputItems(request.getInputItems())
                .instructions(request.getInstructions())
                .previousResponseId(request.getPreviousResponseId())
                .store(request.getStore())
                .maxOutputTokens(request.getMaxOutputTokens())
                .thinking(StringUtils.hasText(request.getThinkingType())
                        ? ArkResponseRequest.Thinking.builder().type(request.getThinkingType()).build() : null)
                .reasoning(StringUtils.hasText(request.getEffort())
                        ? ArkResponseRequest.Reasoning.builder().effort(request.getEffort()).build() : null)
                .toolChoice(request.getToolChoice())
                .maxToolCalls(request.getMaxToolCalls())
                .build();
        built.setSdkTools(sdkTools);
        return built;
    }

    /** 单个工具定义 → SDK Tool，并按需向 headers 追加 Beta 头。 */
    static Tool toSdkTool(ArkToolDefinition def, Map<String, String> headers) {
        Assert.notNull(def, "tool must not be null");
        Assert.hasText(def.getType(), "tool.type must not be blank");
        switch (def.getType()) {
            case ArkToolDefinition.TYPE_FUNCTION -> {
                Assert.hasText(def.getName(), "function tool requires name");
                return com.volcengine.ark.runtime.models.responses.FunctionTool.builder()
                        .type(ToolType.FUNCTION)
                        .name(def.getName())
                        .description(def.getDescription())
                        .parameters(def.getParameters())
                        .build();
            }
            case ArkToolDefinition.TYPE_WEB_SEARCH -> {
                WebSearchTool.Builder b = WebSearchTool.builder().type(ToolType.WEB_SEARCH);
                if (def.getSources() != null && !def.getSources().isEmpty()) {
                    boolean doubao = def.getSources().contains("doubao");
                    Assert.isTrue(!doubao || def.getSources().size() == 1,
                            "web_search.sources: 'doubao' cannot be combined with other sources");
                    List<WebSearchSource> sources = new ArrayList<>();
                    for (String s : def.getSources()) {
                        Assert.isTrue(WEB_SEARCH_SOURCES.contains(s),
                                "web_search.sources must be one of " + WEB_SEARCH_SOURCES + " but was " + s);
                        sources.add(WebSearchSource.fromValue(s));
                    }
                    b.sources(sources);
                }
                if (def.getLimit() != null) {
                    Assert.isTrue(def.getLimit() >= 1 && def.getLimit() <= 50, "web_search.limit must be between 1 and 50");
                    b.limit(def.getLimit());
                }
                if (def.getMaxKeyword() != null) {
                    Assert.isTrue(def.getMaxKeyword() >= 1, "web_search.max_keyword must be >= 1");
                    b.maxKeyword(def.getMaxKeyword());
                }
                if (def.getUserLocation() != null) {
                    b.userLocation(toSdkUserLocation(def.getUserLocation()));
                }
                if (def.getFilters() != null) {
                    b.filters(toSdkWebSearchFilters(def.getFilters()));
                }
                return b.build();
            }
            case ArkToolDefinition.TYPE_IMAGE_PROCESS -> {
                headers.put(HEADER_BETA_IMAGE_PROCESS, "true");
                return ImageProcessTool.builder().type(ToolType.IMAGE_PROCESS)
                        .point(toSdkOption(def.getPoint()))
                        .grounding(toSdkOption(def.getGrounding()))
                        .zoom(toSdkOption(def.getZoom()))
                        .rotate(toSdkOption(def.getRotate()))
                        .build();
            }
            case ArkToolDefinition.TYPE_KNOWLEDGE_SEARCH -> {
                Assert.hasText(def.getKnowledgeResourceId(), "knowledge_search requires knowledge_resource_id");
                headers.put(HEADER_BETA_KNOWLEDGE_SEARCH, "true");
                return KnowledgeSearchTool.builder().type(ToolType.KNOWLEDGE_SEARCH)
                        .knowledgeResourceId(def.getKnowledgeResourceId())
                        .description(def.getKnowledgeDescription())
                        .limit(def.getKnowledgeLimit())
                        .denseWeight(def.getDenseWeight())
                        .docFilter(def.getDocFilter())
                        .rankingOptions(def.getRankingOptions())
                        .maxKeyword(def.getKnowledgeMaxKeyword())
                        .build();
            }
            case ArkToolDefinition.TYPE_MCP -> {
                Assert.hasText(def.getServerLabel(), "mcp requires server_label");
                Assert.hasText(def.getServerUrl(), "mcp requires server_url");
                headers.put(HEADER_BETA_MCP, "true");
                McpTool.Builder b = McpTool.builder().type(ToolType.MCP)
                        .serverLabel(def.getServerLabel())
                        .serverUrl(def.getServerUrl())
                        .serverDescription(def.getServerDescription())
                        .headers(def.getHeaders());
                if (StringUtils.hasText(def.getRequireApproval())) {
                    Assert.isTrue(MCP_APPROVALS.contains(def.getRequireApproval()),
                            "mcp.require_approval must be always or never but was " + def.getRequireApproval());
                    b.requireApproval("always".equals(def.getRequireApproval())
                            ? McpRequireApproval.ofMcpApprovalMode(McpApprovalMode.ALWAYS)
                            : McpRequireApproval.ofMcpApprovalMode(McpApprovalMode.NEVER));
                }
                if (def.getAllowedTools() != null && def.getAllowedTools().getToolNames() != null) {
                    // 官方文档为 {"allowed_tools":{"tool_names":[...]}}；SDK 的 ofList 会序列化为裸数组，
                    // 需用 ofMcpAllowedToolsFilter 才能得到文档结构
                    b.allowedTools(McpAllowedTools.ofMcpAllowedToolsFilter(
                            McpAllowedToolsFilter.builder().toolNames(def.getAllowedTools().getToolNames()).build()));
                }
                return b.build();
            }
            case ArkToolDefinition.TYPE_DOUBAO_APP -> {
                headers.put(HEADER_BETA_DOUBAO_APP, "true");
                DoubaoAppTool.Builder b = DoubaoAppTool.builder().type(ToolType.DOUBAO_APP)
                        .feature(toSdkDoubaoAppFeature(def.getFeature()));
                if (def.getDoubaoAppUserLocation() != null) {
                    b.userLocation(toSdkUserLocation(def.getDoubaoAppUserLocation()));
                }
                return b.build();
            }
            default -> throw new IllegalArgumentException("unsupported tool type: " + def.getType()
                    + " (expected function / web_search / image_process / knowledge_search / mcp / doubao_app)");
        }
    }

    private static com.volcengine.ark.runtime.models.responses.UserLocation toSdkUserLocation(UserLocation loc) {
        return com.volcengine.ark.runtime.models.responses.UserLocation.builder()
                .type(TypeEnum.APPROXIMATE)
                .country(loc.getCountry())
                .region(loc.getRegion())
                .city(loc.getCity())
                .build();
    }

    private static com.volcengine.ark.runtime.models.responses.WebSearchFilters toSdkWebSearchFilters(
            ArkToolDefinition.WebSearchFilters f) {
        return com.volcengine.ark.runtime.models.responses.WebSearchFilters.builder()
                .allowedDomains(f.getAllowedDomains())
                .blockedDomains(f.getBlockedDomains())
                .authInfoLevel(f.getAuthInfoLevel())
                .build();
    }

    private static ImageProcessOptions toSdkOption(ArkToolDefinition.Option option) {
        return option == null ? null : ImageProcessOptions.builder().type(option.getType()).build();
    }

    private static com.volcengine.ark.runtime.models.responses.DoubaoAppFeature toSdkDoubaoAppFeature(
            ArkToolDefinition.DoubaoAppFeature f) {
        if (f == null) {
            return null;
        }
        com.volcengine.ark.runtime.models.responses.DoubaoAppFeature.Builder b =
                com.volcengine.ark.runtime.models.responses.DoubaoAppFeature.builder();
        if (f.getChat() != null) b.chat(toSdkDoubaoAppItem(f.getChat()));
        if (f.getDeepChat() != null) b.deepChat(toSdkDoubaoAppItem(f.getDeepChat()));
        if (f.getAiSearch() != null) b.aiSearch(toSdkDoubaoAppItem(f.getAiSearch()));
        if (f.getReasoningSearch() != null) b.reasoningSearch(toSdkDoubaoAppItem(f.getReasoningSearch()));
        return b.build();
    }

    private static com.volcengine.ark.runtime.models.responses.DoubaoAppFeatureItem toSdkDoubaoAppItem(
            ArkToolDefinition.DoubaoAppFeatureItem item) {
        Assert.hasText(item.getType(), "doubao_app feature type must be enabled or disabled");
        return com.volcengine.ark.runtime.models.responses.DoubaoAppFeatureItem.builder()
                .type(com.volcengine.ark.runtime.models.responses.DoubaoAppFeatureMode.fromValue(item.getType()))
                .roleDescription(item.getRoleDescription())
                .build();
    }

    // =====================================================================================
    // 校验
    // =====================================================================================

    static void validate(ArkToolRequest request) {
        Assert.notNull(request, "request must not be null");
        Assert.notEmpty(request.getTools(), "tools must not be empty");
        boolean hasInput = StringUtils.hasText(request.getInput())
                || (request.getInputItems() != null && !request.getInputItems().isEmpty());
        Assert.isTrue(hasInput || StringUtils.hasText(request.getPreviousResponseId()),
                "input or input_items is required");
        for (int i = 0; i < request.getTools().size(); i++) {
            Assert.notNull(request.getTools().get(i), "tools[" + i + "] must not be null");
        }
    }
}
