/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.hostedagent;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * Kimi 托管智能体（Hosted Agents）配置
 * https://platform.kimi.com/docs/hosted-agents/overview
 *
 * <p>
 * 托管智能体 API 与模型推理 API 共用 {@code https://api.moonshot.cn/v1}，但除 {@code /v1/files*} 外
 * 所有端点都要求携带版本头 {@code kimi-api-version}，缺少时返回 400 {@code invalid_request_error}。
 * 当前契约版本为 {@code 2026-09-01-beta}，所有端点都会拒绝未知版本。
 * </p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "spring.ai.moonshot.hosted-agent")
public class MoonshotHostedAgentProperties {

    /** 是否启用托管智能体接口（Controller / Service 均按此条件装配） */
    private boolean enabled = false;

    /** 托管智能体基础地址，默认与模型推理 API 相同；api-key 为空时回退到 spring.ai.moonshot.api-key */
    private String baseUrl = "https://api.moonshot.cn/v1";

    /** API Key，为空时回退到 spring.ai.moonshot.api-key */
    private String apiKey = "";

    /** 版本头 kimi-api-version；除 /v1/files* 外缺少时返回 400 */
    private String apiVersion = "2026-09-01-beta";

    /** 创建 Agent 时默认模型 */
    private String defaultModel = "kimi-k3.1-pro";

    /** 创建 Environment 时默认名称 */
    private String defaultEnvironmentName = "bytedesk-hosted-agent-env";

    /** SSE 流空闲读取超时（秒），0 表示不超时 */
    private long sseReadTimeoutSeconds = 600;
}
