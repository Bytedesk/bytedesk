/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *   Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *   contact: 270580156@qq.com
 * 联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.openai;

import java.util.Locale;

import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.util.StringUtils;

import com.bytedesk.ai.llm_provider.LlmProviderApiStyleEnum;
import com.bytedesk.ai.llm_provider.LlmProviderEntity;
import com.bytedesk.ai.robot.RobotLlm;
import com.bytedesk.ai.robot.enums.RobotReasoningEffortEnum;
import com.bytedesk.core.llm.LlmProviderConstants;

import lombok.extern.slf4j.Slf4j;

/**
 * 供应商级 {@code apiStyle=RESPONSES} 的通用 Responses 链路支撑。
 *
 * <p>
 * OpenAI Responses API 已被多家厂商以 OpenAI 兼容形式实现（智谱 / DeepSeek / 火山方舟 / 阿里云百炼等），
 * 协议形状与 OpenAI 一致，但各家的 {@code baseUrl} 版本段不同。本类把与具体 provider service 无关的
 * 部分抽出来复用：
 * </p>
 * <ol>
 * <li>{@link #parseApiStyle}：解析库内 {@code api_style}，非法值抛出而非按旧协议处理；</li>
 * <li>{@link #resolveResponsesBaseUrl}：按 provider 类型归一化 baseUrl，保证最终请求落到 {@code /responses}；</li>
 * <li>{@link #buildResponsesOptions}：构造 Responses options（字段映射 + 模型能力裁剪）。</li>
 * </ol>
 * <p>
 * model 与 options <b>必须成对</b>：{@code ResponsesRequestBuilder} 会把 {@code Prompt.getOptions()}
 * 强转为 {@code OpenAiResponsesChatOptions}，ChatModel 由 {@link OpenAiResponsesModelFactory#chatModel} 构建。
 * </p>
 *
 * <p>已核实的 Responses 端点（2026-12）：</p>
 * <ul>
 * <li>OpenAI：{@code https://api.openai.com/v1/responses}；</li>
 * <li>智谱：{@code https://open.bigmodel.cn/api/v1/responses}（不是对话补全的 {@code /api/paas/v4}）；</li>
 * <li>DeepSeek：{@code https://api.deepseek.com/responses}（根路径，<b>无</b>版本段）；</li>
 * <li>火山方舟：{@code https://ark.cn-beijing.volces.com/api/v3/responses}；</li>
 * <li>阿里云百炼：{@code https://dashscope.aliyuncs.com/compatible-mode/v1/responses}
 *     （与对话补全的 {@code /api/v1} 不同；业务空间专属域名 {@code {WorkspaceId}.cn-beijing.maas.aliyuncs.com} 同样适用）。</li>
 * </ul>
 *
 * @author bytedesk.com
 */
@Slf4j
public final class ResponsesApiStyleSupport {

    private ResponsesApiStyleSupport() {
    }

    // ---------- baseUrl ----------

    /** OpenAI 官方 API 根 URL（{@code providers.json} 预置的 openai.baseUrl，不含版本段）。 */
    public static final String OPENAI_API_ROOT = "https://api.openai.com";

    /** {@code OpenAiSetup.calculateBaseUrl} 对 OPEN_AI provider 在 baseUrl 为空时使用的默认值。 */
    public static final String DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1";

    /** 火山方舟 Responses API 官方基址（含版本段，SDK 在其后拼 {@code /responses}）。 */
    public static final String DEFAULT_VOLCENGINE_RESPONSES_BASE_URL = "https://ark.cn-beijing.volces.com/api/v3";

    /**
     * 阿里云百炼 OpenAI 兼容 Responses API 官方基址（{@code /compatible-mode/v1}，SDK 在其后拼
     * {@code /responses}）。官方明确：旧版 {@code /api/v2/apps/protocols/compatible-mode/v1/responses}
     * 已停止维护；对话补全的 {@code /api/v1} 下<b>没有</b> Responses 端点。
     */
    public static final String DEFAULT_DASHSCOPE_RESPONSES_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1";

    /** 智谱 Response API 官方基址：与对话补全的 {@code /api/paas/v4} 不同。 */
    public static final String DEFAULT_ZHIPUAI_RESPONSES_BASE_URL = "https://open.bigmodel.cn/api/v1";

    /** DeepSeek Responses API 官方基址：根路径，无版本段。 */
    public static final String DEFAULT_DEEPSEEK_RESPONSES_BASE_URL = "https://api.deepseek.com";

    // ---------- apiStyle ----------

    /**
     * 解析库内 {@code api_style} 值；非法值抛出而非按旧协议处理。
     */
    public static LlmProviderApiStyleEnum parseApiStyle(LlmProviderEntity provider) {
        String raw = provider.getApiStyle();
        if (!StringUtils.hasText(raw)) {
            // 历史数据：列默认值为 CHAT_COMPLETIONS，空值等价旧协议
            return LlmProviderApiStyleEnum.CHAT_COMPLETIONS;
        }
        try {
            return LlmProviderApiStyleEnum.of(raw);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Provider " + provider.getUid() + " has invalid apiStyle '" + raw
                    + "'; expected one of [CHAT_COMPLETIONS, RESPONSES]", e);
        }
    }

    /**
     * 供应商是否显式配置为 Responses 风格（非法值同样抛出，不得静默按旧协议处理）。
     */
    public static boolean isResponses(LlmProviderEntity provider) {
        return parseApiStyle(provider) == LlmProviderApiStyleEnum.RESPONSES;
    }

    /**
     * 解析用于构建 Responses SDK client 的 baseUrl。
     *
     * <p>Spring AI 2.1.0 的 {@code OpenAiSetup.calculateBaseUrl} 对 {@code OPEN_AI} provider <b>原样返回</b>
     * baseUrl（不补版本段、不去尾斜杠），官方 SDK 再在其后拼接 {@code /responses}。因此 baseUrl
     * 必须包含目标端点的版本段，否则请求会打到错误路径。各厂商版本段不同，按 provider 类型归一化：</p>
     * <ul>
     * <li>去掉尾部斜杠：{@code https://x/v1/} → {@code https://x/v1}，避免拼出 {@code /v1//responses}；</li>
     * <li>OpenAI：预置的官方根 URL {@code https://api.openai.com} 补 {@code /v1}；</li>
     * <li>智谱：对话补全地址 {@code /api/paas[/v4]} 改写为 Responses 基址 {@code /api/v1}；</li>
     * <li>DeepSeek：剥离 {@code /v1}、{@code /beta}、{@code /anthropic} 尾段，回到根地址；</li>
     * <li>火山方舟：根地址补 {@code /api/v3}，已含该版本段的保持不变；</li>
     * <li>阿里云百炼：对话补全 {@code /api/v1}、根地址、旧版 {@code /api/v2/apps/protocols/compatible-mode/v1}
 *     均改写为 {@code /compatible-mode/v1}；已是该路径或业务空间专属域名 {@code *.maas.aliyuncs.com/compatible-mode/v1} 原样保留；</li>
     * <li>其他 URL（含反向代理前缀）<b>原样返回</b>——无法推断是否含版本段，不静默改写，由端点 404 明确暴露。</li>
     * </ul>
     *
     * <p>本方法只影响 client 构建使用的地址，<b>不修改</b> provider 实体或已保存的 URL。</p>
     *
     * @param providerType provider 类型（{@code provider_type}），用于选择归一化策略
     * @param baseUrl      provider 已保存的 baseUrl，可为空
     * @return 用于构建 SDK client 的 baseUrl（无尾斜杠，含版本段）
     */
    public static String resolveResponsesBaseUrl(String providerType, String baseUrl) {
        if (!StringUtils.hasText(providerType)) {
            return resolveOpenAiResponsesBaseUrl(baseUrl);
        }
        return switch (providerType.trim().toLowerCase(Locale.ROOT)) {
            case LlmProviderConstants.ZHIPUAI -> resolveZhipuaiResponsesBaseUrl(baseUrl);
            case LlmProviderConstants.DEEPSEEK -> resolveDeepseekResponsesBaseUrl(baseUrl);
            case LlmProviderConstants.VOLCENGINE -> resolveVolcengineResponsesBaseUrl(baseUrl);
            case LlmProviderConstants.DASHSCOPE -> resolveDashscopeResponsesBaseUrl(baseUrl);
            default -> resolveOpenAiResponsesBaseUrl(baseUrl);
        };
    }

    /**
     * OpenAI 官方及 OpenAI 兼容端点的 baseUrl 归一化（{@code type=openai} / {@code custom} /
     * {@code aliyun_openai} 等）。
     */
    public static String resolveOpenAiResponsesBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_OPENAI_BASE_URL;
        }
        String trimmed = trimTrailingSlashes(baseUrl);
        if (trimmed.isEmpty()) {
            return DEFAULT_OPENAI_BASE_URL;
        }
        if (OPENAI_API_ROOT.equalsIgnoreCase(trimmed)) {
            return DEFAULT_OPENAI_BASE_URL;
        }
        return trimmed;
    }

    /** 智谱 Responses baseUrl：{@code /api/paas[/v4]} → {@code /api/v1}；根地址补 {@code /api/v1}。 */
    static String resolveZhipuaiResponsesBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_ZHIPUAI_RESPONSES_BASE_URL;
        }
        String url = trimTrailingSlashes(baseUrl);
        int paasIndex = url.indexOf("/api/paas");
        if (paasIndex >= 0) {
            return url.substring(0, paasIndex) + "/api/v1";
        }
        if (url.endsWith("/api/v1") || url.contains("/api/v1/")) {
            return url;
        }
        if (url.contains("/api/")) {
            // 自定义的 /api/xxx 路径：无法推断，原样返回
            return url;
        }
        return url + "/api/v1";
    }

    /** DeepSeek Responses baseUrl：剥离 {@code /v1}、{@code /beta}、{@code /anthropic} 尾段，回到根地址。 */
    static String resolveDeepseekResponsesBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_DEEPSEEK_RESPONSES_BASE_URL;
        }
        String url = trimTrailingSlashes(baseUrl);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String suffix : new String[] { "/v1", "/beta", "/anthropic" }) {
                // 只剥离作为独立路径段的尾段，避免误伤 https://api.deepseek.com/v1x 这类自定义代理路径
                if (url.endsWith(suffix) && !url.endsWith("://" + suffix)) {
                    url = url.substring(0, url.length() - suffix.length());
                    changed = true;
                }
            }
            url = trimTrailingSlashes(url);
        }
        return url;
    }

    /** 火山方舟 Responses baseUrl：根地址补 {@code /api/v3}；已含版本段或其他自定义路径原样返回。 */
    static String resolveVolcengineResponsesBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_VOLCENGINE_RESPONSES_BASE_URL;
        }
        String url = trimTrailingSlashes(baseUrl);
        if (url.endsWith("/api/v3")) {
            return url;
        }
        String path = uriPath(url);
        if (path.isEmpty() || "/".equals(path)) {
            return url + "/api/v3";
        }
        return url;
    }

    /** 百炼 OpenAI 兼容 Responses 的路径段（含版本）。 */
    static final String DASHSCOPE_COMPATIBLE_MODE_V1 = "/compatible-mode/v1";

    /**
     * 阿里云百炼 Responses baseUrl：统一归一到 {@code {authority}/compatible-mode/v1}。
     *
     * <p>需要改写的常见形态：对话补全的 {@code /api/v1[/...]}、根地址、{@code /v1}、旧版已停止维护的
     * {@code /api/v2/apps/protocols/compatible-mode/v1[/responses]}、以及早期错误假设的 {@code /api/v2}。
     * 已是 {@code /compatible-mode/v1}（含业务空间专属域名 {@code *.maas.aliyuncs.com}）保留 authority 不变，
     * 多余的子路径（如把完整 {@code /responses} 也填了进来）剥掉；其他自定义路径（反向代理）原样返回。</p>
     */
    static String resolveDashscopeResponsesBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_DASHSCOPE_RESPONSES_BASE_URL;
        }
        String url = trimTrailingSlashes(baseUrl);
        String path = uriPath(url);
        if (path.isEmpty() || "/".equals(path)
                || path.equals("/api/v1") || path.startsWith("/api/v1/")
                || path.equals("/api/v2") || path.startsWith("/api/v2/")
                || path.equals("/v1") || path.startsWith("/v1/")
                || path.equals("/compatible-mode") || path.equals("/compatible-mode/")) {
            return schemeAndAuthority(url) + DASHSCOPE_COMPATIBLE_MODE_V1;
        }
        if (path.startsWith(DASHSCOPE_COMPATIBLE_MODE_V1 + "/")) {
            return schemeAndAuthority(url) + DASHSCOPE_COMPATIBLE_MODE_V1;
        }
        return url;
    }

    private static String trimTrailingSlashes(String url) {
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String uriPath(String url) {
        int schemeIndex = url.indexOf("://");
        if (schemeIndex < 0) {
            return "";
        }
        int pathIndex = url.indexOf('/', schemeIndex + 3);
        if (pathIndex < 0) {
            return "";
        }
        String path = url.substring(pathIndex);
        int queryIndex = path.indexOf('?');
        return queryIndex >= 0 ? path.substring(0, queryIndex) : path;
    }

    private static String schemeAndAuthority(String url) {
        int schemeIndex = url.indexOf("://");
        if (schemeIndex < 0) {
            return url;
        }
        int pathIndex = url.indexOf('/', schemeIndex + 3);
        return pathIndex >= 0 ? url.substring(0, pathIndex) : url;
    }

    // ---------- options ----------

    /**
     * 构造 Responses options 的基础部分（model / maxOutputTokens / sampling / reasoning.effort），
     * 不含工具回调——工具回调与请求级 toolContext 由具体 provider service 通过
     * {@code BaseSpringAIService#applyRobotToolCallbacks} 注入，口径与 Chat Completions 链路一致。
     *
     * <p>Chat Completions → Responses 字段映射（语义差异集中处）：</p>
     * <ul>
     * <li>{@code maxTokens} → {@code maxOutputTokens()}（名称/语义不同）；</li>
     * <li>{@code stops}：不映射——Responses API 不支持 stop 序列；</li>
     * <li>{@code temperature}/{@code topP}/{@code reasoningEffort}：按模型能力裁剪，见 {@link ModelCapability}。
     * {@code RobotLlm} 默认 {@code temperature=0.0 / topP=0.7 / reasoningEffort=LOW}，不能把"非 null"
     * 当成"用户显式设置"发给所有模型：推理模型拒绝 sampling，非推理模型拒绝 reasoning.effort。</li>
     * </ul>
     *
     * @return Responses options；model 为空或构造失败时返回 null
     */
    public static OpenAiResponsesChatOptions buildResponsesOptions(RobotLlm llm) {
        if (llm == null || !StringUtils.hasText(llm.getTextModel())) {
            return null;
        }
        try {
            String model = llm.getTextModel().trim();
            ModelCapability capability = ModelCapability.of(model);
            OpenAiResponsesChatOptions.Builder builder = OpenAiResponsesChatOptions.builder()
                    .model(model);
            if (llm.getMaxTokens() != null) {
                builder.maxOutputTokens(llm.getMaxTokens());
            }
            if (capability.supportsSampling()) {
                if (llm.getTemperature() != null) {
                    builder.temperature(llm.getTemperature());
                }
                if (llm.getTopP() != null) {
                    builder.topP(llm.getTopP());
                }
            } else if (llm.getTemperature() != null || llm.getTopP() != null) {
                log.info(
                        "Model {} does not accept sampling parameters on the Responses API; temperature/topP omitted",
                        model);
            }
            String reasoningEffort = toResponsesReasoningEffort(llm.getReasoningEffort());
            if (reasoningEffort != null) {
                if (capability.supportsReasoning()) {
                    builder.reasoningEffort(reasoningEffort);
                } else {
                    log.info("Model {} does not accept reasoning.effort on the Responses API; reasoningEffort omitted",
                            model);
                }
            }
            return builder.build();
        } catch (Exception e) {
            log.error("Error creating Responses options for model {}", llm.getTextModel(), e);
            return null;
        }
    }

    /**
     * OpenAI Responses API 的模型参数能力（首批验收范围内按官方命名约定建立的小范围映射）。
     *
     * <p>判定基于模型名前缀（{@code o1/o3/o4} 与 {@code gpt-5} 系列为推理模型），<b>不做</b> HTTP 400 后
     * 静默删参重试：无法识别的模型名按"未知"处理，两者都不发送并记录 warn，由端点明确报错；
     * 不修改数据库中的原值。</p>
     */
    public enum ModelCapability {
        SAMPLING, REASONING, UNKNOWN;

        static final String LOG_PREFIX = "[responses-model-capability]";

        public static ModelCapability of(String model) {
            if (!StringUtils.hasText(model)) {
                return UNKNOWN;
            }
            String m = model.trim().toLowerCase(Locale.ROOT);
            // 去掉常见的日期/快照后缀：gpt-4o-2024-08-06、o3-mini-2025-01-31
            String base = m.replaceAll("-\\d{4}-\\d{2}(-\\d{2})?$", "");
            boolean reasoning = base.equals("o1") || base.startsWith("o1-")
                    || base.equals("o3") || base.startsWith("o3-")
                    || base.equals("o4") || base.startsWith("o4-")
                    || base.equals("gpt-5") || base.startsWith("gpt-5");
            if (reasoning) {
                return REASONING;
            }
            boolean sampling = base.startsWith("gpt-3.5") || base.startsWith("gpt-4")
                    || base.equals("gpt-4o") || base.startsWith("gpt-4o")
                    || base.startsWith("gpt-4.1") || base.startsWith("gpt-4.5") || base.startsWith("chatgpt-4o");
            if (sampling) {
                return SAMPLING;
            }
            log.warn(
                    "{} Unknown model '{}' for Responses API: cannot confirm sampling/reasoning support; both temperature/topP and reasoning.effort are omitted and the endpoint decides",
                    LOG_PREFIX, model);
            return UNKNOWN;
        }

        public boolean supportsSampling() {
            return this == SAMPLING;
        }

        public boolean supportsReasoning() {
            return this == REASONING;
        }
    }

    /**
     * RobotReasoningEffortEnum（LOW/HIGH/XHIGH/MAX）→ Responses SDK 接受的小写值。
     * 值非法时返回 null（不设置），由具体端点决定是否支持（如 MAX 仅部分模型支持）。
     */
    public static String toResponsesReasoningEffort(String robotReasoningEffort) {
        if (!StringUtils.hasText(robotReasoningEffort)) {
            return null;
        }
        try {
            RobotReasoningEffortEnum.valueOf(robotReasoningEffort.trim().toUpperCase(Locale.ROOT));
            return robotReasoningEffort.trim().toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            log.warn("Unknown reasoningEffort '{}', omitting from Responses options", robotReasoningEffort);
            return null;
        }
    }

    /** Spring AI 2.1.0 写入 {@code ChatResponseMetadata} 的 Responses 终态状态键。 */
    public static final String METADATA_RESPONSES_STATUS = "openai.responses.status";

    /** Spring AI 2.1.0 写入 {@code ChatResponseMetadata} 的未完成原因键（如 max_output_tokens / content_filter）。 */
    public static final String METADATA_RESPONSES_INCOMPLETE_REASON = "openai.responses.incomplete_reason";

    /** Responses 终态 {@code status=incomplete}（SDK 不抛异常，Spring AI 当普通完成交付）。 */
    public static final String RESPONSES_STATUS_INCOMPLETE = "incomplete";

    /**
     * 判断 Responses 终态 chunk 是否为 {@code incomplete}：Spring AI 2.1.0 对 {@code response.incomplete}
     * 不抛异常，而是作为普通 completed 交付，仅在 metadata 里保留状态键。
     * 非 Responses 链路（Chat Completions）无此键，返回 false。
     */
    public static boolean isIncompleteResponse(org.springframework.ai.chat.model.ChatResponse response) {
        if (response == null || response.getMetadata() == null) {
            return false;
        }
        try {
            Object status = response.getMetadata().get(METADATA_RESPONSES_STATUS);
            return status != null && RESPONSES_STATUS_INCOMPLETE.equalsIgnoreCase(String.valueOf(status));
        } catch (RuntimeException e) {
            // metadata 实现不支持该键或类型不匹配：按"非 incomplete"处理
            return false;
        }
    }

    /** 提取 incomplete 原因（仅用于日志，不发送给前端）。 */
    public static String incompleteReason(org.springframework.ai.chat.model.ChatResponse response) {
        if (response == null || response.getMetadata() == null) {
            return null;
        }
        try {
            Object reason = response.getMetadata().get(METADATA_RESPONSES_INCOMPLETE_REASON);
            return reason != null ? String.valueOf(reason) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
